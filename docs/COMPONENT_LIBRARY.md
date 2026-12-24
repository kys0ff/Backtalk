# Component Library — iRemindMe

Centralized Material 3 Expressive components in `presentation/components/expressive/ExpressiveComponents.kt`:

- **`ExpressiveLoadingIndicator`**: Wraps Material 3 `LoadingIndicator` (`1.5.0`) and automatically falls back to `CircularProgressIndicator` when `LocalReducedMotion.current` is true.
- **`ExpressiveGroupedCard`**: Tonal `surfaceContainerLow` card using `expressiveGroupShape(index, count)` for cohesive grouped lists.
- **`ExpressiveEmptyState`**: Centered empty-state layout with `secondaryContainer` icon badge, `titleMedium` + `bodyMedium` hierarchy, and optional `48.dp`-height primary action button.
- **Navigation (`AppNavHost.kt`)**: `NavigationSuiteScaffold` for `Spaces`, `Review`, `Library`, and `Settings`.
- **Haptics (`Haptics.kt`)**: `LocalAppHaptics` (`performSelection`, `performToggle`, `performLongPress`, `performConfirm`) gated by `AppPreferences.hapticFeedbackEnabled`.
