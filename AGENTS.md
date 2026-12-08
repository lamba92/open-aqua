# OpenAqua Agent Guidelines

OpenAqua is a cross-platform thermal management and telemetry desktop application for Aquacomputer hardware and host fans, built with **Kotlin 2.5.0** and **Compose Multiplatform 1.13.0** (`compose-desktop-native` / SDL3).

Primary native targets: `linuxX64`, `linuxArm64`, and `mingwX64` (`jvm` is also enabled on `:core-theme`, `:util:kotlinx-io`, and `:assets`).

> **Note:** Always treat `settings.gradle.kts`, `gradle/libs.versions.toml`, `buildSrc/`, and `.github/workflows/` as the authoritative source of truth for modules, versions, and Gradle tasks (`app-compose/packaging/metadata.json` still keeps a legacy `mainClass` field used by `AppStreamPackaging.kt` for `StartupWMClass`).

---

## Module Architecture & Boundaries

```text
:app-compose:app-compose-mock ────────┐
:app-compose:app-compose-screenshots ─┼──▶ :app-compose ──▶ :engine:engine-device ──▶ :engine ──▶ :core-model
                                      │                 ├──▶ :engine:engine-host  ──┘         └──▶ :util:kotlinx-io
                                      │                 ├──▶ :core-model:core-model-device ──▶ :core-model
                                      │                 ├──▶ :core-model:core-model-host   ──▶ :core-model
                                      │                 └──▶ :core-theme ◀── :assets (JVM)
                                      └── (Gradle brandAssets variant) ◀── :assets
```

| Module(s) | Responsibility | Strict Boundaries |
| :--- | :--- | :--- |
| `:core-model`, `:core-model:core-model-device`, `:core-model:core-model-host` | Pure `@Serializable` models, device descriptors/capabilities, curve math, validation, `FeatureState`, coroutine helpers (`every`, `retryAtLeast`). | Pure data & logic only. **No** logging, DI, UI, or platform I/O. |
| `:util:kotlinx-io` | Multiplatform `kotlinx.io.files.Path` / `SystemFileSystem` helpers (`atomicMove`, `readTextOrNull`, `useLines`, etc.). | Targets `jvm` + native. Prefer this over `java.io.File` or ad-hoc POSIX/Win32 file calls. |
| `:core-theme`, `:assets` | `ThemeColor`, `AppColorScheme`, `ThemePalette` (`:core-theme`), plus JVM `BrandAssetGenerator` (`:assets`) exporting icons via Gradle `brandAssets`. | `:core-theme` stays UI-framework-free (only `java.awt.Color` bridge in `jvmMain`). |
| `:engine`, `:engine:engine-device`, `:engine:engine-host` | USB HID / WinUSB / `hidraw` transport, Aquacomputer binary codecs (`HardwareController`), Linux `sysfs`/NVML & Windows `libhwmon` (`HostHardwareController`), Kodein `expect`/`actual` DI modules. | **Zero logging dependencies** (no Kermit). Fail fast via `require`/`check`/`error` or return `FeatureState` / `*Disconnected`. |
| `:app-compose` | Native Compose SDL3 desktop app, Kodein DI (`AppDi.kt`), Kermit logging (`CoroutineLogger`), MVI ViewModels, scaled theme/metrics, i18n, tray, permissions, startup, single-instance IPC. | Follow MVI, `CoroutineScopeProvider`, and `OpenAquaTheme` rules below. |
| `:app-compose:app-compose-mock` | Runs the full app with `mockEngineModule` replacing hardware transports, host controller, permissions, and startup. | Keep mock devices/controllers updated when adding hardware/engine features. |
| `:app-compose:app-compose-screenshots` | Headless 4K screenshot generator outputting JPEGs into `docs/screenshots/`. | Renders stateless `*ScreenContent`/`*TabContent` and `Ready*` composables directly. |
| `buildSrc/` | Convention plugins (`openaqua.base`, `openaqua.convention.*`), `openaqua.libhwmon`, `openaqua.buildinfo`, `openaqua.localization`, `openaqua.packaging`. | Must pass `:buildSrc:ktlintCheck`. |

---

## Build, Check, and Verification Commands

Run from the repository root (`./gradlew` on Linux/macOS, `.\gradlew.bat` on Windows):

```bash
# Full verification (unit tests across host-supported targets, ktlintCheck, verifyLocalizationConsistency)
./gradlew :buildSrc:ktlintCheck check

# Auto-format Kotlin & Gradle Kotlin DSL files
./gradlew ktlintFormat :buildSrc:ktlintFormat

# Run desktop app without physical hardware (use MingwX64 on Windows, LinuxX64/LinuxArm64 on Linux)
./gradlew :app-compose:app-compose-mock:runDebugExecutableLinuxX64
./gradlew :app-compose:app-compose-mock:runDebugExecutableMingwX64

# Link release / package artifacts (Linux link tasks are gated to matching host OS & arch)
./gradlew :app-compose:releaseLinuxX64
./gradlew :app-compose:releaseMingwX64 :app-compose:packageReleaseMsixMingwX64

# Regenerate docs/screenshots (Linux x64, uses xvfb-run if installed)
./gradlew :app-compose:app-compose-screenshots:generateScreenshots

# Regenerate brand SVG/PNG/ICO/ICNS assets
./gradlew :assets:generateBrandAssets
```

---

## Coding & Architecture Guidelines

### 1. Coroutines & Error Handling
- **Use `CoroutineScopeProvider` in `:app-compose`**: Obtain scopes via `scopeProvider.getScope()` (uses Kotlin context parameters to derive tag and `CoroutineName` from the owning class). `DefaultCoroutineScopeProvider` attaches a `SupervisorJob`, `CoroutineLogger`, and `CoroutineExceptionHandler`.
- **Never catch in coroutines. Full stop.** Do **not** use `try/catch` or `runCatching` inside `suspend` functions or coroutine blocks. Let uncaught exceptions flow to `CoroutineScopeProvider`'s `CoroutineExceptionHandler` for logging, or pass an `onException` callback to `scopeProvider.getScope { _, throwable -> ... }` when failures must update state (e.g., `AppUpdateService`).
- **Use `try { ... } finally { ... }` (no `catch`)** only when deterministic state or resource cleanup is required (e.g., resetting flashing/loading flags in `FansViewModel`/`SensorsViewModel`, cleaning up job maps, restoring BIOS fan defaults in `NonCancellable`, closing OS handles/FDs).
- **Synchronous non-coroutine boundaries**: Synchronous helpers outside coroutines (e.g., `AppDataRepository.loadFromDisk` corrupt-JSON fallback, synchronous OS desktop/URI launchers) may handle local failures synchronously. *(Do not imitate legacy `try/catch` in `HostFanControlService` or `Path.emitLines` inside coroutines.)*
- **Streams & hardware absence**: Use `retryAtLeast(...)` + `.catch { ... }` on `Flow` pipelines (`DeviceDataCacheService` / `combineByKey`), and represent absent/unsupported hardware with `FeatureState<T>` or `*Disconnected` sealed subtypes rather than throwing.
- **Engine & Core modules**: Never add Kermit or logging dependencies. Validate inputs/invariants with `require`, `check`, and `error`.

### 2. Kotlin 2.5.0 & Style Conventions
- **Explicit backing fields**: Expose immutable `StateFlow`/`SharedFlow` properties using Kotlin explicit backing fields:
  ```kotlin
  override val state: StateFlow<MyState>
      field = MutableStateFlow<MyState>(MyState.Loading)
  ```
- **Context parameters**: Supported by the compiler and ktlint `1.8.0` (e.g., `context(context: T) fun <T : Any> CoroutineScopeProvider.getScope(...)`).
- **Algebraic data modeling**: Prefer `@Serializable sealed interface` hierarchies with `@SerialName("...")`, `value class` for single-field IDs and single-argument MVI events, and `data object` for parameterless states/events.
- **Formatting**: Strictly follow **ktlint 1.8.0** across all modules and `buildSrc`.

### 3. Dependency Injection (Kodein DI)
- Register engine bindings in `deviceEngineCoreModule` / `hostEngineCoreModule` using `expect`/`actual` platform modules.
- Register app bindings in `app-compose/.../di/AppDi.kt` (`commonAppModule` + `platformAppModule`):
  - `bindSingleton` / `bindEagerSingleton` for shared services and `DeviceNavViewModel`.
  - `bindProvider` for screen-scoped ViewModels; `bindFactory { deviceId: DeviceId -> ... }` for per-device ViewModels.
- In Compose, resolve screen ViewModels with `rememberViewModel()` (automatically cancels `viewModelScope` via `DisposableEffect`) and singletons with `rememberInstance()`.

### 4. MVI & Compose UI / Design System
- **Single state & single effects stream**: Every `MVIViewModel` exposes **only one** `val state: StateFlow<STATE>` and **only one** `val effects: SharedFlow<EFFECT>` (never multiple parallel `StateFlow`/`SharedFlow` properties for sub-state or separate effects). Combine all upstream dependencies inside the ViewModel into that single `STATE` hierarchy, and model one-shot actions as subtypes of the single `EFFECT` sealed interface. Follow the same rule in stateful services/repositories (`AppDataRepository`, `DeviceDataCacheService`, `AppUpdateService`, `VirtualSensorFeederService`, `HardwareAccessService`, `StartupService`): expose **one** primary `val state: StateFlow<...>` (and at most **one** `SharedFlow` for one-shot signals) so consumers collect a single coherent stream (with any convenience accessors derived from `state`, never separate mutable state).
- **Feature file layout**: Place contracts in `<Feature>Contracts.kt` (`*State`/`*UiState`, `*Event`/`*UiEvent`, `*Effect`/`*UiEffect`), ViewModel in `<Feature>ViewModel.kt` (implementing `MVIViewModel`), and UI in `<Feature>Screen.kt` / `<Feature>Tab.kt` (or `<Feature>Content.kt` in older features).
- **Stateful wrapper vs stateless content naming**: Separate ViewModel wiring from pure stateless rendering so `:app-compose:app-compose-screenshots` can render scenes without DI or hardware:
  - `<Feature>Screen` / `<Feature>Tab` — stateful entry point taking `viewModel: <Feature>ViewModel = rememberViewModel(...)`, collecting `state`, and delegating to `<Feature>ScreenContent` / `<Feature>TabContent`.
  - `<Feature>ScreenContent` / `<Feature>TabContent` — stateless composable taking `(state: <Feature>UiState, onEvent: (<Feature>UiEvent) -> Unit, modifier: Modifier = Modifier)` and branching on sealed state variants.
  - `<Variant><Feature>Screen` / `<Variant><Feature>Tab` (e.g., `ReadyExampleTab`, `LoadingExampleTab`) — stateless composables for specific sealed `state` inheritors (`state: <Feature>UiState.Ready`, `onEvent`, `modifier`). *(Legacy features like `FansContent` / `HostFansContent` still use older `*TabContent` / `*Content` naming — follow the new convention for new or refactored screens.)*
- **Theme tokens are mandatory**: Always read colors, spacing, radii, icon sizes, and typography from `OpenAquaTheme.colors`, `OpenAquaTheme.metrics`, `OpenAquaTheme.typography`, and component token defaults (`OpenAquaTheme.button`, `MetricCardDefaults`, `ScreenHeaderDefaults`, etc.). **Never** hardcode `Color(0x...)`, raw `.dp`, raw `.sp`, or direct `MaterialTheme.colorScheme`/`typography` in new or modified UI code. *(Legacy screens such as `AboutScreen`, `SupportedDevicesContent`, and `BugReportScreen` still contain hardcoded values — do not copy them, and migrate touched sections to tokens.)*
- **Reuse shared components**: Prefer `app/ui/components/` primitives (`OpenAquaButton`, `StandardScreenScaffold`, `ChannelPageScaffold`, `ScreenHeaderSection`, `ScreenCard`, `OpenAquaDropdownMenu`, `ConfirmationDialog`, `RenameDialog`, etc.).
- **Localization**: Every user-facing string must live in `app-compose/src/commonMain/composeResources/values/strings.xml` and all localized `values-{de,es,fr,it}/strings.xml`. Keys marked `translatable="false"` in `values/strings.xml` must **not** appear in `values-*`. Checked automatically by `verifyLocalizationConsistency`.

### 5. Testing
- `:core-model*`, `:engine*`, and `:app-compose` use **`kotlin("test")` only** (no mocking libraries).
- Write small `Fake*` implementations against interfaces (`OpenAquaDeviceEngineApi`, `OpenAquaHostEngineApi`, `HardwareAccessService`, `StartupService`).
- Use `runBlocking` + `withTimeout(...)`, `DefaultCoroutineScopeProvider`, and `SystemTemporaryDirectory.resolve(...)` with `try { ... } finally { ... }` cleanup.

---

## Skills Index (`.agents/skills/`)

Load the relevant skill before working in that area:
- **`.agents/skills/openaqua-coroutines-errors/SKILL.md`** — `CoroutineScopeProvider`, `LoggingScope`, never catching in coroutines (`try/finally` only), Flow resilience, and engine error boundaries.
- **`.agents/skills/openaqua-mvi-compose-ui/SKILL.md`** — MVI contracts & ViewModels, Kodein `rememberViewModel`, stateful/stateless composable split, `OpenAquaTheme` tokens, shared components, and `strings.xml` localization.
- **`.agents/skills/openaqua-engine-hardware/SKILL.md`** — `:core-model*` descriptors & `FeatureState`, `:engine*` purity, `expect`/`actual` DI, Linux `hidraw`/`USBDEVFS`/`sysfs`/NVML, Windows `winhid.def`/`libhwmon`, and `app-compose-mock`.
- **`.agents/skills/openaqua-testing-verification/SKILL.md`** — `kotlin.test` + `Fake*` test patterns, `app-compose-mock` / `app-compose-screenshots`, `buildSrc` tasks, and CI verification commands.
