package com.veyro.vpn.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.core.view.WindowCompat
import com.veyro.vpn.R
import com.veyro.vpn.domain.model.AppAccentColor
import com.veyro.vpn.domain.model.AppFontStyle
import com.veyro.vpn.domain.model.AppThemeMode
import com.veyro.vpn.domain.model.AppVisualStyle

private data class AccentTokens(
    val darkPrimary: Color,
    val darkOnPrimary: Color,
    val darkPrimaryContainer: Color,
    val darkOnPrimaryContainer: Color,
    val darkBg: Color,
    val darkSurfaceLow: Color,
    val darkSurface: Color,
    val darkSurfaceHigh: Color,
    val lightPrimary: Color,
    val lightOnPrimary: Color,
    val lightPrimaryContainer: Color,
    val lightOnPrimaryContainer: Color,
    val lightSurfaceLow: Color,
    val lightSurface: Color,
    val lightSurfaceHigh: Color
)

private fun tokensFor(accent: AppAccentColor): AccentTokens = when (accent) {
    AppAccentColor.ESPRESSO -> AccentTokens(
        darkPrimary = Color(0xFFF3C4BA),
        darkOnPrimary = Color(0xFF471F1A),
        darkPrimaryContainer = Color(0xFF5D332D),
        darkOnPrimaryContainer = Color(0xFFFFDAD3),
        darkBg = Color(0xFF141010),
        darkSurfaceLow = Color(0xFF1B1514),
        darkSurface = Color(0xFF231B1A),
        darkSurfaceHigh = Color(0xFF2E2422),
        lightPrimary = Color(0xFF8C4A40),
        lightOnPrimary = Color.White,
        lightPrimaryContainer = Color(0xFFFFDAD3),
        lightOnPrimaryContainer = Color(0xFF3A0C06),
        lightSurfaceLow = Color(0xFFFAF5F4),
        lightSurface = Color(0xFFF3ECEB),
        lightSurfaceHigh = Color(0xFFEBE1DF)
    )

    AppAccentColor.CORAL -> AccentTokens(
        darkPrimary = Color(0xFFFFB4AA),
        darkOnPrimary = Color(0xFF561E19),
        darkPrimaryContainer = Color(0xFF73342D),
        darkOnPrimaryContainer = Color(0xFFFFDAD5),
        darkBg = Color(0xFF151010),
        darkSurfaceLow = Color(0xFF1D1515),
        darkSurface = Color(0xFF261C1B),
        darkSurfaceHigh = Color(0xFF322524),
        lightPrimary = Color(0xFFA83931),
        lightOnPrimary = Color.White,
        lightPrimaryContainer = Color(0xFFFFDAD5),
        lightOnPrimaryContainer = Color(0xFF410002),
        lightSurfaceLow = Color(0xFFFAF5F4),
        lightSurface = Color(0xFFF4EBE9),
        lightSurfaceHigh = Color(0xFFECE0DE)
    )

    AppAccentColor.AMBER -> AccentTokens(
        darkPrimary = Color(0xFFF7C378),
        darkOnPrimary = Color(0xFF472A00),
        darkPrimaryContainer = Color(0xFF643F08),
        darkOnPrimaryContainer = Color(0xFFFFDDB0),
        darkBg = Color(0xFF14120E),
        darkSurfaceLow = Color(0xFF1C1813),
        darkSurface = Color(0xFF242019),
        darkSurfaceHigh = Color(0xFF302A21),
        lightPrimary = Color(0xFF845400),
        lightOnPrimary = Color.White,
        lightPrimaryContainer = Color(0xFFFFDDB2),
        lightOnPrimaryContainer = Color(0xFF2A1800),
        lightSurfaceLow = Color(0xFFFAF7F2),
        lightSurface = Color(0xFFF3EFE6),
        lightSurfaceHigh = Color(0xFFEBE4D9)
    )

    AppAccentColor.OLIVE -> AccentTokens(
        darkPrimary = Color(0xFFE2D76D),
        darkOnPrimary = Color(0xFF383300),
        darkPrimaryContainer = Color(0xFF504B08),
        darkOnPrimaryContainer = Color(0xFFFFF494),
        darkBg = Color(0xFF13130E),
        darkSurfaceLow = Color(0xFF1A1A13),
        darkSurface = Color(0xFF22221A),
        darkSurfaceHigh = Color(0xFF2D2D22),
        lightPrimary = Color(0xFF696200),
        lightOnPrimary = Color.White,
        lightPrimaryContainer = Color(0xFFF2E87F),
        lightOnPrimaryContainer = Color(0xFF201D00),
        lightSurfaceLow = Color(0xFFF8F8F1),
        lightSurface = Color(0xFFF0EFE5),
        lightSurfaceHigh = Color(0xFFE6E5D8)
    )

    AppAccentColor.EMERALD -> AccentTokens(
        darkPrimary = Color(0xFF7BE89D),
        darkOnPrimary = Color(0xFF00391A),
        darkPrimaryContainer = Color(0xFF0D522B),
        darkOnPrimaryContainer = Color(0xFFA7F7BE),
        darkBg = Color(0xFF0E1410),
        darkSurfaceLow = Color(0xFF151C17),
        darkSurface = Color(0xFF1C251E),
        darkSurfaceHigh = Color(0xFF253128),
        lightPrimary = Color(0xFF116D3A),
        lightOnPrimary = Color.White,
        lightPrimaryContainer = Color(0xFFA6F5BE),
        lightOnPrimaryContainer = Color(0xFF00210D),
        lightSurfaceLow = Color(0xFFF3F9F4),
        lightSurface = Color(0xFFE9F2EB),
        lightSurfaceHigh = Color(0xFFDEEBE1)
    )

    AppAccentColor.OCEAN, AppAccentColor.DYNAMIC -> AccentTokens(
        darkPrimary = Color(0xFF8ECDFF),
        darkOnPrimary = Color(0xFF00344F),
        darkPrimaryContainer = Color(0xFF0A4B70),
        darkOnPrimaryContainer = Color(0xFFCBE6FF),
        darkBg = Color(0xFF101319),
        darkSurfaceLow = Color(0xFF171C24),
        darkSurface = Color(0xFF1E2530),
        darkSurfaceHigh = Color(0xFF27303E),
        lightPrimary = Color(0xFF006494),
        lightOnPrimary = Color.White,
        lightPrimaryContainer = Color(0xFFCBE6FF),
        lightOnPrimaryContainer = Color(0xFF001E30),
        lightSurfaceLow = Color(0xFFF5F7FB),
        lightSurface = Color(0xFFECF1F7),
        lightSurfaceHigh = Color(0xFFE2E9F2)
    )
}

private fun buildPresetScheme(accent: AppAccentColor, useDark: Boolean): ColorScheme {
    val t = tokensFor(accent)
    return if (useDark) {
        darkColorScheme(
            primary = t.darkPrimary,
            onPrimary = t.darkOnPrimary,
            primaryContainer = t.darkPrimaryContainer,
            onPrimaryContainer = t.darkOnPrimaryContainer,
            secondary = t.darkPrimary.copy(alpha = 0.85f),
            secondaryContainer = t.darkPrimaryContainer.copy(alpha = 0.72f),
            onSecondaryContainer = t.darkOnPrimaryContainer,
            background = t.darkBg,
            surface = t.darkBg,
            surfaceContainerLowest = Color(0xFF0C0A0A),
            surfaceContainerLow = t.darkSurfaceLow,
            surfaceContainer = t.darkSurface,
            surfaceContainerHigh = t.darkSurfaceHigh,
            surfaceContainerHighest = t.darkSurfaceHigh
        )
    } else {
        lightColorScheme(
            primary = t.lightPrimary,
            onPrimary = t.lightOnPrimary,
            primaryContainer = t.lightPrimaryContainer,
            onPrimaryContainer = t.lightOnPrimaryContainer,
            secondary = t.lightPrimary.copy(alpha = 0.8f),
            secondaryContainer = t.lightPrimaryContainer,
            onSecondaryContainer = t.lightOnPrimaryContainer,
            background = Color.White,
            surface = Color.White,
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = t.lightSurfaceLow,
            surfaceContainer = t.lightSurface,
            surfaceContainerHigh = t.lightSurfaceHigh,
            surfaceContainerHighest = t.lightSurfaceHigh
        )
    }
}

@OptIn(ExperimentalTextApi::class)
private val GooglePlusJakartaFamily = FontFamily(
    Font(
        R.font.jakarta_var,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400))
    ),
    Font(
        R.font.jakarta_var,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500))
    ),
    Font(
        R.font.jakarta_var,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600))
    ),
    Font(
        R.font.jakarta_var,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700))
    )
)

@OptIn(ExperimentalTextApi::class)
private val SanFranciscoInterFamily = FontFamily(
    Font(
        R.font.inter_var,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400))
    ),
    Font(
        R.font.inter_var,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500))
    ),
    Font(
        R.font.inter_var,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600))
    ),
    Font(
        R.font.inter_var,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700))
    )
)

private val TerminalColorScheme = darkColorScheme(
    primary = Color(0xFF75F9A2),
    onPrimary = Color(0xFF082616),
    primaryContainer = Color(0xFF193D28),
    onPrimaryContainer = Color(0xFFBCF9CE),
    secondary = Color(0xFF9CDDB0),
    onSecondary = Color(0xFF102D1A),
    secondaryContainer = Color(0xFF1E3827),
    onSecondaryContainer = Color(0xFFB4EBC4),
    tertiary = Color(0xFFB7DD8D),
    onTertiary = Color(0xFF203111),
    tertiaryContainer = Color(0xFF283A1B),
    onTertiaryContainer = Color(0xFFD4F5B1),
    background = Color(0xFF070C09),
    onBackground = Color(0xFFB6F4C9),
    surface = Color(0xFF0C140F),
    onSurface = Color(0xFFB6F4C9),
    surfaceVariant = Color(0xFF1C2A21),
    onSurfaceVariant = Color(0xFF9FC6A9),
    outline = Color(0xFF6D9378),
    outlineVariant = Color(0xFF344C3B),
    surfaceDim = Color(0xFF070C09),
    surfaceBright = Color(0xFF23362A),
    surfaceContainerLowest = Color(0xFF070C09),
    surfaceContainerLow = Color(0xFF101A14),
    surfaceContainer = Color(0xFF15221A),
    surfaceContainerHigh = Color(0xFF1A2A20),
    surfaceContainerHighest = Color(0xFF22352A)
)

private fun typographyFor(family: FontFamily): Typography {
    val base = Typography()
    return Typography(
        displayLarge = base.displayLarge.copy(fontFamily = family),
        displayMedium = base.displayMedium.copy(fontFamily = family),
        displaySmall = base.displaySmall.copy(fontFamily = family),
        headlineLarge = base.headlineLarge.copy(fontFamily = family),
        headlineMedium = base.headlineMedium.copy(fontFamily = family),
        headlineSmall = base.headlineSmall.copy(fontFamily = family),
        titleLarge = base.titleLarge.copy(fontFamily = family),
        titleMedium = base.titleMedium.copy(fontFamily = family),
        titleSmall = base.titleSmall.copy(fontFamily = family),
        bodyLarge = base.bodyLarge.copy(fontFamily = family),
        bodyMedium = base.bodyMedium.copy(fontFamily = family),
        bodySmall = base.bodySmall.copy(fontFamily = family),
        labelLarge = base.labelLarge.copy(fontFamily = family),
        labelMedium = base.labelMedium.copy(fontFamily = family),
        labelSmall = base.labelSmall.copy(fontFamily = family)
    )
}

@Composable
fun VeyroTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    accentColor: AppAccentColor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        AppAccentColor.DYNAMIC
    } else {
        AppAccentColor.OCEAN
    },
    fontStyle: AppFontStyle = AppFontStyle.SAN_FRANCISCO,
    visualStyle: AppVisualStyle = AppVisualStyle.MATERIAL_EXPRESSIVE,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK, AppThemeMode.AMOLED, AppThemeMode.TERMINAL, AppThemeMode.TERMINAL_OLED -> true
    }

    val context = LocalContext.current
    val baseScheme = when {
        themeMode.isTerminal -> {
            val ink = if (accentColor == AppAccentColor.DYNAMIC) Color(0xFF75F9A2) else Color(accentColor.swatchHex)
            val base = if (themeMode == AppThemeMode.TERMINAL_OLED) Color.Black else Color(0xFF17191D)
            fun shade(amount: Float) = androidx.compose.ui.graphics.lerp(base, ink, amount)
            TerminalColorScheme.copy(
                primary = ink, onPrimary = shade(0.10f),
                primaryContainer = shade(0.24f), onPrimaryContainer = androidx.compose.ui.graphics.lerp(ink, Color.White, 0.65f),
                secondary = androidx.compose.ui.graphics.lerp(ink, Color.White, 0.35f),
                onSecondary = shade(0.10f), secondaryContainer = shade(0.20f),
                onSecondaryContainer = androidx.compose.ui.graphics.lerp(ink, Color.White, 0.65f),
                tertiary = ink, onTertiary = shade(0.10f), tertiaryContainer = shade(0.24f),
                onTertiaryContainer = androidx.compose.ui.graphics.lerp(ink, Color.White, 0.65f),
                background = base, surface = base,
                onBackground = androidx.compose.ui.graphics.lerp(ink, Color.White, 0.65f),
                onSurface = androidx.compose.ui.graphics.lerp(ink, Color.White, 0.65f),
                onSurfaceVariant = androidx.compose.ui.graphics.lerp(ink, Color.White, 0.45f),
                surfaceVariant = shade(0.16f), outline = shade(0.65f), outlineVariant = shade(0.27f),
                surfaceDim = base, surfaceBright = shade(0.22f),
                surfaceContainerLowest = base, surfaceContainerLow = shade(0.09f),
                surfaceContainer = shade(0.12f), surfaceContainerHigh = shade(0.16f), surfaceContainerHighest = shade(0.21f)
            )
        }
        accentColor == AppAccentColor.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        else -> buildPresetScheme(accentColor, useDark)
    }

    val colorScheme = when (themeMode) {
        AppThemeMode.AMOLED -> baseScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceDim = Color.Black,
            surfaceBright = Color(0xFF141212),
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0A0909),
            surfaceContainer = Color(0xFF121010),
            surfaceContainerHigh = Color(0xFF1B1717),
            surfaceContainerHighest = Color(0xFF241E1E)
        )
        AppThemeMode.LIGHT -> baseScheme.copy(
            background = Color.White,
            surface = Color.White
        )
        else -> baseScheme
    }

    val fontFamily = if (themeMode.isTerminal) {
        FontFamily.Monospace
    } else {
        when (fontStyle) {
            AppFontStyle.GOOGLE -> GooglePlusJakartaFamily
            AppFontStyle.SAN_FRANCISCO -> SanFranciscoInterFamily
            AppFontStyle.SYSTEM -> FontFamily.Default
        }
    }
    val typography = remember(fontFamily) { typographyFor(fontFamily) }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !useDark
            controller.isAppearanceLightNavigationBars = !useDark
        }
    }

    val glass = visualStyle == AppVisualStyle.LIQUID_GLASS
    val themedColors = if (glass) {
        colorScheme.copy(
            surfaceContainerLow = colorScheme.surfaceContainerLow.copy(alpha = 0.76f),
            surfaceContainer = colorScheme.surfaceContainer.copy(alpha = 0.84f),
            surfaceContainerHigh = colorScheme.surfaceContainerHigh.copy(alpha = 0.90f)
        )
    } else colorScheme

    CompositionLocalProvider(LocalLiquidGlass provides glass) {
        MaterialTheme(colorScheme = themedColors, typography = typography, content = content)
    }
}
