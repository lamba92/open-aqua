---
name: openaqua-engine-hardware
description: Use when modifying :core-model*, :engine*, :util:kotlinx-io, or :app-compose:app-compose-mock. Covers domain descriptors, FeatureState, Aquacomputer USB HID/WinUSB/hidraw protocols, Linux sysfs/NVML and Windows libhwmon host control, expect/actual DI modules, and keeping mocks in sync.
---

# Engine, Protocol & Hardware Guidelines

## 1. Module Separation & Purity

- **`:core-model`, `:core-model:core-model-device`, `:core-model:core-model-host`**:
  - Pure Kotlin Multiplatform (`linuxX64`, `linuxArm64`, `mingwX64`).
  - Define immutable `@Serializable` models, `@SerialName` sealed hierarchies, `value class` IDs (`DeviceId`, `DeviceAlias`, `HostDeviceId`, `HostSensorId`, `HostFanId`) with `init { require(...) }` validation, `DeviceDescriptor`, `DeviceRegistry`, `CurveMath`, and `FeatureState<T>`.
  - **No** logging, DI, UI, or OS calls.
- **`:engine`, `:engine:engine-device`, `:engine:engine-host`**:
  - Targets `linuxX64`, `linuxArm64`, `mingwX64`.
  - `:engine` aggregates shared deps (`:core-model`, `:util:kotlinx-io`, `kotlinx-serialization-json`, `kotlinx-coroutines-core`).
  - **Zero logging dependencies**: never add Kermit or log from `:engine*`. Propagate errors via `require`/`check`/`error` or typed states (`FeatureState.Disconnected` / `Unsupported`, `*Telemetry.Disconnected`).
- **`:util:kotlinx-io`**:
  - Use `Paths.kt` extensions (`resolve`, `resolveSibling`, `readText`, `readTextOrNull`, `writeText`, `atomicWriteText`, `atomicMove`, `useLines`, `listDirectory`, `deleteIfExists`) instead of raw POSIX/Win32 file calls whenever possible.

## 2. Device Engine (`:engine:engine-device`)

- **Adding/updating a supported Aquacomputer device**:
  1. Register capabilities, protocol offsets/sizes, and layout metadata in `:core-model:core-model-device` (`DeviceDescriptor.kt`, `DeviceProtocol.kt`, `DeviceRegistry.kt`, `DeviceLayout.kt`).
  2. Update binary codecs in `engine/engine-device/.../protocol/` (`StatusReportParser.kt`, `ConfigParser.kt`, `ConfigWriter.kt`, `VirtualSensorsWriter.kt`).
  3. Add unit tests in `core-model/core-model-device/src/commonTest/` and `engine/engine-device/src/commonTest/.../ProtocolMappingTest.kt`.
- **Transport abstraction**:
  - `RawHidDeviceTransport` in `commonMain` decouples `HardwareController` from OS drivers.
  - `linuxMain`: `LinuxRawHidDeviceTransport` uses `/dev/hidraw*` (`HIDIOCGFEATURE` / `HIDIOCSFEATURE` / `read` / `write`) and `/dev/bus/usb/*` (`USBDEVFS_CLAIMINTERFACE` / `USBDEVFS_BULK`) for virtual sensor bulk writes.
  - `mingwMain`: `WindowsRawHidDeviceTransport` uses `winhid` cinterop (`src/mingwMain/cinterop/winhid.def`: `setupapi`, `hid`, `winusb`) with `HidD_GetFeature` / `HidD_SetFeature`, `HidD_SetOutputReport` (with `WriteFile` fallback), and `WinUsb_WritePipe` for bulk reports.
- **DI wiring**: `EngineCoreModule.kt` (`expect val platformDeviceEngineModule: DI.Module`) provides `deviceEngineCoreModule` binding `HardwareController` and platform `RawHidDeviceTransport`.

## 3. Host Engine (`:engine:engine-host`)

- **Common contract**: `HostHardwareController` (`getHostInfo()`, `streamTelemetry()`, `setFanPwm()`, `restoreFanDefault()`, `restoreFanDefaults()`, `streamFanControl()`).
- **`linuxMain`**: `LinuxHostHardwareController` reads/writes `/sys/class/hwmon`, `/proc/cpuinfo`, `/sys/class/dmi/id/*`, optionally loads `libnvidia-ml.so*` via `dlopen`/`dlsym` (`NvidiaCapability`), and installs signal/`atexit` hooks to restore BIOS fan defaults on termination.
- **`mingwMain`**: `WindowsHostHardwareController` wraps `io.github.lamba92.libhwmon:libhwmon-kotlin-api` (`HwmonClient`), using `AtomicReference` and `openaqua.libhwmon` to stage `libhwmon.dll`/`libhwmon.lib` next to executables and tests, and restores defaults inside `finally { withContext(NonCancellable) { ... } }`.
- **DI wiring**: `HostEngineCoreModule.kt` (`expect val hostEngineCoreModule: DI.Module`) implemented per platform (`HostEngineCoreModule.linux.kt`, `HostEngineCoreModule.mingw.kt`).

## 4. Keep `:app-compose:app-compose-mock` in Sync

When adding device types, telemetry fields, config modes, or host capabilities:
- Update `MockRawHidDeviceTransport` and `MockHostHardwareController` in `app-compose/app-compose-mock/src/commonMain/` so UI development without hardware remains representative.
- Note: `MockDI.kt` (`mockEngineModule`) overrides `RawHidDeviceTransport`, `HostHardwareController`, `HardwareAccessService` (`AlwaysGrantedHardwareAccessService`), and `StartupService`.
