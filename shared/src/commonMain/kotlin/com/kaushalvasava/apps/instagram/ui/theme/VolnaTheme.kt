package com.kaushalvasava.apps.instagram.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.MaterialTheme as Material2Theme
import androidx.compose.material.darkColors
import androidx.compose.material.lightColors
import androidx.compose.material3.MaterialTheme as Material3Theme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object VolnaColors {
    val DeepBlue = Color(0xFF0A4DA2)
    val PrimaryBlue = Color(0xFF1565C0)
    val OceanBlue = Color(0xFF1E88E5)
    val SkyBlue = Color(0xFF38BDF8)
    val LightSky = Color(0xFF7DD3FC)
    val PaleSky = Color(0xFFD6EEFF)
    val IceSurface = Color(0xFFEDF6FF)
    val CanvasLight = Color(0xFFF7FBFF)
    val CardLight = Color(0xFFFFFFFF)
    val InkNavy = Color(0xFF0B1F3A)
    val MutedBlue = Color(0xFF53708F)
    val DividerLight = Color(0xFFD3E5F6)

    val AbyssBackground = Color(0xFF071324)
    val AbyssSurface = Color(0xFF0D203B)
    val AbyssVariant = Color(0xFF153156)
    val IceText = Color(0xFFEBF5FF)
    val MutedDark = Color(0xFF8AA8C7)
    val DividerDark = Color(0xFF1F3D64)
}

private val VolnaLightColorScheme = lightColorScheme(
    primary = VolnaColors.PrimaryBlue,
    onPrimary = Color.White,
    primaryContainer = VolnaColors.PaleSky,
    onPrimaryContainer = VolnaColors.DeepBlue,
    secondary = VolnaColors.OceanBlue,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD9EFFF),
    onSecondaryContainer = VolnaColors.DeepBlue,
    tertiary = VolnaColors.SkyBlue,
    onTertiary = VolnaColors.InkNavy,
    background = VolnaColors.CanvasLight,
    onBackground = VolnaColors.InkNavy,
    surface = VolnaColors.CardLight,
    onSurface = VolnaColors.InkNavy,
    surfaceVariant = VolnaColors.IceSurface,
    onSurfaceVariant = VolnaColors.MutedBlue,
    outline = VolnaColors.DividerLight,
    outlineVariant = Color(0xFFE3EFFA),
    inversePrimary = VolnaColors.SkyBlue,
    inverseOnSurface = VolnaColors.IceSurface,
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

private val VolnaDarkColorScheme = darkColorScheme(
    primary = VolnaColors.SkyBlue,
    onPrimary = VolnaColors.AbyssBackground,
    primaryContainer = Color(0xFF0D3E78),
    onPrimaryContainer = VolnaColors.IceText,
    secondary = VolnaColors.LightSky,
    onSecondary = VolnaColors.AbyssBackground,
    secondaryContainer = Color(0xFF163A63),
    onSecondaryContainer = VolnaColors.IceText,
    tertiary = VolnaColors.OceanBlue,
    onTertiary = Color.White,
    background = VolnaColors.AbyssBackground,
    onBackground = VolnaColors.IceText,
    surface = VolnaColors.AbyssSurface,
    onSurface = VolnaColors.IceText,
    surfaceVariant = VolnaColors.AbyssVariant,
    onSurfaceVariant = VolnaColors.MutedDark,
    outline = VolnaColors.DividerDark,
    outlineVariant = Color(0xFF172E4E),
    inversePrimary = VolnaColors.PrimaryBlue,
    inverseOnSurface = VolnaColors.AbyssVariant,
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

private val VolnaTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

private val VolnaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
)

private val VolnaLightM2Colors = lightColors(
    primary = VolnaColors.PrimaryBlue,
    primaryVariant = VolnaColors.DeepBlue,
    secondary = VolnaColors.SkyBlue,
    background = VolnaColors.CanvasLight,
    surface = VolnaColors.CardLight,
    onPrimary = Color.White,
    onSecondary = VolnaColors.InkNavy,
    onBackground = VolnaColors.InkNavy,
    onSurface = VolnaColors.InkNavy,
)

private val VolnaDarkM2Colors = darkColors(
    primary = VolnaColors.SkyBlue,
    primaryVariant = VolnaColors.OceanBlue,
    secondary = VolnaColors.LightSky,
    background = VolnaColors.AbyssBackground,
    surface = VolnaColors.AbyssSurface,
    onPrimary = VolnaColors.AbyssBackground,
    onSecondary = VolnaColors.AbyssBackground,
    onBackground = VolnaColors.IceText,
    onSurface = VolnaColors.IceText,
)

@Composable
fun VolnaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    Material2Theme(
        colors = if (darkTheme) VolnaDarkM2Colors else VolnaLightM2Colors
    ) {
        Material3Theme(
            colorScheme = if (darkTheme) VolnaDarkColorScheme else VolnaLightColorScheme,
            typography = VolnaTypography,
            shapes = VolnaShapes,
            content = content,
        )
    }
}
