package com.hafif.launcher.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hafif.launcher.R
import com.hafif.launcher.bridge.ThemeMode
import com.hafif.launcher.platform.AccentPalette
import com.hafif.launcher.platform.ThemedIconColor

private fun flexFont(weight: FontWeight): Font = Font(
    resId = R.font.google_sans_flex,
    weight = weight,
    variationSettings = FontVariation.Settings(
        FontVariation.weight(weight.weight),
    ),
)

val LauncherFontFamily: FontFamily = FontFamily(
    flexFont(FontWeight.Normal),
    flexFont(FontWeight.Medium),
    flexFont(FontWeight.SemiBold),
    flexFont(FontWeight.Bold),
)

val LauncherTypography: Typography = Typography(
    displaySmall = TextStyle(
        fontFamily = LauncherFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.8).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = LauncherFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.6).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = LauncherFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = LauncherFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = LauncherFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = LauncherFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = LauncherFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.05.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = LauncherFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 23.sp,
        letterSpacing = 0.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = LauncherFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.05.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = LauncherFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 17.sp,
        letterSpacing = 0.1.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = LauncherFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = LauncherFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = LauncherFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.15.sp,
    ),
)

val LauncherShapes: Shapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

fun accentSwatchColor(palette: AccentPalette): Color = when (palette) {
    AccentPalette.Blue -> Color(0xFF2F66B5)
    AccentPalette.Teal -> Color(0xFF007A78)
    AccentPalette.Emerald -> Color(0xFF1E7E4C)
    AccentPalette.Amber -> Color(0xFFBA6A00)
    AccentPalette.Rose -> Color(0xFFB33763)
    AccentPalette.Violet -> Color(0xFF6A4FB5)
    AccentPalette.Slate -> Color(0xFF4F5D6B)
}

fun themedIconSwatchColor(choice: ThemedIconColor, palette: AccentPalette): Color = when (choice) {
    ThemedIconColor.Auto -> accentSwatchColor(palette)
    ThemedIconColor.Blue -> Color(0xFF2F66B5)
    ThemedIconColor.Emerald -> Color(0xFF1E7E4C)
    ThemedIconColor.Amber -> Color(0xFFBA6A00)
    ThemedIconColor.Rose -> Color(0xFFB33763)
    ThemedIconColor.Violet -> Color(0xFF6A4FB5)
    ThemedIconColor.Mono -> Color(0xFF525860)
}

fun themedIconColors(
    choice: ThemedIconColor,
    palette: AccentPalette,
    dark: Boolean,
    dynamicPair: Pair<Int, Int>?,
): Pair<Int, Int> = when (choice) {
    ThemedIconColor.Auto -> dynamicPair ?: paletteContainerPair(palette, dark)
    ThemedIconColor.Blue -> if (dark) 0xFF19447A.toInt() to 0xFFD6E4FF.toInt() else 0xFFD6E4FF.toInt() to 0xFF092A57.toInt()
    ThemedIconColor.Emerald -> if (dark) 0xFF0E4F2F.toInt() to 0xFFC4F2D8.toInt() else 0xFFC4F2D8.toInt() to 0xFF05331C.toInt()
    ThemedIconColor.Amber -> if (dark) 0xFF6E3D00.toInt() to 0xFFFFDFB5.toInt() else 0xFFFFDFB5.toInt() to 0xFF472500.toInt()
    ThemedIconColor.Rose -> if (dark) 0xFF701D3D.toInt() to 0xFFFFD8E4.toInt() else 0xFFFFD8E4.toInt() to 0xFF4A0A26.toInt()
    ThemedIconColor.Violet -> if (dark) 0xFF432F7F.toInt() to 0xFFE8DEFF.toInt() else 0xFFE8DEFF.toInt() to 0xFF261257.toInt()
    ThemedIconColor.Mono -> if (dark) 0xFF2F3338.toInt() to 0xFFE6E9ED.toInt() else 0xFFE3E6EA.toInt() to 0xFF1F2328.toInt()
}

private fun paletteContainerPair(palette: AccentPalette, dark: Boolean): Pair<Int, Int> = when (palette) {
    AccentPalette.Blue -> if (dark) 0xFF19447A.toInt() to 0xFFD6E4FF.toInt() else 0xFFD6E4FF.toInt() to 0xFF092A57.toInt()
    AccentPalette.Teal -> if (dark) 0xFF004F4E.toInt() to 0xFFB8F0ED.toInt() else 0xFFB8F0ED.toInt() to 0xFF002F2E.toInt()
    AccentPalette.Emerald -> if (dark) 0xFF0E4F2F.toInt() to 0xFFC4F2D8.toInt() else 0xFFC4F2D8.toInt() to 0xFF05331C.toInt()
    AccentPalette.Amber -> if (dark) 0xFF6E3D00.toInt() to 0xFFFFDFB5.toInt() else 0xFFFFDFB5.toInt() to 0xFF472500.toInt()
    AccentPalette.Rose -> if (dark) 0xFF701D3D.toInt() to 0xFFFFD8E4.toInt() else 0xFFFFD8E4.toInt() to 0xFF4A0A26.toInt()
    AccentPalette.Violet -> if (dark) 0xFF432F7F.toInt() to 0xFFE8DEFF.toInt() else 0xFFE8DEFF.toInt() to 0xFF261257.toInt()
    AccentPalette.Slate -> if (dark) 0xFF333E49.toInt() to 0xFFD8E2EC.toInt() else 0xFFD8E2EC.toInt() to 0xFF1A2229.toInt()
}

private fun buildPaletteColorScheme(palette: AccentPalette, dark: Boolean): ColorScheme {
    val pair = paletteContainerPair(palette, dark)
    val swatch = accentSwatchColor(palette)
    return if (dark) {
        val primary = Color(pair.second)
        val onPrimary = Color(pair.first)
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = Color(pair.first),
            onPrimaryContainer = Color(pair.second),
            secondary = primary.copy(alpha = 0.88f),
            secondaryContainer = Color(pair.first).copy(alpha = 0.72f),
            onSecondaryContainer = Color(pair.second),
            tertiary = swatch,
            surface = Color(0xFF0D0F14),
            background = Color(0xFF0D0F14),
            surfaceContainerLowest = Color(0xFF08090C),
            surfaceContainerLow = Color(0xFF14171E),
            surfaceContainer = Color(0xFF1A1E27),
            surfaceContainerHigh = Color(0xFF232833),
            surfaceContainerHighest = Color(0xFF2E3442),
        )
    } else {
        lightColorScheme(
            primary = swatch,
            onPrimary = Color.White,
            primaryContainer = Color(pair.first),
            onPrimaryContainer = Color(pair.second),
            secondary = swatch.copy(alpha = 0.85f),
            secondaryContainer = Color(pair.first).copy(alpha = 0.75f),
            onSecondaryContainer = Color(pair.second),
            tertiary = Color(pair.second),
            surface = Color(0xFFF6F7FB),
            background = Color(0xFFF6F7FB),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color(0xFFFEFDFE),
            surfaceContainer = Color(0xFFECEFF6),
            surfaceContainerHigh = Color(0xFFE4E8F1),
            surfaceContainerHighest = Color(0xFFDADFEB),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LauncherTheme(
    themeMode: ThemeMode,
    useDynamicColor: Boolean,
    accentPalette: AccentPalette = AccentPalette.Blue,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.System -> systemDark
        ThemeMode.Light -> false
        ThemeMode.Dark, ThemeMode.Amoled -> true
    }
    val context = LocalContext.current
    val baseScheme = when {
        useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && useDark ->
            dynamicDarkColorScheme(context)
        useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            dynamicLightColorScheme(context)
        else -> buildPaletteColorScheme(accentPalette, useDark)
    }
    val colorScheme = if (themeMode == ThemeMode.Amoled) {
        baseScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0E1015),
            surfaceContainer = Color(0xFF151820),
            surfaceContainerHigh = Color(0xFF1E222B),
            surfaceContainerHighest = Color(0xFF282D38),
        )
    } else {
        baseScheme
    }

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(),
        shapes = LauncherShapes,
        typography = LauncherTypography,
        content = content,
    )
}
