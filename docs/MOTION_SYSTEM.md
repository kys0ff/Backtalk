# Motion System — iRemindMe

- **Theme Motion Scheme**: `IRemindMeTheme` applies `MotionScheme.expressive()` on `MaterialExpressiveTheme`, switching automatically to `MotionScheme.standard()` when `LocalReducedMotion.current` (`ANIMATOR_DURATION_SCALE == 0f`) is true.
- **Navigation Transitions (`AppNavHost.kt`)**: Fade-through + subtle spatial horizontal slide (`it / 12`) using `MotionTokens.intOffsetSpatialSpring()`, collapsing to `EnterTransition.None` / `ExitTransition.None` under reduced motion.
- **Predictive Back**: Enabled in `AndroidManifest.xml` via `android:enableOnBackInvokedCallback="true"`.
- **Performance Rule**: Never animate 35+ `ColorScheme` tokens simultaneously in `Theme.kt`; keep motion focused on spatial layout, navigation, and expressive indicators.
