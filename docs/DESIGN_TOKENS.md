# Design Tokens — iRemindMe

## Spacing (`presentation/theme/Spacing.kt`)
- `xxs = 2.dp`, `xs = 4.dp`, `sm = 8.dp`, `md = 12.dp`, `lg = 16.dp`, `lgPlus = 20.dp`, `xl = 24.dp`, `xxl = 32.dp`, `xxxl = 40.dp`, `huge = 48.dp`
- `minTouchTarget = 48.dp`
- Provided via `LocalSpacing`.

## Shapes (`presentation/theme/Shape.kt`)
- `extraSmall = 4.dp`, `small = 8.dp`, `medium = 12.dp`, `large = 16.dp`, `extraLarge = 28.dp`
- `expressiveGroupShape(index, count, outerCorner = 20.dp, innerCorner = 4.dp)`

## Color Roles (`presentation/theme/Color.kt`)
- Full Material 3 `ColorScheme`: `primary`, `secondary`, `tertiary`, `error` + containers, `surfaceContainerLowest..Highest`, `outline`, `outlineVariant`, `inverse*`, `scrim`.
- `withAmoledSurfaces()` overrides surface/background tokens to `#000000`–`#222226` while preserving accent contrast.

## Motion (`presentation/theme/Spacing.kt`)
- `FastDurationMillis = 150`, `MediumDurationMillis = 250`, `SlowDurationMillis = 400`
- `expressiveSpatialSpring()` (`stiffness = 500f`, `dampingRatio = 0.8f`; non-bouncy high-stiffness fallback when reduced motion is active).
