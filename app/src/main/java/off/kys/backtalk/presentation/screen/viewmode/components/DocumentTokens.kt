package off.kys.backtalk.presentation.screen.viewmode.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import off.kys.backtalk.plugin.model.AccentToken
import off.kys.backtalk.plugin.model.AlignToken
import off.kys.backtalk.plugin.model.DividerToken
import off.kys.backtalk.plugin.model.JustifyToken
import off.kys.backtalk.plugin.model.NodeStyle
import off.kys.backtalk.plugin.model.PlaceToken
import off.kys.backtalk.plugin.model.ShapeToken
import off.kys.backtalk.plugin.model.SizeToken
import off.kys.backtalk.plugin.model.SpacingToken
import off.kys.backtalk.plugin.model.SurfaceToken
import off.kys.backtalk.plugin.model.TextTier
import off.kys.backtalk.plugin.model.ToneToken
import off.kys.backtalk.plugin.model.WeightToken

/**
 * The one place where a plugin's vocabulary becomes a Compose value. A script picks a word, this file owns
 * the colour, the corner and the gap, and a node that names no tokens resolves to what the renderer drew
 * before anything could be styled at all.
 *
 * Every rule lives in a plain function that takes the theme as an argument, so a dimension or a colour can
 * be read back and asserted without a screen to draw it on. [nodeStyle] and [textStyle] are the thin
 * Compose wrappers that hand those functions the current [MaterialTheme].
 */
internal data class DrawnStyle(
    val gap: Dp,

    /** The room inside the box: [NodeStyle.pad] on every edge, with the per-edge words winning. */
    val padding: PaddingValues,
    val hasPadding: Boolean,
    val shape: Shape,
    val containerColor: Color,
    val borderColor: Color?,
    val shadowElevation: Dp,
    val accentColor: Color,
    val contentColor: Color,
    val contentWeight: FontWeight?,

    /** The glyph a bare `icon` draws, and the label of a chip's. */
    val glyphSize: Dp,

    /** The edge an `icon` with a surface is drawn at — the avatar, the mini avatar, the badge. */
    val containerSize: Dp
)

@Composable
internal fun nodeStyle(style: NodeStyle): DrawnStyle {
    val colors = MaterialTheme.colorScheme
    return DrawnStyle(
        gap = spacingOf(style.gap),
        padding = paddingOf(style),
        hasPadding = hasPadding(style),
        shape = shapeOf(style.shape),
        containerColor = containerColorOf(style.surface, colors),
        borderColor = borderColorOf(style.surface, colors),
        shadowElevation = shadowOf(style.surface),
        accentColor = accentColorOf(style.accent, colors),
        contentColor = contentColorOf(style.surface, style.tone, accentColorOf(style.accent, colors), colors),
        contentWeight = weightOf(style.weight, style.tone),
        glyphSize = glyphOf(style.size),
        containerSize = containerOf(style.size)
    )
}

/** How far apart a node's children sit. Four words, and the renderer owns the steps. */
internal fun spacingOf(token: SpacingToken): Dp = when (token) {
    SpacingToken.NONE -> 0.dp
    SpacingToken.TIGHT -> 4.dp
    SpacingToken.NORMAL -> 8.dp
    SpacingToken.ROOMY -> 12.dp
    SpacingToken.WIDE -> 16.dp
}

/**
 * The room inside a box. A per-edge word replaces [NodeStyle.pad] on that edge alone, which is how a card
 * keeps 16 dp from the screen edge and 8 dp from the rule under it without ever naming a dimension.
 */
internal fun paddingOf(style: NodeStyle): PaddingValues = PaddingValues(
    start = style.padStart?.let(::spacingOf) ?: spacingOf(style.pad),
    top = style.padTop?.let(::spacingOf) ?: spacingOf(style.pad),
    end = style.padEnd?.let(::spacingOf) ?: spacingOf(style.pad),
    bottom = style.padBottom?.let(::spacingOf) ?: spacingOf(style.pad)
)

internal fun hasPadding(style: NodeStyle): Boolean =
    listOf(
        style.pad, style.padStart, style.padTop, style.padEnd, style.padBottom
    ).any { it != null && it != SpacingToken.NONE }

internal fun shapeOf(token: ShapeToken): Shape = when (token) {
    ShapeToken.SQUARE -> RectangleShape
    ShapeToken.ROUNDED -> RoundedCornerShape(12.dp)
    ShapeToken.PILL -> CircleShape
}

/**
 * The glyph a node draws when it has no container of its own. `size` on an icon is the same word doing a
 * different job, and this is the pair the renderer resolves it to.
 */
internal fun glyphOf(size: SizeToken): Dp = when (size) {
    SizeToken.TINY -> 12.dp
    SizeToken.COMPACT -> 18.dp
    SizeToken.NORMAL -> 24.dp
    SizeToken.PROMINENT -> 32.dp
}

/**
 * The edge of a container drawn around a glyph — an avatar, a mini avatar, a tinted badge. The steps are
 * the ones the app's own message rows have always used, and the glyph is what is left of them once the
 * padding the plugin asked for is taken off both sides.
 */
internal fun containerOf(size: SizeToken): Dp = when (size) {
    SizeToken.TINY -> 20.dp
    SizeToken.COMPACT -> 36.dp
    SizeToken.NORMAL -> 42.dp
    SizeToken.PROMINENT -> 48.dp
}

internal fun framedGlyph(container: Dp, pad: SpacingToken): Dp =
    (container - spacingOf(pad) * 2).coerceAtLeast(MIN_GLYPH)

private val MIN_GLYPH = 12.dp

internal fun weightOf(weight: WeightToken?, tone: ToneToken): FontWeight? = when (weight) {
    WeightToken.REGULAR -> FontWeight.Normal
    WeightToken.MEDIUM -> FontWeight.Medium
    WeightToken.SEMIBOLD -> FontWeight.SemiBold
    WeightToken.BOLD -> FontWeight.Bold
    null -> if (tone == ToneToken.EMPHASIZED) FontWeight.Bold else null
}

internal fun containerColorOf(surface: SurfaceToken, colors: ColorScheme): Color = when (surface) {
    SurfaceToken.NONE -> Color.Transparent
    SurfaceToken.CARD -> colors.surfaceContainerLow
    // A quote is drawn on the screen's own colour and edged away from it, which is the only way a box
    // nested in a row still reads as somebody else's words.
    SurfaceToken.OUTLINE -> colors.surface
    SurfaceToken.ELEVATED -> colors.surface
    SurfaceToken.PRIMARY_CONTAINER -> colors.primaryContainer
    SurfaceToken.SECONDARY_CONTAINER -> colors.secondaryContainer
    SurfaceToken.INVERSE -> colors.inverseSurface
}

internal fun borderColorOf(surface: SurfaceToken, colors: ColorScheme): Color? = when (surface) {
    SurfaceToken.OUTLINE -> colors.outlineVariant
    else -> null
}

internal fun shadowOf(surface: SurfaceToken): Dp = if (surface == SurfaceToken.ELEVATED) 3.dp else 0.dp

internal fun accentColorOf(accent: AccentToken, colors: ColorScheme): Color = when (accent) {
    AccentToken.PRIMARY -> colors.primary
    AccentToken.SECONDARY -> colors.secondary
    AccentToken.TERTIARY -> colors.tertiary
    AccentToken.ERROR -> colors.error
    AccentToken.OUTLINE -> colors.outline
    AccentToken.OUTLINE_VARIANT -> colors.outlineVariant
}

/** What a tinted container expects its content in, before the plugin's own tone word gets a say. */
internal fun contentColorOf(
    surface: SurfaceToken,
    tone: ToneToken,
    accent: Color,
    colors: ColorScheme
): Color = when (surface) {
    SurfaceToken.PRIMARY_CONTAINER -> colors.onPrimaryContainer
    SurfaceToken.SECONDARY_CONTAINER -> colors.onSecondaryContainer
    SurfaceToken.INVERSE -> colors.inverseOnSurface
    else -> when (tone) {
        ToneToken.MUTED -> colors.outline
        ToneToken.EMPHASIZED -> colors.onSurface
        ToneToken.ACCENT -> accent
        ToneToken.DEFAULT -> colors.onBackground
    }
}

/** The box a node asked for. Without a surface this leaves the modifier untouched. */
internal fun Modifier.applyNodeStyle(drawn: DrawnStyle): Modifier =
    if (drawn.containerColor == Color.Transparent && drawn.borderColor == null) {
        this
    } else {
        this
            .shadow(drawn.shadowElevation, drawn.shape, clip = false)
            .clip(drawn.shape)
            .background(drawn.containerColor)
            .then(drawn.borderColor?.let { border(1.dp, it, drawn.shape) } ?: Modifier)
    }

/**
 * A rule is always drawn softer than a border, and a connector keeps its full weight. `solid` is the word
 * for a separation that ends a block rather than one that merely steps it down.
 */
internal fun ruleColor(accent: Color, vertical: Boolean, solid: Boolean): Color =
    if (vertical || solid) accent else accent.copy(alpha = 0.4f)

/** The line a card closes with, in the colour the card's own box is edged with. */
internal fun dividerColor(divider: DividerToken, colors: ColorScheme): Color? = when (divider) {
    DividerToken.NONE -> null
    DividerToken.HAIRLINE -> colors.outlineVariant.copy(alpha = 0.4f)
    DividerToken.SOLID -> colors.outlineVariant
}

/**
 * The voice of a text node. The tier picks the ladder and the size token picks the step within it, so the
 * same tier reads small in a cell and large in a heading without a plugin ever naming an sp.
 */
@Composable
internal fun textStyle(tier: TextTier, style: NodeStyle): TextStyle =
    textStyleOf(tier, style.size, style.weight, style.tone, MaterialTheme.typography)

/**
 * The ladder itself, one step per size word. `tiny` reads at the compact rung of every tier: it exists so
 * the same word can size an avatar and a piece of type, not because a fifth line of text was missing.
 */
internal fun textStyleOf(
    tier: TextTier,
    size: SizeToken,
    weight: WeightToken?,
    tone: ToneToken,
    type: Typography
): TextStyle {
    val steps = when (tier) {
        TextTier.HEADLINE -> listOf(type.titleLarge, type.titleLarge, type.headlineSmall, type.headlineMedium)
        TextTier.LEAD -> listOf(type.bodyLarge, type.bodyLarge, type.titleMedium, type.titleLarge)
        TextTier.BODY -> listOf(type.bodyMedium, type.bodyMedium, type.bodyLarge, type.headlineSmall)
        TextTier.CAPTION -> listOf(type.labelMedium, type.labelMedium, type.bodySmall, type.bodyMedium)
        TextTier.LABEL -> listOf(type.labelSmall, type.labelSmall, type.labelMedium, type.labelLarge)
        TextTier.MICRO -> listOf(type.labelSmall, type.labelSmall, type.labelSmall, type.bodySmall)
    }
    val base = steps[size.ordinal]
    val emphasized = weightOf(weight, tone)
    return emphasized?.let { base.copy(fontWeight = it) } ?: base
}

/**
 * Display type needs its own leading: SmartText takes a separate line height, so a heading that kept only
 * the body's would come out squashed.
 */
@Composable
internal fun textLineHeight(tier: TextTier, style: NodeStyle): TextUnit =
    if (tier == TextTier.HEADLINE || tier == TextTier.LEAD) textStyle(tier, style).lineHeight
    else TextUnit.Unspecified

internal fun crossAlignment(align: AlignToken): Alignment.Horizontal = when (align) {
    AlignToken.CENTER -> Alignment.CenterHorizontally
    AlignToken.END -> Alignment.End
    else -> Alignment.Start
}

/** `stretch` is not an alignment: it asks the row to size itself to its tallest child instead. */
internal fun mainAlignment(align: AlignToken): Alignment.Vertical = when (align) {
    AlignToken.CENTER -> Alignment.CenterVertically
    AlignToken.END -> Alignment.Bottom
    else -> Alignment.Top
}

internal fun placeOf(place: PlaceToken): Alignment = when (place) {
    PlaceToken.TOP_START -> Alignment.TopStart
    PlaceToken.TOP_CENTER -> Alignment.TopCenter
    PlaceToken.TOP_END -> Alignment.TopEnd
    PlaceToken.CENTER_START -> Alignment.CenterStart
    PlaceToken.CENTER -> Alignment.Center
    PlaceToken.CENTER_END -> Alignment.CenterEnd
    PlaceToken.BOTTOM_START -> Alignment.BottomStart
    PlaceToken.BOTTOM_CENTER -> Alignment.BottomCenter
    PlaceToken.BOTTOM_END -> Alignment.BottomEnd
}

/**
 * Two ways to lay children along one axis: step them apart, or spread them across what is left over. A
 * spread ignores the gap, which is why a plugin picks one word or the other rather than both.
 */
internal fun rowArrangement(gap: Dp, justify: JustifyToken): Arrangement.Horizontal = when (justify) {
    JustifyToken.SPACE_BETWEEN -> Arrangement.SpaceBetween
    JustifyToken.SPACE_AROUND -> Arrangement.SpaceAround
    else -> Arrangement.spacedBy(gap, justify.rowAlignment())
}

internal fun columnArrangement(gap: Dp, justify: JustifyToken): Arrangement.Vertical = when (justify) {
    JustifyToken.SPACE_BETWEEN -> Arrangement.SpaceBetween
    JustifyToken.SPACE_AROUND -> Arrangement.SpaceAround
    else -> Arrangement.spacedBy(gap, justify.columnAlignment())
}

private fun JustifyToken.rowAlignment(): Alignment.Horizontal = when (this) {
    JustifyToken.CENTER -> Alignment.CenterHorizontally
    JustifyToken.END -> Alignment.End
    else -> Alignment.Start
}

private fun JustifyToken.columnAlignment(): Alignment.Vertical = when (this) {
    JustifyToken.CENTER -> Alignment.CenterVertically
    JustifyToken.END -> Alignment.Bottom
    else -> Alignment.Top
}
