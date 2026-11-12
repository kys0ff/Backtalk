package off.kys.backtalk.presentation.screen.viewmode.components

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import off.kys.backtalk.plugin.model.AccentToken
import off.kys.backtalk.plugin.model.DividerToken
import off.kys.backtalk.plugin.model.NodeStyle
import off.kys.backtalk.plugin.model.ShapeToken
import off.kys.backtalk.plugin.model.SizeToken
import off.kys.backtalk.plugin.model.SpacingToken
import off.kys.backtalk.plugin.model.SurfaceToken
import off.kys.backtalk.plugin.model.TextTier
import off.kys.backtalk.plugin.model.ToneToken
import off.kys.backtalk.plugin.model.WeightToken
import off.kys.backtalk.presentation.theme.Typography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The words a plugin may pick, and exactly what each of them became in the app's own message rows.
 *
 * Nothing here needs a screen: every rule in the renderer is a function from a token to a dimension or a
 * colour, so the look the threads package reproduces can be pinned where it is actually decided. A
 * semantic tree cannot carry a colour, which makes this the only place the colour half of parity is
 * provable — [ThreadsAppearanceTest] measures what these produce once Compose has laid it out.
 */
class DocumentTokenMappingTest {

    private val colors: ColorScheme = lightColorScheme()

    @Test
    fun `the four spacing words are the five steps the app drew with`() {
        assertEquals(0.dp, spacingOf(SpacingToken.NONE))
        assertEquals(4.dp, spacingOf(SpacingToken.TIGHT))
        assertEquals(8.dp, spacingOf(SpacingToken.NORMAL))
        assertEquals(12.dp, spacingOf(SpacingToken.ROOMY))
        assertEquals(16.dp, spacingOf(SpacingToken.WIDE))
    }

    @Test
    fun `the avatar diameters a message row has always used`() {
        assertEquals(20.dp, containerOf(SizeToken.TINY))
        assertEquals(36.dp, containerOf(SizeToken.COMPACT))
        assertEquals(42.dp, containerOf(SizeToken.NORMAL))
        assertEquals(48.dp, containerOf(SizeToken.PROMINENT))

        // A framed glyph is what is left of the disc once the room the plugin asked for is taken off both
        // sides, which is how 42/8, 48/10, 36/8 and 20/4 were all drawn by one rule.
        assertEquals(26.dp, framedGlyph(containerOf(SizeToken.NORMAL), SpacingToken.NORMAL))
        assertEquals(20.dp, framedGlyph(containerOf(SizeToken.COMPACT), SpacingToken.NORMAL))
        assertEquals(12.dp, framedGlyph(containerOf(SizeToken.TINY), SpacingToken.TIGHT))
        assertEquals(MIN_GLYPH, framedGlyph(containerOf(SizeToken.TINY), SpacingToken.WIDE))

        assertEquals(12.dp, glyphOf(SizeToken.TINY))
        assertEquals(18.dp, glyphOf(SizeToken.COMPACT))
        assertEquals(24.dp, glyphOf(SizeToken.NORMAL))
        assertEquals(32.dp, glyphOf(SizeToken.PROMINENT))
    }

    @Test
    fun `a card edge is square and a quote box is rounded twelve`() {
        assertEquals(RoundedCornerShape(12.dp), shapeOf(ShapeToken.ROUNDED))
        assertEquals(RectangleShape, shapeOf(ShapeToken.SQUARE))
        assertEquals(CircleShape, shapeOf(ShapeToken.PILL))
    }

    @Test
    fun `an outline box is the screen colour edged with the variant`() {
        // The quote's box: opaque, so anything scrolling behind it stays out of the quotation, and edged
        // rather than shadowed, which is what made it read as somebody else's words.
        assertEquals(colors.surface, containerColorOf(SurfaceToken.OUTLINE, colors))
        assertEquals(colors.outlineVariant, borderColorOf(SurfaceToken.OUTLINE, colors))
        assertEquals(colors.onBackground, contentColorOf(SurfaceToken.OUTLINE, ToneToken.DEFAULT, colors.primary, colors))

        assertEquals(colors.surfaceContainerLow, containerColorOf(SurfaceToken.CARD, colors))
        assertNull(borderColorOf(SurfaceToken.CARD, colors))
        assertEquals(colors.primaryContainer, containerColorOf(SurfaceToken.PRIMARY_CONTAINER, colors))
        assertEquals(colors.secondaryContainer, containerColorOf(SurfaceToken.SECONDARY_CONTAINER, colors))
        assertNull(borderColorOf(SurfaceToken.NONE, colors))
    }

    @Test
    fun `the soft accent is the one a plain rule and a connector are drawn with`() {
        // A node that names no accent is a separator, and the app's separators were always the variant.
        assertEquals(colors.outlineVariant, accentColorOf(AccentToken.OUTLINE_VARIANT, colors))
        assertEquals(colors.outlineVariant, accentColorOf(NodeStyle().accent, colors))
        assertEquals(colors.outline, accentColorOf(AccentToken.OUTLINE, colors))
        assertEquals(colors.primary, accentColorOf(AccentToken.PRIMARY, colors))

        // A rule used as content ends a block at full weight; the hairline between two rows does not.
        assertEquals(colors.outlineVariant, ruleColor(colors.outlineVariant, vertical = false, solid = true))
        assertEquals(
            colors.outlineVariant.copy(alpha = 0.4f),
            ruleColor(colors.outlineVariant, vertical = false, solid = false)
        )
        assertEquals(colors.outlineVariant, ruleColor(colors.outlineVariant, vertical = true, solid = false))
    }

    @Test
    fun `a card closes either flush and half-visible or not at all`() {
        assertEquals(colors.outlineVariant.copy(alpha = 0.4f), dividerColor(DividerToken.HAIRLINE, colors))
        assertEquals(colors.outlineVariant, dividerColor(DividerToken.SOLID, colors))
        assertNull(dividerColor(DividerToken.NONE, colors))
    }

    @Test
    fun `the accent tone is the node's own accent and nothing else`() {
        assertEquals(
            colors.primary,
            contentColorOf(SurfaceToken.NONE, ToneToken.ACCENT, colors.primary, colors)
        )
        assertEquals(colors.outline, contentColorOf(SurfaceToken.NONE, ToneToken.MUTED, colors.primary, colors))
        assertEquals(
            colors.onPrimaryContainer,
            contentColorOf(SurfaceToken.PRIMARY_CONTAINER, ToneToken.MUTED, colors.primary, colors)
        )
    }

    @Test
    fun `weight is its own word and only an emphasized tone implies bold`() {
        assertEquals(FontWeight.Medium, weightOf(WeightToken.MEDIUM, ToneToken.DEFAULT))
        assertEquals(FontWeight.Bold, weightOf(WeightToken.BOLD, ToneToken.MUTED))
        assertEquals(FontWeight.SemiBold, weightOf(WeightToken.SEMIBOLD, ToneToken.DEFAULT))
        assertEquals(FontWeight.Normal, weightOf(WeightToken.REGULAR, ToneToken.EMPHASIZED))
        assertEquals(FontWeight.Bold, weightOf(null, ToneToken.EMPHASIZED))
        assertNull(weightOf(null, ToneToken.DEFAULT))
    }

    @Test
    fun `every rung a threads row reads at`() {
        val type = Typography

        // A feed post and a reply are the body voice; the head is display type and a quote reads small.
        assertEquals(type.bodyLarge, textStyleOf(TextTier.BODY, SizeToken.NORMAL, null, ToneToken.DEFAULT, type))
        assertEquals(type.bodyMedium, textStyleOf(TextTier.BODY, SizeToken.COMPACT, null, ToneToken.DEFAULT, type))
        assertEquals(type.headlineSmall, textStyleOf(TextTier.HEADLINE, SizeToken.NORMAL, null, ToneToken.DEFAULT, type))
        assertEquals(type.titleMedium, textStyleOf(TextTier.LEAD, SizeToken.NORMAL, null, ToneToken.DEFAULT, type))
        assertEquals(type.bodySmall, textStyleOf(TextTier.CAPTION, SizeToken.NORMAL, null, ToneToken.DEFAULT, type))
        assertEquals(type.labelSmall, textStyleOf(TextTier.LABEL, SizeToken.COMPACT, null, ToneToken.DEFAULT, type))

        // The words that carry an author line, and the count under a quote, at the weights they had.
        assertEquals(
            type.bodyLarge.copy(fontWeight = FontWeight.Bold),
            textStyleOf(TextTier.BODY, SizeToken.NORMAL, WeightToken.BOLD, ToneToken.DEFAULT, type)
        )
        assertEquals(
            type.labelSmall.copy(fontWeight = FontWeight.Medium),
            textStyleOf(TextTier.LABEL, SizeToken.COMPACT, WeightToken.MEDIUM, ToneToken.DEFAULT, type)
        )
        // `tiny` exists so one word sizes a container; as type it reads at the compact rung, not smaller.
        assertEquals(type.bodyMedium, textStyleOf(TextTier.BODY, SizeToken.TINY, null, ToneToken.DEFAULT, type))
    }

    @Test
    fun `a per-edge padding word replaces the box's own on that edge only`() {
        val style = NodeStyle(
            pad = SpacingToken.NORMAL,
            padStart = SpacingToken.WIDE,
            padEnd = SpacingToken.WIDE,
            padBottom = SpacingToken.TIGHT
        )
        val padding = paddingOf(style)

        assertEquals(16.dp, padding.calculateLeftPadding(LayoutDirection.Ltr) as Dp)
        assertEquals(8.dp, padding.calculateTopPadding())
        assertEquals(16.dp, padding.calculateRightPadding(LayoutDirection.Ltr) as Dp)
        assertEquals(4.dp, padding.calculateBottomPadding())

        // A box that names no padding word has none: the host's own room is what a row is drawn with.
        assertEquals(false, hasPadding(NodeStyle()))
        assertEquals(true, hasPadding(NodeStyle(pad = SpacingToken.WIDE)))
        assertEquals(true, hasPadding(NodeStyle(padTop = SpacingToken.TIGHT)))
    }

    private companion object {
        /** The floor a framed glyph never goes below, however much room is asked for inside it. */
        val MIN_GLYPH = 12.dp
    }
}
