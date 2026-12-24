# Design System — iRemindMe

iRemindMe uses **Material 3 Expressive** (`androidx.compose.material3:material3:1.5.0` and `material3-adaptive-navigation-suite:1.5.0`) with `MaterialExpressiveTheme` as the single source of truth.

## Pillars
1. **Color (`Color.kt`, `Theme.kt`)**: Dynamic Material You palettes on Android 12+, expressive indigo/cobalt/emerald fallback palettes on Android 6–11, and optional true-black AMOLED surfaces.
2. **Typography (`Type.kt`)**: Full Material 3 scale (`displayLarge..labelSmall`) with selective `SemiBold`/`Medium` weights and system font-scaling compatibility.
3. **Shapes (`Shape.kt`)**: Standard `Shapes` (`extraSmall 4dp` to `extraLarge 28dp`) plus `expressiveGroupShape(index, count)` for asymmetric grouped card lists.
4. **Motion & Haptics (`Spacing.kt`, `Haptics.kt`, `Theme.kt`)**: `MotionScheme.expressive()` paired with `MotionTokens` and `AppHaptics`, collapsing motion cleanly when `LocalReducedMotion.current` is true.
5. **Adaptive Navigation (`AppNavHost.kt`)**: `NavigationSuiteScaffold` switching automatically between bottom `NavigationBar`, `NavigationRail`, and `NavigationDrawer`.

See also: [DESIGN_TOKENS.md](DESIGN_TOKENS.md), [COMPONENT_LIBRARY.md](COMPONENT_LIBRARY.md), [MOTION_SYSTEM.md](MOTION_SYSTEM.md), [ACCESSIBILITY.md](ACCESSIBILITY.md), and [UI_MIGRATION_CHECKLIST.md](UI_MIGRATION_CHECKLIST.md).
