# Design System — iRemindMe

## Current Implementation (Phase 1 Baseline)
Located in `app/src/main/java/com/iremindme/app/presentation/theme/`:
- `Theme.kt` (`IRemindMeTheme`): Material 3 Light, Dark, Dynamic Material You (Android 12+), and optional AMOLED pure-black surface overrides (`withAmoledSurfaces()`). Updates system bar icon contrast via `WindowCompat.getInsetsController`.
- `Color.kt`: Full Material 3 Light & Dark `ColorScheme` tokens (including `surfaceContainerLowest`..`surfaceContainerHighest`, `outlineVariant`, `error`, `errorContainer`, `onError`, `onErrorContainer`) plus AMOLED overrides.
- `Type.kt`: Complete Material 3 `Typography` scale (`displayLarge` through `labelSmall`).
- `Shape.kt`: Formal Material 3 `Shapes` (`extraSmall = 4.dp`, `small = 8.dp`, `medium = 12.dp`, `large = 16.dp`, `extraLarge = 28.dp`) wired into `MaterialTheme(shapes = Shapes, ...)`.
- `Spacing.kt`: `Spacing` object (`xxs = 2.dp`, `xs = 4.dp`, `sm = 8.dp`, `md = 12.dp`, `lg = 16.dp`, `xl = 24.dp`, `xxl = 32.dp`, `minTouchTarget = 48.dp`), `LocalSpacing`, `MotionTokens` (`FastDurationMillis = 150`, `MediumDurationMillis = 250`, `SlowDurationMillis = 400`), and `LocalReducedMotion` reading `Settings.Global.ANIMATOR_DURATION_SCALE == 0f` (with safe fallback for previews/tests).
- `MainActivity.kt`: Uses `enableEdgeToEdge()` and `installSplashScreen()`.
- `SplitThemeContainer.kt` & `MainView.kt`: Updated to `IRemindMeTheme`.

## Resolved in Phase 1
- Removed all 35+ per-token `animateColorAsState` wrappers from `Theme.kt`, eliminating theme-switch recomposition overhead and honoring reduced-motion preferences via `LocalReducedMotion`.

## Target Direction (Phase 7)
- Material 3 Expressive components/motion polish, adaptive tablet/foldable layouts, TalkBack semantics audit, font-scaling verification, and widgets.
