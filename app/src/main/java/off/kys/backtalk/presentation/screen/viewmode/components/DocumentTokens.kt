package off.kys.backtalk.presentation.screen.viewmode.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import off.kys.backtalk.plugin.model.AccentToken
import off.kys.backtalk.plugin.model.AlignToken
import off.kys.backtalk.plugin.model.Appearance
import off.kys.backtalk.plugin.model.CardVariant
import off.kys.backtalk.plugin.model.DensityToken
import off.kys.backtalk.plugin.model.DividerToken
import off.kys.backtalk.plugin.model.ShapeToken
import off.kys.backtalk.plugin.model.SizeToken
import off.kys.backtalk.plugin.model.SurfaceToken
import off.kys.backtalk.plugin.model.TextTier
import off.kys.backtalk.plugin.model.ToneToken

/**
 * The one place where a plugin's vocabulary becomes a Compose value. A script picks a word, this file
 * owns the colour, the corner and the gap, and a card that names no appearance resolves to exactly what
 * the renderer drew before cards could be styled at all.
 */
internal data class CardStyle(
    val surface: SurfaceToken,
    val shape: Shape,
    val containerColor: Color,
    val borderColor: Color?,
    val shadowElevation: Dp,
    val accentColor: Color,
    val bodyColor: Color,
    val bodyWeight: FontWeight?,
    val bodySize: SizeToken?,
    val alignment: Alignment.Horizontal,
    val divider: DividerToken,
    val density: Float
)

@Composable
internal fun cardStyle(appearance: Appearance?): CardStyle {
    val colors = MaterialTheme.colorScheme
    val surface = appearance?.surface ?: SurfaceToken.NONE
    val accent = when (appearance?.accent) {
        AccentToken.PRIMARY -> colors.primary
        AccentToken.SECONDARY -> colors.secondary
        AccentToken.TERTIARY -> colors.tertiary
        AccentToken.ERROR -> colors.error
        AccentToken.OUTLINE -> colors.outline
        null -> colors.outlineVariant
    }
    val bodyColor = when (appearance?.tone) {
        ToneToken.MUTED -> colors.outline
        ToneToken.EMPHASIZED -> colors.onSurface
        else -> colors.onBackground
    }

    return CardStyle(
        surface = surface,
        shape = when (appearance?.shape) {
            ShapeToken.SQUARE -> RectangleShape
            ShapeToken.PILL -> CircleShape
            else -> RoundedCornerShape(12.dp)
        },
        containerColor = when (surface) {
            SurfaceToken.CARD -> colors.surfaceContainerLow
            SurfaceToken.ELEVATED -> colors.surface
            else -> Color.Transparent
        },
        borderColor = if (surface == SurfaceToken.OUTLINE) accent else null,
        shadowElevation = if (surface == SurfaceToken.ELEVATED) 3.dp else 0.dp,
        accentColor = accent,
        bodyColor = bodyColor,
        bodyWeight = if (appearance?.tone == ToneToken.EMPHASIZED) FontWeight.Bold else null,
        bodySize = appearance?.size,
        alignment = when (appearance?.align) {
            AlignToken.CENTER -> Alignment.CenterHorizontally
            AlignToken.END -> Alignment.End
            else -> Alignment.Start
        },
        divider = appearance?.divider ?: DividerToken.LINE,
        density = when (appearance?.density) {
            DensityToken.TIGHT -> 0.7f
            DensityToken.ROOMY -> 1.4f
            else -> 1f
        }
    )
}

/** The box a plugin asked for. Without a surface token this leaves the modifier untouched. */
internal fun Modifier.cardSurface(style: CardStyle): Modifier =
    if (style.surface == SurfaceToken.NONE) {
        this
    } else {
        this
            .shadow(style.shadowElevation, style.shape, clip = false)
            .clip(style.shape)
            .background(style.containerColor)
            .then(style.borderColor?.let { border(1.dp, it, style.shape) } ?: Modifier)
    }

/**
 * The body text style. The tier picks the voice, the size token picks the step within it and the variant
 * keeps its own scale, so a cell and a feed row of the same tier still read differently.
 */
@Composable
internal fun bodyTextStyle(tier: TextTier, style: CardStyle, variant: CardVariant): TextStyle {
    val type = MaterialTheme.typography
    // compact, default, prominent — the three steps a tier can be read at
    val steps = when {
        tier == TextTier.HEADLINE -> Triple(type.titleLarge, type.headlineSmall, type.headlineMedium)
        tier == TextTier.LEAD -> Triple(type.bodyLarge, type.titleMedium, type.titleLarge)
        tier == TextTier.CAPTION -> Triple(type.labelMedium, type.bodySmall, type.bodyMedium)
        variant == CardVariant.CELL -> Triple(type.bodySmall, type.bodyMedium, type.bodyLarge)
        else -> Triple(type.bodyMedium, type.bodyLarge, type.headlineSmall)
    }
    val base = when (style.bodySize) {
        SizeToken.COMPACT -> steps.first
        SizeToken.PROMINENT -> steps.third
        else -> steps.second
    }
    return style.bodyWeight?.let { base.copy(fontWeight = it) } ?: base
}
