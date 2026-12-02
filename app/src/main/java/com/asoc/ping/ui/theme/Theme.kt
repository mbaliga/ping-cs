package com.asoc.ping.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.asoc.ping.R
import com.asystemofcells.hyle.RadiantHues
import com.asystemofcells.hyle.theme.HyleColors
import com.asystemofcells.hyle.theme.LocalHyleColors
import com.asystemofcells.hyle.theme.darkHyleColors
import com.asystemofcells.hyle.theme.lightHyleColors

/** Provenance hues for AI text: on-device (radium) and cloud (cold cyan). Always paired with a glyph. */
@Immutable
data class ProvenanceColors(val local: Color, val cloud: Color)

val LocalProvenanceColors = staticCompositionLocalOf { ProvenanceColors(Color(RadiantHues.RADIUM), Color(RadiantHues.COLD_CYAN)) }

/** Hyle Grotesk Plus, Hyle's UI face (SIL OFL 1.1; notice in assets/licenses). */
val HyleGrotesk = FontFamily(
    Font(R.font.hyle_grotesk_plus_light, FontWeight.Light),
    Font(R.font.hyle_grotesk_plus_regular, FontWeight.Normal),
    Font(R.font.hyle_grotesk_plus_medium, FontWeight.Medium),
    Font(R.font.hyle_grotesk_plus_bold, FontWeight.Bold),
)

/** Material 3 is the plumbing under Hyle's cells (they read MaterialTheme typography); its scheme is Hyle's palette. */
internal fun HyleColors.toMaterial(dark: Boolean): ColorScheme {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = violet, onPrimary = onViolet,
        primaryContainer = violetDim, onPrimaryContainer = textHigh,
        secondary = violet, onSecondary = onViolet,
        secondaryContainer = violetDim, onSecondaryContainer = textHigh,
        tertiary = cyan, onTertiary = ink,
        background = ink, onBackground = textHigh,
        surface = ink, onSurface = textHigh,
        surfaceVariant = raised, onSurfaceVariant = textMid,
        surfaceContainerLowest = ink, surfaceContainerLow = raised, surfaceContainer = raised,
        surfaceContainerHigh = inset, surfaceContainerHighest = inset,
        surfaceBright = inset, surfaceDim = ink,
        outline = outline, outlineVariant = hairline,
        error = if (dark) PingTokens.DarkErrorText else PingTokens.LightErrorText, onError = if (dark) ink else Color.White,
        inverseSurface = textHigh, inverseOnSurface = ink, inversePrimary = violetHover,
        scrim = Color.Black,
    )
}

private fun t(size: Int, line: Int, w: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = HyleGrotesk, fontSize = size.sp, lineHeight = line.sp, fontWeight = w)

/** Hyle's type scale (tokens fontSize* in sp) on Hyle Grotesk. */
internal val HyleTypography = Typography(
    displaySmall = t(32, 40, FontWeight.Light),
    headlineMedium = t(24, 30, FontWeight.Medium),
    headlineSmall = t(24, 30, FontWeight.Medium),
    titleLarge = t(20, 26, FontWeight.Medium),
    titleMedium = t(16, 22, FontWeight.Medium),
    titleSmall = t(14, 20, FontWeight.Medium),
    bodyLarge = t(16, 24),
    bodyMedium = t(14, 21),
    bodySmall = t(12, 18),
    labelLarge = t(14, 20, FontWeight.Medium),
    labelMedium = t(12, 16, FontWeight.Medium),
    labelSmall = t(11, 14, FontWeight.Medium),
)

/**
 * Ping on Hyle. Dark is primary; light is for print and bright rooms. Provides Hyle's
 * [LocalHyleColors] (read by every Hyle cell), Material's scheme mapped from it, and Ping's
 * provenance colours.
 */
@Composable
fun CsAppTheme(useDarkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val hyle = if (useDarkTheme) darkHyleColors() else lightHyleColors()
    val prov = if (useDarkTheme) ProvenanceColors(Color(RadiantHues.RADIUM), Color(RadiantHues.COLD_CYAN))
    else ProvenanceColors(PingTokens.LightRadium, PingTokens.LightCyan)
    CompositionLocalProvider(LocalHyleColors provides hyle, LocalProvenanceColors provides prov) {
        MaterialTheme(colorScheme = hyle.toMaterial(useDarkTheme), typography = HyleTypography, content = content)
    }
}
