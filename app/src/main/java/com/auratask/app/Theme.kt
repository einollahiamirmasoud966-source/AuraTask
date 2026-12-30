package com.auratask.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp

object Aura {
    val Teal = Color(0xFF0E7C6B)
    val TealBright = Color(0xFF35C4A8)
    val TealDeep = Color(0xFF0A5C50)
    val Amber = Color(0xFFD97706)
    val AmberSoft = Color(0xFFF2B25C)
    val Coral = Color(0xFFE05252)
    val Sky = Color(0xFF2E7FC2)
    val Sage = Color(0xFF5B8C5A)
}

val LocalAuraDark = compositionLocalOf { true }

val AuraAccentPalette = listOf(
    0xFF0E7C6BL,
    0xFF2FA36BL,
    0xFFD97706L,
    0xFFD64545L,
    0xFF2E7FC2L,
    0xFFC2517DL,
    0xFF7C5CBFL,
    0xFF14919BL,
)

private val DarkColors = darkColorScheme(
    primary = Aura.TealBright,
    onPrimary = Color(0xFF04241D),
    primaryContainer = Color(0xFF14584B),
    onPrimaryContainer = Color(0xFFB9F0E1),
    secondary = Aura.AmberSoft,
    onSecondary = Color(0xFF3A2403),
    secondaryContainer = Color(0xFF4A3410),
    onSecondaryContainer = Color(0xFFFFDFB0),
    tertiary = Color(0xFF9CC5E5),
    background = Color(0xFF0C1715),
    onBackground = Color(0xFFEAF3EE),
    surface = Color(0xFF16221F),
    onSurface = Color(0xFFEAF3EE),
    surfaceVariant = Color(0xFF20302B),
    onSurfaceVariant = Color(0xFFA9BDB2),
    surfaceContainerLowest = Color(0xFF101C19),
    surfaceContainerLow = Color(0xFF14211E),
    surfaceContainer = Color(0xFF182622),
    surfaceContainerHigh = Color(0xFF1E2F2A),
    surfaceContainerHighest = Color(0xFF263A33),
    outline = Color(0xFF33473F),
    outlineVariant = Color(0xFF263A33),
    error = Color(0xFFFF9D97),
    onError = Color(0xFF4A0E0A),
    errorContainer = Color(0xFF5C1D18),
    onErrorContainer = Color(0xFFFFD9D5),
    inverseSurface = Color(0xFFEAF3EE),
    inverseOnSurface = Color(0xFF16221F),
)

private val LightColors = lightColorScheme(
    primary = Aura.Teal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEEE2),
    onPrimaryContainer = Color(0xFF06382E),
    secondary = Aura.Amber,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE3B3),
    onSecondaryContainer = Color(0xFF4A2C02),
    tertiary = Aura.Sky,
    background = Color(0xFFF7F3EA),
    onBackground = Color(0xFF1C2A26),
    surface = Color(0xFFFFFDF7),
    onSurface = Color(0xFF1C2A26),
    surfaceVariant = Color(0xFFEBEFE6),
    onSurfaceVariant = Color(0xFF5A6B62),
    surfaceContainerLowest = Color(0xFFFFFDF7),
    surfaceContainerLow = Color(0xFFF6F2E8),
    surfaceContainer = Color(0xFFF3EFE3),
    surfaceContainerHigh = Color(0xFFECE7D8),
    surfaceContainerHighest = Color(0xFFE3DCC8),
    outline = Color(0xFFC9D2C4),
    outlineVariant = Color(0xFFDDE3D5),
    error = Color(0xFFC0392B),
    onError = Color.White,
    errorContainer = Color(0xFFFADBD8),
    onErrorContainer = Color(0xFF5C1410),
    inverseSurface = Color(0xFF22332E),
    inverseOnSurface = Color(0xFFF2F5EF),
)

private val VazirmatnFamily = FontFamily(
    Font(R.font.vazirmatn, FontWeight.Normal),
    Font(R.font.vazirmatn, FontWeight.Medium),
    Font(R.font.vazirmatn, FontWeight.SemiBold),
    Font(R.font.vazirmatn, FontWeight.Bold),
)

private val JakartaFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold),
)

fun auraTypography(isPersian: Boolean): Typography {
    val family = if (isPersian) VazirmatnFamily else JakartaFamily
    val mult = if (isPersian) 1.55f else 1.40f
    return Typography(
        displayLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 44.sp, lineHeight = (44f * 1.15f).sp),
        displaySmall = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = (30f * mult).sp),
        headlineLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 25.sp, lineHeight = (25f * mult).sp),
        headlineMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = (21f * mult).sp),
        headlineSmall = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 19.sp, lineHeight = (19f * mult).sp),
        titleLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 19.sp, lineHeight = (19f * mult).sp),
        titleMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = (16f * mult).sp),
        titleSmall = TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = (14f * mult).sp),
        bodyLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = (16f * mult).sp),
        bodyMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = (14f * mult).sp),
        bodySmall = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = (12f * mult).sp),
        labelLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = (14f * mult).sp),
        labelMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = (12f * mult).sp),
        labelSmall = TextStyle(fontFamily = family, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = (11f * mult).sp),
    )
}

@Composable
fun auraBackgroundBrush(): Brush {
    val dark = LocalAuraDark.current
    val colors = if (dark) {
        listOf(Color(0xFF0C1715), Color(0xFF0E1B18), Color(0xFF101410))
    } else {
        listOf(Color(0xFFEFF6F1), Color(0xFFF7F3EA), Color(0xFFFBF7EE))
    }
    return Brush.verticalGradient(colors)
}

@Composable
fun auraHeaderBrush(): Brush {
    val dark = LocalAuraDark.current
    val colors = if (dark) {
        listOf(Color(0xFF14584B), Color(0xFF0E3D38), Color(0xFF17352B))
    } else {
        listOf(Color(0xFF12836F), Color(0xFF0E6E63), Color(0xFF14584B))
    }
    return Brush.linearGradient(colors)
}

@Composable
fun AuraTheme(
    darkTheme: Boolean,
    isPersian: Boolean,
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkColors else LightColors
    val direction = if (isPersian) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(
        LocalLayoutDirection provides direction,
        LocalAuraDark provides darkTheme,
    ) {
        MaterialTheme(
            colorScheme = colors,
            typography = auraTypography(isPersian),
            content = content,
        )
    }
}
