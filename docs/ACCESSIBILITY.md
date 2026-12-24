# Accessibility — iRemindMe

- **Touch Targets**: All interactive controls target `Spacing.minTouchTarget` (`48.dp`), verified on `LibraryScreen` action buttons and `ExpressiveEmptyState` CTAs.
- **Reduced Motion**: `LocalReducedMotion` reads `Settings.Global.ANIMATOR_DURATION_SCALE == 0f`, collapsing `NavHost` transitions, `MotionScheme`, and `ExpressiveLoadingIndicator`.
- **System Bars & Insets**: Edge-to-edge enabled with dynamic `isAppearanceLightStatusBars` / `isAppearanceLightNavigationBars` and `consumeWindowInsets`.
- **Haptic Preferences**: `AppHaptics` respects `AppPreferences.hapticFeedbackEnabled`.
- **Typography & Contrast**: Uses semantic `onSurface` / `onSurfaceVariant` / `*Container` pairs across Light, Dark, AMOLED, and Dynamic Material You schemes.
