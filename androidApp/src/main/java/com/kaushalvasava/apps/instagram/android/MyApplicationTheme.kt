package com.kaushalvasava.apps.instagram.android

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Shapes
import androidx.compose.material.Typography
import androidx.compose.material.darkColors
import androidx.compose.material.lightColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) {
        darkColors(
            primary = Color(0xFF38BDF8),
            primaryVariant = Color(0xFF0284C7),
            secondary = Color(0xFF7DD3FC),
            background = Color(0xFF071324),
            surface = Color(0xFF0D203B),
            onPrimary = Color(0xFF071324),
            onSecondary = Color(0xFF071324),
            onBackground = Color(0xFFEBF5FF),
            onSurface = Color(0xFFEBF5FF)
        )
    } else {
        lightColors(
            primary = Color(0xFF0F5CC0),
            primaryVariant = Color(0xFF0A3F87),
            secondary = Color(0xFF38BDF8),
            background = Color(0xFFFAFDFF),
            surface = Color(0xFFF0F7FF),
            onPrimary = Color.White,
            onSecondary = Color(0xFF0B1F3A),
            onBackground = Color(0xFF0B1F3A),
            onSurface = Color(0xFF0B1F3A)
        )
    }
    val typography = Typography(
        body1 = TextStyle(
            fontFamily = FontFamily.Default,
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp
        )
    )
    val shapes = Shapes(
        small = RoundedCornerShape(10.dp),
        medium = RoundedCornerShape(14.dp),
        large = RoundedCornerShape(20.dp)
    )

    MaterialTheme(
        colors = colors,
        typography = typography,
        shapes = shapes,
        content = content
    )
}
