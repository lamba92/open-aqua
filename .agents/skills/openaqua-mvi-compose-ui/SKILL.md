---
name: openaqua-mvi-compose-ui
description: Use when building or editing screens, tabs, components, ViewModels, DI bindings, themes, or localized strings in :app-compose. Covers single state/effects streams, MVI contracts, explicit backing fields, rememberViewModel, Screen/Tab vs *Content/Variant* split, OpenAquaTheme design tokens, shared ui/components, and strings.xml parity.
---

# MVI & Compose UI Guidelines

## 1. Feature Package Structure & MVI

- **Single `state` & single `effects` stream**:
  - Every `MVIViewModel` exposes **only one** `val state: StateFlow<STATE>` and **only one** `val effects: SharedFlow<EFFECT>`. Never add extra public `StateFlow` or `SharedFlow` properties on a ViewModel for partial UI state or separate effect channels.
  - Consumers collect that single `state` (and single `effects` when needed). Combine all upstream service flows inside the ViewModel into `STATE`, and model distinct one-shot actions as sealed subtypes of `EFFECT`.
  - Stateful services/repositories follow the same rule: expose **one** primary `val state: StateFlow<...>` (and at most **one** `SharedFlow` for one-shot signals) so ViewModels consume a single stream per dependency.

Organize each feature under `app-compose/src/commonMain/kotlin/io/github/lamba92/openaqua/app/feature/<feature>/`:
- `<Feature>Contracts.kt`:
  - State: `sealed interface <Feature>UiState` / `<Feature>State` (`Loading`, `Ready`, etc.).
  - Events: `sealed interface <Feature>UiEvent` / `<Feature>Event`. Use `data object` for parameterless events, `value class` for single-property events, and `data class` for multi-property events.
  - Effects: `sealed interface <Feature>UiEffect` / `<Feature>Effect`.
- `<Feature>ViewModel.kt`:
  - Implement `MVIViewModel<STATE, EVENT, EFFECT>`.
  - Expose the single `state` and single `effects` using **Kotlin explicit backing fields**:
    ```kotlin
    class ExampleViewModel(
        scopeProvider: CoroutineScopeProvider,
    ) : MVIViewModel<ExampleUiState, ExampleUiEvent, ExampleUiEffect> {
        override val viewModelScope: LoggingScope = scopeProvider.getScope()

        override val state: StateFlow<ExampleUiState>
            field = MutableStateFlow<ExampleUiState>(ExampleUiState.Loading)

        override val effects: SharedFlow<ExampleUiEffect>
            field = MutableSharedFlow<ExampleUiEffect>()

        override fun onEvent(event: ExampleUiEvent): Job =
            viewModelScope.launch {
                when (event) { ... }
            }
    }
    ```
  - Log with `viewModelLogger` (from `MVIViewModel.viewModelLogger`) or `logger` (`viewModelScope.logger`).

## 2. Kodein DI & ViewModel Lifecycle (`AppDi.kt`)

- Register screen-scoped ViewModels in `commonAppModule` using `bindProvider { ... }` (or `bindFactory { deviceId: DeviceId -> ... }` when parameterized by `DeviceId`).
- Register app-wide singletons (`DeviceNavViewModel`, services, repositories) with `bindSingleton` / `bindEagerSingleton`.
- Resolve in Compose with:
  - `rememberViewModel()` / `rememberViewModel(arg = deviceId)` for screen ViewModels — automatically cancels `vm.viewModelScope` in `DisposableEffect.onDispose`.
  - `rememberInstance()` for singletons like `DeviceNavViewModel`.

## 3. Stateful Wrapper vs Stateless Content Split

Always separate DI/ViewModel wiring from pure rendering so `:app-compose:app-compose-screenshots` can render scenes without DI or hardware:

```kotlin
@Composable
fun ExampleTab(
    deviceId: DeviceId,
    modifier: Modifier = Modifier,
    viewModel: ExampleViewModel = rememberViewModel(arg = deviceId),
) {
    val state by viewModel.state.collectAsState()
    ExampleTabContent(
        state = state,
        onEvent = viewModel::onEvent,
        modifier = modifier,
    )
}

@Composable
fun ExampleTabContent(
    state: ExampleUiState,
    onEvent: (ExampleUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        ExampleUiState.Loading -> LoadingExampleTab(modifier = modifier)
        is ExampleUiState.Ready -> ReadyExampleTab(
            state = state,
            onEvent = onEvent,
            modifier = modifier,
        )
    }
}

@Composable
fun ReadyExampleTab(
    state: ExampleUiState.Ready,
    onEvent: (ExampleUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) { ... }
```
- **Naming convention**:
  - `<Feature>Tab` / `<Feature>Screen`: stateful wrapper accepting `viewModel` (defaulted via `rememberViewModel(...)`).
  - `<Feature>TabContent` / `<Feature>ScreenContent`: stateless entry composable accepting the top-level `(state, onEvent, modifier)`.
  - `<StateVariant><Feature>Tab` / `<StateVariant><Feature>Screen` (e.g., `ReadyExampleTab`, `LoadingExampleTab`): stateless composable for a specific sealed `state` inheritor.
  - *(Legacy caveat: older features such as `FansContent` and `HostFansContent` put `rememberViewModel()` in `*TabContent` and the `Ready` UI in `*Content` — do not copy that naming in new or refactored screens.)*

## 4. Theme Tokens (Mandatory)

`OpenAquaTheme` scales colors, spacing, radii, icon sizes, and typography across `AppColorScheme` (`HYDRO_DARK`, `HIGH_CONTRAST_DARK`, `MIDNIGHT_NAVY`, `SOLAR_AMBER`), `AppMetricsScale` (`COMPACT`, `STANDARD`, `COMFORTABLE`), and user font settings (`AppFontFamily`, `fontSp`).

- **Always use theme tokens**:
  - Colors: `OpenAquaTheme.colors` (e.g., `colors.background`, `colors.surfaceHigh`, `colors.primaryBright`, `colors.textPrimary`, `colors.textMuted`, `colors.borderOutline`, `colors.statusNominal`, `colors.statusWarning`, `colors.statusCritical`) or component color locals (`MetricCardDefaults.colors()`, `ScreenHeaderDefaults.colors()`, etc.).
  - Metrics: `OpenAquaTheme.metrics` (`spacingXs`..`spacingXxl`, `radiusXs`..`radiusXl`, `strokeThin`, `strokeFocused`, `iconXs`..`iconXl`, `fontSizeXs`..`fontSizeXxl`, `lineHeightXs`..`lineHeightXxl`) and component locals (`OpenAquaTheme.button`, `OpenAquaTheme.chip`, `OpenAquaTheme.settingRow`, `MetricCardDefaults.metrics()`, etc.).
  - Typography: `OpenAquaTheme.typography` (`defaultFontFamily`, `monospaceFontFamily`).
- **Forbidden in new or edited UI code**:
  - Hardcoded `Color(0x...)` literals or legacy constants outside `theme/` and `ChannelSelectionCard` temperature gradient helpers.
  - Raw `.dp` and `.sp` literals for spacing, padding, radii, borders, icons, or text sizes.
  - Direct `MaterialTheme.colorScheme` / `MaterialTheme.typography` bypasses where `OpenAquaTheme` tokens exist.
- *Legacy caveat:* Older files (`AboutScreen.kt`, `SupportedDevicesContent.kt`, `BugReportScreen.kt`) still contain raw `.dp`/`.sp` literals. Never imitate them; replace hardcoded values with `OpenAquaTheme.metrics` / `OpenAquaTheme.colors` whenever modifying those files.

## 5. Shared UI Components (`app/ui/components/`)

Check and reuse existing components before building custom UI:
- Buttons: `OpenAquaButton`, `OpenAquaOutlinedButton`, `OpenAquaTextButton` (`OpenAquaButtons.kt`).
- Layout & Headers: `StandardScreenScaffold`, `ChannelPageScaffold`, `ChannelSelectorSection`, `ScreenHeaderSection`, `ScreenHeader`, `SectionHeader`, `ChannelDetailHeader`, `ScreenCard`, `CenteredScreenCard`, `MetricCard`, `FeaturePlaceholderBox` (`ScreenComponents.kt`).
- Controls & Dialogs: `ChannelSelectionCard`, `OpenAquaDropdownMenu` (+ `OpenAquaDropdownHeader`, `OpenAquaDropdownMenuItem`), `ConfirmationDialog`, `RenameDialog`, `VisibilityFilterChip`, `VisibilityEmptyState`, `FeederStatusBadge`, `CurveStudioContainer` (`CurveStudioComponents.kt`).

## 6. Localization (`strings.xml`)

- Resources live in `app-compose/src/commonMain/composeResources/`:
  - Base: `values/strings.xml`
  - Translations: `values-de/strings.xml`, `values-es/strings.xml`, `values-fr/strings.xml`, `values-it/strings.xml`
- Every new translatable `<string name="...">` must be added to `values/strings.xml` **and** all `values-*` files.
- Non-translatable strings must declare `translatable="false"` in `values/strings.xml` and must **not** exist in any `values-*` file.
- Run `./gradlew :app-compose:verifyLocalizationConsistency` (also included in `check`) after any resource edit.
