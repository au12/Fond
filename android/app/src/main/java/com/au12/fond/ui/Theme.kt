package com.au12.fond.ui

import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.au12.fond.R

/** The web app's palette (web/src/app.css), light and dark. */
@Immutable
data class FondColors(
    val paper: Color, val surface: Color, val sunk: Color,
    val ink: Color, val ink2: Color, val ink3: Color,
    val line: Color, val line2: Color,
    val bay: Color, val bayDeep: Color, val onBay: Color, val wash: Color,
    val butter: Color, val butterSoft: Color, val tomato: Color, val tomatoSoft: Color,
    val dark: Boolean,
)

val Light = FondColors(
    paper = Color(0xFFF7F8F3), surface = Color(0xFFFFFFFF), sunk = Color(0xFFEEF0E8),
    ink = Color(0xFF1B241F), ink2 = Color(0xFF536058), ink3 = Color(0xFF87918A),
    line = Color(0xFFDFE3DA), line2 = Color(0xFFC9CFC4),
    bay = Color(0xFF2C4A3A), bayDeep = Color(0xFF1F3629), onBay = Color(0xFFF4F7F1), wash = Color(0xFFE7EEE6),
    butter = Color(0xFFF2D264), butterSoft = Color(0xFFFBF2CB), tomato = Color(0xFFCF4530), tomatoSoft = Color(0xFFFBE6E1),
    dark = false,
)

val Dark = FondColors(
    paper = Color(0xFF111714), surface = Color(0xFF19211C), sunk = Color(0xFF0D1210),
    ink = Color(0xFFE9EDE5), ink2 = Color(0xFFAAB5AC), ink3 = Color(0xFF78847B),
    line = Color(0xFF2A352F), line2 = Color(0xFF3A4740),
    bay = Color(0xFFA5CDB1), bayDeep = Color(0xFFC2E0CB), onBay = Color(0xFF10201A), wash = Color(0xFF1F2C25),
    butter = Color(0xFFE6C555), butterSoft = Color(0xFF3A3418), tomato = Color(0xFFEF7A66), tomatoSoft = Color(0xFF3B1E19),
    dark = true,
)

val LocalFond = staticCompositionLocalOf { Light }

/** Vollkorn for titles and recipe text, Figtree for everything else, as on the web. */
val Serif = FontFamily(
    Font(R.font.vollkorn_regular, FontWeight.Normal),
    Font(R.font.vollkorn_semibold, FontWeight.SemiBold),
    Font(R.font.vollkorn_italic, FontWeight.Normal, FontStyle.Italic),
    Font(R.font.vollkorn_semibold_italic, FontWeight.SemiBold, FontStyle.Italic),
)
val Sans = FontFamily(
    Font(R.font.figtree_regular, FontWeight.Normal),
    Font(R.font.figtree_medium, FontWeight.Medium),
    Font(R.font.figtree_semibold, FontWeight.SemiBold),
    Font(R.font.figtree_bold, FontWeight.Bold),
)

object Type {
    val display = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 32.sp, lineHeight = 35.sp, letterSpacing = (-0.4).sp)
    val title = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 29.sp, letterSpacing = (-0.2).sp)
    val heading = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 24.sp)
    val section = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Italic, fontSize = 17.sp, lineHeight = 22.sp)
    val lead = TextStyle(fontFamily = Serif, fontSize = 17.sp, lineHeight = 26.sp)
    val reading = TextStyle(fontFamily = Serif, fontSize = 17.sp, lineHeight = 27.sp)
    val body = TextStyle(fontFamily = Sans, fontSize = 16.sp, lineHeight = 22.sp)
    val bodyBold = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp)
    val small = TextStyle(fontFamily = Sans, fontSize = 14.sp, lineHeight = 19.sp)
    val label = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 17.sp)
    val tiny = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 15.sp)
}

@Composable
fun FondTheme(theme: String = "auto", content: @Composable () -> Unit) {
    val dark = when (theme) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val c = if (dark) Dark else Light
    val scheme = if (dark) darkColorScheme(
        primary = c.bay, onPrimary = c.onBay, primaryContainer = c.wash, onPrimaryContainer = c.ink,
        secondary = c.bay, onSecondary = c.onBay, secondaryContainer = c.wash, onSecondaryContainer = c.ink,
        tertiary = c.butter, background = c.paper, onBackground = c.ink, surface = c.paper, onSurface = c.ink,
        surfaceVariant = c.sunk, onSurfaceVariant = c.ink2, surfaceContainerLowest = c.sunk, surfaceContainerLow = c.surface,
        surfaceContainer = c.surface, surfaceContainerHigh = c.surface, surfaceContainerHighest = c.wash,
        outline = c.line2, outlineVariant = c.line, error = c.tomato, errorContainer = c.tomatoSoft,
    ) else lightColorScheme(
        primary = c.bay, onPrimary = c.onBay, primaryContainer = c.wash, onPrimaryContainer = c.ink,
        secondary = c.bay, onSecondary = c.onBay, secondaryContainer = c.wash, onSecondaryContainer = c.ink,
        tertiary = c.butter, background = c.paper, onBackground = c.ink, surface = c.paper, onSurface = c.ink,
        surfaceVariant = c.sunk, onSurfaceVariant = c.ink2, surfaceContainerLowest = c.surface, surfaceContainerLow = c.surface,
        surfaceContainer = c.surface, surfaceContainerHigh = c.surface, surfaceContainerHighest = c.wash,
        outline = c.line2, outlineVariant = c.line, error = c.tomato, errorContainer = c.tomatoSoft,
    )
    val base = Typography()
    val typography = Typography(
        displayLarge = base.displayLarge.copy(fontFamily = Serif), displayMedium = base.displayMedium.copy(fontFamily = Serif),
        displaySmall = base.displaySmall.copy(fontFamily = Serif), headlineLarge = base.headlineLarge.copy(fontFamily = Serif),
        headlineMedium = base.headlineMedium.copy(fontFamily = Serif), headlineSmall = base.headlineSmall.copy(fontFamily = Serif),
        titleLarge = base.titleLarge.copy(fontFamily = Serif, fontWeight = FontWeight.SemiBold), titleMedium = base.titleMedium.copy(fontFamily = Sans, fontWeight = FontWeight.SemiBold),
        titleSmall = base.titleSmall.copy(fontFamily = Sans), bodyLarge = base.bodyLarge.copy(fontFamily = Sans), bodyMedium = base.bodyMedium.copy(fontFamily = Sans),
        bodySmall = base.bodySmall.copy(fontFamily = Sans), labelLarge = base.labelLarge.copy(fontFamily = Sans, fontWeight = FontWeight.SemiBold),
        labelMedium = base.labelMedium.copy(fontFamily = Sans), labelSmall = base.labelSmall.copy(fontFamily = Sans),
    )
    CompositionLocalProvider(LocalFond provides c) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
