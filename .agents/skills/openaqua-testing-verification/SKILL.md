---
name: openaqua-testing-verification
description: Use when writing tests, updating screenshot fixtures, modifying buildSrc plugins/packaging, or verifying changes before finishing a task. Covers kotlin.test + Fake* patterns, app-compose-mock, app-compose-screenshots, ktlint 1.8.0, localization checks, and host-gated native tasks.
---

# Testing, Screenshots & Build Verification

## 1. Unit & Integration Testing Conventions

- **Framework**: All modules use **`kotlin("test")` only** — do **not** introduce MockK, Mockito, or Turbine.
- **Fakes over mocks**: Create concise, in-file or shared `Fake*` implementations of interfaces (`OpenAquaDeviceEngineApi`, `OpenAquaHostEngineApi`, `HardwareAccessService`, `StartupService`).
- **Coroutines & temp files in tests**:
  - Use `runBlocking { withTimeout(5.seconds) { ... } }` for async assertions (see `HostFanControlServiceTest.kt`, `SettingsViewModelTest.kt`).
  - Construct a `DefaultCoroutineScopeProvider` and cancel it (`scopeProvider.cancelAll()`) in `finally`.
  - Create temp directories under `SystemTemporaryDirectory.resolve("openaqua-test-${Random.nextInt()}")` and delete recursively in `try { ... } finally { ... }`.
  - Test pure ViewModels/services directly without UI harnesses when logic is under test.

## 2. Simulated UI & Headless Screenshots

- **Run UI without physical Aquacomputer hardware**:
  - Linux x64: `./gradlew :app-compose:app-compose-mock:runDebugExecutableLinuxX64`
  - Windows x64: `./gradlew :app-compose:app-compose-mock:runDebugExecutableMingwX64`
- **Screenshot generator (`:app-compose:app-compose-screenshots`)**:
  - Renders stateless `*ScreenContent`/`*TabContent` and `Ready*` composables offscreen using static mock data (`mock/MockDevices.kt`, `MockFans.kt`, `MockSensors.kt`) with `disableInfiniteAnimations = true` and `useVirtualFrameTime = true`.
  - Outputs JPEGs to `docs/screenshots/`.
  - Linux x64 task: `./gradlew :app-compose:app-compose-screenshots:generateScreenshots` (uses `/usr/bin/xvfb-run` at `3840x2160x24` when present).
  - If you change the signature of a stateless content/variant composable or add a major UI state, check and update `app-compose-screenshots/.../Main.kt` so `:app-compose:app-compose-screenshots:linkDebugExecutable<Target>` stays green.

## 3. Build, Lint & Packaging Checks

Always run verification appropriate to what you touched:

```bash
# Baseline check (runs ktlintCheck across modules, verifyLocalizationConsistency, and host-supported tests)
./gradlew :buildSrc:ktlintCheck check

# Auto-format ktlint issues
./gradlew ktlintFormat :buildSrc:ktlintFormat

# Localization check only
./gradlew :app-compose:verifyLocalizationConsistency
```

### Important Build & CI Caveats
- **Host-gated Linux link tasks**: `openaqua.convention.native.app` gates `KotlinNativeLink` for `LINUX_X64` and `LINUX_ARM64` to matching Linux host OS + arch (`onlyIf`). Windows `mingwX64` links on Windows hosts.
- **Link serialization**: `KotlinNativeLink` tasks share `KotlinNativeLinkService` (`maxParallelUsages = 1`) to bound memory.
- **No `:packaging` or CLI modules**: Packaging (`openaqua.packaging`) is applied directly to `:app-compose`:
  - Linux x64: `:app-compose:releaseLinuxX64` (tar.gz, AppImage)
  - Linux arm64: `:app-compose:releaseLinuxArm64`
  - Windows x64: `:app-compose:releaseMingwX64`, `:app-compose:packageReleaseMsixMingwX64`
- **ktlint version**: `1.8.0` is required across `buildSrc` and all subprojects (older versions crash on Kotlin 2.2+ context parameters).
- **CI resource flags**: Check `.github/workflows/check.yml` (`--max-workers=2 -Dkotlin.parallel.tasks.in.project=false -Dkotlin.native.parallelThreads=2`) if builds hit memory limits locally.
