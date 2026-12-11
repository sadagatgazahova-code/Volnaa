package com.kaushalvasava.apps.instagram.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.darkColors
import androidx.compose.material.lightColors
import androidx.compose.material3.MaterialTheme as Material3Theme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material.MaterialTheme as Material2Theme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object VolnaColors {
    val DeepBlue = Color(0xFF0A4DA2)
    val PrimaryBlue = Color(0xFF1565C0)
    val OceanBlue = Color(0xFF1E88E5)
    val SkyBlue = Color(0xFF38BDF8)
    val LightSky = Color(0xFF7DD3FC)
    val PaleSky = Color(0xFFE0F2FE)
    val IceSurface = Color(0xFFF0F7FF)
    val CanvasLight = Color(0xFFFAFDFF)
    val InkNavy = Color(0xFF0B1F3A)
    val MutedBlue = Color(0xFF5A7696)
    val DividerLight = Color(0xFFD6E6F7)

    val AbyssBackground = Color(0xFF071324)
    val AbyssSurface = Color(0xFF0D203B)
    val AbyssVariant = Color(0xFF142D50)
    val IceText = Color(0xFFEBF5FF)
    val MutedDark = Color(0xFF8AA8C7)
    val DividerDark = Color(0xFF1D3A5F)
}

private val VolnaLightColorScheme = lightColorScheme(
    primary = VolnaColors.PrimaryBlue,
    onPrimary = Color.White,
    primaryContainer = VolnaColors.PaleSky,
    onPrimaryContainer = VolnaColors.DeepBlue,
    secondary = VolnaColors.SkyBlue,
    onSecondary = VolnaColors.InkNavy,
    secondaryContainer = VolnaColors.IceSurface,
    onSecondaryContainer = VolnaColors.DeepBlue,
    tertiary = VolnaColors.OceanBlue,
    onTertiary = Color.White,
    background = VolnaColors.CanvasLight,
    onBackground = VolnaColors.InkNavy,
    surface = VolnaColors.CanvasLight,
    onSurface = VolnaColors.InkNavy,
    surfaceVariant = VolnaColors.IceSurface,
    onSurfaceVariant = VolnaColors.MutedBlue,
    outline = VolnaColors.DividerLight,
    inversePrimary = VolnaColors.SkyBlue,
    inverseOnSurface = VolnaColors.PaleSky
)

private val VolnaDarkColorScheme = darkColorScheme(
    primary = VolnaColors.SkyBlue,
    onPrimary = VolnaColors.AbyssBackground,
    primaryContainer = VolnaColors.DeepBlue,
    onPrimaryContainer = VolnaColors.IceText,
    secondary = VolnaColors.LightSky,
    onSecondary = VolnaColors.AbyssBackground,
    secondaryContainer = VolnaColors.AbyssVariant,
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
    inversePrimary = VolnaColors.PrimaryBlue,
    inverseOnSurface = VolnaColors.AbyssVariant
)

private val VolnaLightM2Colors = lightColors(
    primary = VolnaColors.PrimaryBlue,
    primaryVariant = VolnaColors.DeepBlue,
    secondary = VolnaColors.SkyBlue,
    background = VolnaColors.CanvasLight,
    surface = VolnaColors.IceSurface,
    onPrimary = Color.White,
    onSecondary = VolnaColors.InkNavy,
    onBackground = VolnaColors.InkNavy,
    onSurface = VolnaColors.InkNavy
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
    onSurface = VolnaColors.IceText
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
            content = content
        )
    }
}
