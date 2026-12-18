package com.yugentech.neev.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yugentech.neev.R

/** A neutral page, so the blocks of section colour stand out, and a few marks that always mean the same thing. */
@Immutable
data class NeevColors(
    val isDark: Boolean,
    val paper: Color,
    val sheet: Color,
    val ink: Color,
    val inkSoft: Color,
    val rule: Color,
    /** Overdue, owed or short. */
    val oxide: Color,
    val onOxide: Color,
    /** Received, done or in credit. */
    val settled: Color,
    /** Waiting, or only half there. */
    val caution: Color,
    val costs: CostColors
)

/** The parts of the cost chart. Checked as a set for colour-blind readers, so change them together. */
@Immutable
data class CostColors(val labour: Color, val material: Color, val subcontract: Color, val other: Color)

private val Light = NeevColors(
    isDark = false,
    paper = Color(0xFFF1F1EC),
    sheet = Color(0xFFFFFFFF),
    ink = Color(0xFF0B0B0B),
    inkSoft = Color(0xFF5C5C57),
    rule = Color(0xFFE2E2DA),
    oxide = Color(0xFFB23A22),
    onOxide = Color(0xFFFFFFFF),
    settled = Color(0xFF1B6B4A),
    caution = Color(0xFF7A5600),
    costs = CostColors(Color(0xFFC2500F), Color(0xFF7B3FA0), Color(0xFFA87900), Color(0xFF007A9E))
)

private val Dark = NeevColors(
    isDark = true,
    paper = Color(0xFF0A0A0A),
    sheet = Color(0xFF1A1A1A),
    ink = Color(0xFFF5F5F5),
    inkSoft = Color(0xFFA6A6A1),
    rule = Color(0xFF2E2E2B),
    oxide = Color(0xFFFF9A7F),
    onOxide = Color(0xFF3F0D02),
    settled = Color(0xFF78D3A8),
    caution = Color(0xFFE9C162),
    costs = CostColors(Color(0xFFE0702C), Color(0xFFA66BD0), Color(0xFFB58A14), Color(0xFF1E9CB0))
)

/** Text on the light blocks. */
private val BlockInk = Color(0xFF0B0B0B)

/**
 * Each part of the app has its own colour. [fill] is for solid blocks with [onFill] written on them,
 * the same in both themes. The other two are for marks and text on a sheet.
 */
enum class Section(val fill: Color, val onFill: Color, private val onLight: Color, private val onDark: Color) {
    OVERVIEW(Color(0xFF2F5BE8), Color.White, Color(0xFF2349C0), Color(0xFF9DB5FF)),
    LABOUR(Color(0xFFFF8F45), BlockInk, Color(0xFFA6400A), Color(0xFFFFA366)),
    MONEY(Color(0xFF3CC47C), BlockInk, Color(0xFF176840), Color(0xFF5FD598)),
    MATERIAL(Color(0xFFB794FF), BlockInk, Color(0xFF6A3AA8), Color(0xFFC9AEFF)),
    TASKS(Color(0xFF45C8DA), BlockInk, Color(0xFF0A6475), Color(0xFF63D3E3)),
    REPORTS(Color(0xFFB5305C), Color.White, Color(0xFFA02C56), Color(0xFFFF9DBC)),
    PARTIES(Color(0xFFFFCB45), BlockInk, Color(0xFF775600), Color(0xFFFFD365));

    /** Secondary text on [fill]. */
    val onFillSoft: Color get() = onFill.copy(alpha = 0.9f)

    /** For marks, icons and text on a sheet or the page. */
    val accent: Color @Composable get() = if (Neev.colors.isDark) onDark else onLight

    /** A pale wash of the colour to sit behind its text and icons. */
    val tint: Color
        @Composable get() = accent.copy(alpha = if (Neev.colors.isDark) 0.16f else 0.12f).compositeOver(Neev.colors.sheet)
}

private val LocalNeevColors = staticCompositionLocalOf { Light }
private val LocalSection = staticCompositionLocalOf { Section.OVERVIEW }

object Neev {
    val colors: NeevColors
        @Composable get() = LocalNeevColors.current
    val section: Section
        @Composable get() = LocalSection.current
}

/** Gives everything inside the colour of [section]. */
@Composable
fun InSection(section: Section, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalSection provides section, content = content)

/** Digits of equal width, so columns of money line up. */
private const val TABULAR = "tnum"

@OptIn(ExperimentalTextApi::class)
private fun anek(width: Float) = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold).map { weight ->
        Font(
            R.font.anek_latin,
            weight = weight,
            variationSettings = FontVariation.Settings(
                FontVariation.weight(weight.weight), FontVariation.width(width)
            )
        )
    }
)

private val Text = anek(width = 100f)

/** The narrow cut, for headings and large figures. */
private val Narrow = anek(width = 80f)

private fun TextStyle.text(weight: FontWeight = FontWeight.Normal) =
    copy(fontFamily = Text, fontWeight = weight, letterSpacing = 0.sp)

private fun TextStyle.heading() =
    copy(fontFamily = Narrow, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp, fontFeatureSettings = TABULAR)

private val type = Typography().run {
    copy(
        displayLarge = displayLarge.heading(),
        displayMedium = displayMedium.heading(),
        displaySmall = displaySmall.heading().copy(fontSize = 54.sp, lineHeight = 58.sp, fontWeight = FontWeight.Medium),
        headlineLarge = headlineLarge.heading().copy(fontSize = 38.sp, lineHeight = 42.sp),
        headlineMedium = headlineMedium.heading(),
        headlineSmall = headlineSmall.heading(),
        titleLarge = titleLarge.heading(),
        titleMedium = titleMedium.heading().copy(fontSize = 19.sp, lineHeight = 24.sp),
        titleSmall = titleSmall.text(FontWeight.SemiBold),
        bodyLarge = bodyLarge.text(),
        bodyMedium = bodyMedium.text(),
        bodySmall = bodySmall.text(),
        labelLarge = labelLarge.text(FontWeight.SemiBold),
        labelMedium = labelMedium.text(FontWeight.Medium),
        labelSmall = labelSmall.text(FontWeight.Medium)
    )
}

/** For amounts and quantities in lists. */
val TextStyle.figures: TextStyle get() = copy(fontFeatureSettings = TABULAR, fontWeight = FontWeight.SemiBold)

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun NeevTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = if (dark) Dark else Light
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = c.ink, onPrimary = c.paper,
        primaryContainer = c.ink, onPrimaryContainer = c.paper,
        secondary = c.inkSoft, onSecondary = c.paper,
        secondaryContainer = c.rule, onSecondaryContainer = c.ink,
        tertiary = c.oxide, onTertiary = c.onOxide,
        background = c.paper, onBackground = c.ink,
        surface = c.paper, onSurface = c.ink,
        surfaceVariant = c.sheet, onSurfaceVariant = c.inkSoft,
        surfaceContainerLowest = c.sheet, surfaceContainerLow = c.sheet,
        surfaceContainer = c.sheet, surfaceContainerHigh = c.sheet, surfaceContainerHighest = c.sheet,
        surfaceTint = Color.Transparent,
        outline = c.inkSoft, outlineVariant = c.rule,
        error = c.oxide, onError = c.onOxide
    )
    CompositionLocalProvider(LocalNeevColors provides c) {
        MaterialTheme(colorScheme = scheme, typography = type, shapes = shapes, content = content)
    }
}
