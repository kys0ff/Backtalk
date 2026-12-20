# Design System — iRemindMe

## Current Implementation (Phase 0 Baseline)
Located in `app/src/main/java/off/kys/backtalk/presentation/theme/`:
- `Theme.kt` (`BacktalkTheme`): supports Material 3 Light, Dark, Dynamic Material You (Android 12+), and optional AMOLED mode (`Color.Black` surfaces).
- `Color.kt`: static fallback light/dark palettes.
- `Type.kt`: Material 3 typography definitions.
- `MainActivity.kt`: uses `enableEdgeToEdge()` and `installSplashScreen()`.

## Known Baseline Issues
- `Theme.kt` wraps all 35+ `ColorScheme` tokens individually in `animateColorAsState` with `Spring.StiffnessLow`. This adds unnecessary recomposition overhead on theme transitions and does not respect reduced-motion accessibility settings.
- Material 3 Expressive components/motion tokens, adaptive tablet layouts, and consistent shape/spacing tokens are not yet formalized.

## Target Direction (Phase 1 & Phase 7)
- Dynamic Material You + Light/Dark/AMOLED themes.
- Semantic color, typography, shape, and spacing tokens aligned with Material 3 Expressive guidance.
- 48dp minimum touch targets, TalkBack labels, font scaling, reduced-motion support, adaptive layouts.
