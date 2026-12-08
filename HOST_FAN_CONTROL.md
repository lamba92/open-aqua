# Host Fan Control — Architecture & Integration

This document outlines the architecture, data models, services, and UI integration for host fan control across OpenAqua (`:app-compose` and `:engine:engine-host`), using the in-process Kotlin/Native Linux (`sysfs` `hwmon`) and Windows (`libhwmon`) controllers.

---

## 1. Host Engine Capabilities (`:engine:engine-host`)

- **Shared Controller (`HostHardwareController`)** ([HostHardwareController.kt](engine/engine-host/src/commonMain/kotlin/io/github/lamba92/openaqua/engine/host/hardware/HostHardwareController.kt)):
  - `getHostInfo()`: Discovers host hardware devices, temperature sensors, and fan descriptors (`HostFanDescriptor.Controllable`, `HostFanDescriptor.ReadOnly`).
  - `getTelemetryFlow()`: Streams `HostTelemetry` (`HostSensorTelemetry.Connected` / `Disconnected`, `HostFanTelemetry.Controllable` / `ReadOnly` / `Disconnected`).
  - `streamFanControl(requests: Flow<HostFanControlRequest>)`: Applies PWM duty-cycle overrides (`channel: HostFanId`, `pwmPercent: Double`) over a reactive request stream and restores defaults on completion/cancellation.
  - `restoreFanDefault(channel: HostFanId)` / `restoreFanDefaults()`: Restores individual or all host fan controls back to motherboard BIOS/hardware curves.
- **Platform Implementations** (bound via `expect val hostEngineCoreModule: DI.Module`):
  - **Linux (`LinuxHostHardwareController`)**: Reads/writes `/sys/class/hwmon` (`fan*_input`, `pwm*`, `pwm*_enable`), optionally reads NVIDIA GPU telemetry via `libnvidia-ml.so` (`dlopen`), detects BIOS curve takeovers, and registers POSIX signal (`SIGINT`, `SIGTERM`, `SIGHUP`) + `atexit` hooks to restore BIOS defaults on exit.
  - **Windows (`WindowsHostHardwareController`)**: Wraps `io.github.lamba92.libhwmon:libhwmon-kotlin-api` (`HwmonClient`, backed by the PawnIO driver), manages duty-cycle overrides, and restores defaults inside `NonCancellable` cleanup blocks.

---

## 2. Architecture & Integration Layers

```mermaid
flowchart TD
    subgraph UI ["Compose UI Layer (:app-compose)"]
        HS["HostScreen (Sensors Tab)"]
        HFS["HostFansTabContent / HostFansContent (Fans Tab)"]
        HFVM["HostFansViewModel"]
        PBTN["Restore BIOS Defaults Action"]
    end

    subgraph State ["App State & Persistence"]
        ADR["AppDataRepository"]
        ASD["AppStoredData (HostFanStoredData / HostFanConfig)"]
        DCS["DeviceDataCacheService (DeviceState.Host.Ready)"]
        HAS["HardwareAccessService (HardwareAccessState.Granted)"]
    end

    subgraph Service ["Host Fan Control Loop"]
        HFCS["HostFanControlService"]
    end

    subgraph Engine ["In-Process Host Engine (:engine:engine-host)"]
        HEA["OpenAquaHostEngineApi / NativeOpenAquaHostEngineApi"]
        HHC["HostHardwareController"]
        PLAT["LinuxHostHardwareController / WindowsHostHardwareController"]
    end

    HS --> DCS
    HFS --> HFVM
    HFVM --> ADR
    HFVM --> DCS
    PBTN --> DCS
    DCS --> HEA

    ASD --> HFCS
    DCS --> HFCS
    HAS --> HFCS

    HFCS --> HEA
    HEA --> HHC
    HHC --> PLAT
```

---

## 3. Layer Breakdown

### Layer 1: Engine Client API (`OpenAquaHostEngineApi`)
Files:
- `app-compose/src/commonMain/kotlin/io/github/lamba92/openaqua/app/repository/OpenAquaHostEngineApi.kt`
- `app-compose/src/commonMain/kotlin/io/github/lamba92/openaqua/app/repository/NativeOpenAquaHostEngineApi.kt`

`NativeOpenAquaHostEngineApi` delegates directly in-process to the injected `HostHardwareController`:
- `getHostInfo(): HostInfo`
- `getTelemetryStream(): Flow<HostTelemetry>`
- `streamFanControl(requests: Flow<HostFanControlRequest>)`
- `restoreFanDefault(channel: HostFanId)` / `restoreFanDefaults()`

---

### Layer 2: Host Fan Control Service (`HostFanControlService`)
File: `app-compose/src/commonMain/kotlin/io/github/lamba92/openaqua/app/repository/HostFanControlService.kt`

Unlike Aquacomputer controllers whose onboard microcontrollers execute curves in EEPROM, **host motherboard fans require a software controller loop** while OpenAqua is running:

1. Gates active control on `HardwareAccessService.state` (`HardwareAccessState.Granted`).
2. Combines configured `hostFans` from `AppDataRepository` with live telemetry from `DeviceDataCacheService.state` (both host CPU/GPU sensors and Aquacomputer sensors).
3. Computes desired PWM percentages per controllable fan:
   - `HostFanConfig.FollowBios`: Fan is omitted from active control and restored via `restoreFanDefault(fanId)` (or `restoreFanDefaults()` when no fans remain controlled).
   - `HostFanConfig.Fixed`: Applies fixed `pwmPercent`.
   - `HostFanConfig.AutoCurve`: Evaluates `CurveMath.evaluateAutoCurve(...)` against the configured `SensorSource` (host or Aqua sensor).
4. Streams `HostFanControlRequest` updates through a `Channel` into `openAquaHostEngineApi.streamFanControl(...)`, detects external BIOS curve reverts (`BIOS_REVERT_RESYNC_THRESHOLD`), and retries on stream failure after `streamRetryDelay`.
5. Automatically stops the stream and calls `restoreFanDefaults()` inside `withContext(NonCancellable)` on `shutdown()` or access revocation.

---

### Layer 3: App Storage & Persistence (`AppStoredData` & `AppDataRepository`)
Files:
- `app-compose/src/commonMain/kotlin/io/github/lamba92/openaqua/app/model/AppStoredData.kt`
- `app-compose/src/commonMain/kotlin/io/github/lamba92/openaqua/app/repository/AppDataRepository.kt`

- **`HostFanStoredData`**:
  - `name: ChannelName = ChannelName.Default`: Custom display label or default hardware name.
  - `config: HostFanConfig = HostFanConfig.FollowBios`:
    - `HostFanConfig.FollowBios` (`@SerialName("follow_bios")`)
    - `HostFanConfig.Fixed(pwmPercent: Double = 50.0)` (`@SerialName("fixed")`)
    - `HostFanConfig.AutoCurve(sensorSource: SensorSource, tMin, tMax, pMin, pMax, shape)` (`@SerialName("auto_curve")`)
- **Repository Methods**:
  - `setHostFanName(fanId: HostFanId, name: ChannelName)`
  - `setHostFanConfig(fanId: HostFanId, config: HostFanConfig)`
  - `setHostFanConfigs(configs: Map<HostFanId, HostFanConfig>)`

---

### Layer 4: UI & Compose Presentation (`HostScreen` & `HostFansContent`)
Files:
- `app-compose/src/commonMain/kotlin/io/github/lamba92/openaqua/app/feature/host/HostScreen.kt` (`HostContracts.kt`, `HostViewModel.kt`)
- `app-compose/src/commonMain/kotlin/io/github/lamba92/openaqua/app/feature/host/fans/HostFansContent.kt` (`HostFansContracts.kt`, `HostFansViewModel.kt`)

- **Host Sensors Tab (`HostTab.SENSORS`)**: Groups detected host sensors by `HostDeviceType` (`CPU`, `GPU`, `Motherboard`, `Storage`, `RAM`, `Other`) with configurable `SensorTargetType` thresholds.
- **Host Fans Tab (`HostTab.FANS`)**:
  - **Channel selector cards**: Shows fan name, RPM, PWM %, and status badge (`BIOS Controlled`, `Software Override`, `Tachometer Only`, or `Disconnected`).
  - **Curve Studio / Mode controls**: Switch between `Follow BIOS`, `Fixed PWM`, and `Auto Curve` (using any host or Aqua sensor as source), preview pending drafts, and apply changes atomically via `HostFansUiEvent.ApplyChanges`.
  - **Restore BIOS Defaults**: One-click reset restoring all controllable host fans back to `FollowBios` and hardware BIOS control.

---

### Layer 5: Safety & Failsafe Guarantees

1. **Process Exit Recovery**:
   - Linux registers `SIGINT`, `SIGTERM`, `SIGHUP`, and `atexit` handlers in `LinuxHostHardwareController` to restore BIOS curves even on unexpected termination.
   - Windows `WindowsHostHardwareController` restores defaults in `finally { withContext(NonCancellable) { restoreFanDefaults() } }`.
2. **Graceful App Shutdown**:
   - `OpenAquaApp.exitGracefully()` awaits `hostFanControlService.shutdown()` (with timeout) before cancelling `CoroutineScopeProvider`.
3. **Stateless Hardware Restoration**:
   - Restoring defaults probes and writes hardware auto-control modes directly (`pwm*_enable` on Linux sysfs, `SetDefault()` via `libhwmon` on Windows) without relying on fragile state files.

---

### Layer 6: Localization & Verification
- Host fan string keys (`host_fans_*`, `host_fan_*`) are maintained across `values`, `values-de`, `values-es`, `values-fr`, and `values-it`.
- Verify localization parity and tests with:
  ```bash
  ./gradlew :app-compose:verifyLocalizationConsistency :app-compose:check
  ```
