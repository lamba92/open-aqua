---
name: openaqua-coroutines-errors
description: Use when writing or refactoring ViewModels, services, repositories, Flow pipelines, or hardware engine error paths in OpenAqua. Covers CoroutineScopeProvider, LoggingScope, never catching in coroutines, try/finally cleanup, Flow retries, and engine vs app boundaries.
---

# Coroutines & Error Handling in OpenAqua

## 1. Scope Creation (`CoroutineScopeProvider`)

Never create ad-hoc `CoroutineScope(Dispatchers.Default)` or `GlobalScope` in `:app-compose`. Always inject `CoroutineScopeProvider` and obtain a `LoggingScope` via Kotlin context parameters:

```kotlin
class MyService(
    scopeProvider: CoroutineScopeProvider,
) {
    private val serviceScope: LoggingScope = scopeProvider.getScope()
    private val logger = serviceScope.logger
}
```

In `MVIViewModel` implementations:
```kotlin
override val viewModelScope: LoggingScope = scopeProvider.getScope()
```
`DefaultCoroutineScopeProvider` attaches:
- A child `SupervisorJob(rootSupervisor)` (cancelled cleanly on app exit via `scopeProvider.cancelAll()`, or per screen via `rememberViewModel()`).
- `CoroutineLogger` (extracted via `scope.logger`, `viewModelLogger`, or `suspend fun getLogger()`).
- `CoroutineName` derived from `context::class.qualifiedName`.
- `CoroutineExceptionHandler` that logs uncaught exceptions (`logger.e(throwable)`) and invokes an optional `onException` callback.

## 2. Error Handling Rules by Layer

### A. Coroutines (`:app-compose` & `suspend` functions) — **NEVER Catch. Full Stop.**
Do **not** write `try/catch` or `runCatching` inside coroutines or `suspend` functions. This avoids masking structured concurrency cancellation (`CancellationException`) and keeps error propagation uniform:

- **Fire-and-forget / log-only** (most ViewModels & services): simply `viewModelScope.launch { ... }` or `serviceScope.launch { ... }`. Uncaught exceptions flow automatically to `LoggingScope`'s `CoroutineExceptionHandler` and are logged with the class tag.
- **Error-to-state transition**: pass `onException` to `scopeProvider.getScope`:
  ```kotlin
  private val serviceScope: LoggingScope =
      scopeProvider.getScope { _, throwable ->
          state.update { current ->
              UpdatesState.Error(error = throwable.toUpdateError(), cachedReleases = ...)
          }
      }
  ```
  (See `AppUpdateService.kt`.)
- **Deterministic UI flag or resource cleanup**: use `try { ... } finally { ... }` **without `catch`**:
  ```kotlin
  viewModelScope.launch {
      var success = false
      try {
          cacheService.flashConfig(...)
          success = true
      } finally {
          state.update { current -> ... }
      }
  }
  ```
  (See `FansViewModel.kt`, `SensorsViewModel.kt`, `VirtualSensorFeederService.kt`.)

### B. Flow Pipelines, Services & Retries
- **Single `state` / single `effects` stream**: Stateful services (`AppDataRepository`, `DeviceDataCacheService`, `AppUpdateService`, `VirtualSensorFeederService`, `HardwareAccessService`, `StartupService`) and `MVIViewModel`s expose **only one** primary `val state: StateFlow<...>` (and at most **one** `SharedFlow` if emitting one-shot events/effects). Combine multiple internal sources into that single `state` flow via `combine(...)` + `.stateIn(...)` or explicit backing fields so consumers collect only one state stream (any helper accessors like `getHostStateFlow()` / `getAquaDeviceStateFlow()` derive from `state` rather than maintaining parallel state flows).
- For reactive telemetry/polling streams (`DeviceDataCacheService`, `combineByKey` in `app/util/Coroutines.kt`):
  - Use `every(interval) { ... }` + `.retryAtLeast(3)` (`core-model/Coroutines.kt`) for transient hardware/poll retries.
  - Use `.catch { cause -> ... }` on `Flow` pipelines to map terminal stream errors into typed sealed states (e.g., `DeviceState.Aqua.Error`, `DeviceState.Host.Error` via `toDeviceErrorType()`). `Flow.catch` handles upstream `Flow` failures without catching downstream cancellation.

### C. Synchronous Non-Coroutine Boundaries
Keep defensive fallbacks strictly in synchronous (non-`suspend`) code where coroutine cancellation does not apply:
1. **Corrupt disk/config fallback**: `AppDataRepository.loadFromDisk()` (synchronous) deletes corrupt JSON and returns `AppStoredData()`.
2. **Synchronous OS/desktop integration**: `LinuxStartupService`, `WindowsStartupService`, `AppLogService.openLogsFolder()`, `AboutScreen` `uriHandler.openUri(...)`, `ForegroundRequestService` synchronous startup/port file helpers.
3. **Do not imitate legacy exceptions**: Older suspend helpers such as `HostFanControlService` or `Path.emitLines()` still contain `try/catch` or `runCatching` inside coroutines; never copy that pattern in new or refactored code.

### D. `:engine*` & `:core-model*` — Fail Fast or Model Absence
- `:engine*` and `:core-model*` have **no logging dependency**.
- Use `require(...)`, `requireNotNull(...)`, `check(...)`, and `error(...)` for invalid requests, missing devices, or OS transport failures.
- Use `FeatureState<T>` (`Active`, `Disconnected`, `Unsupported`) and `*Disconnected` sealed subtypes when hardware features or sensors are legitimately absent or unplugged.
