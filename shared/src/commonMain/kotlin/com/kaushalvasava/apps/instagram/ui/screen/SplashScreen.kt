package com.kaushalvasava.apps.instagram.ui.screen

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaushalvasava.apps.instagram.ui.theme.VolnaColors
import com.kaushalvasava.apps.instagram.util.AppConstants
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun SplashScreen(onTimeout: () -> Unit) {
    val currentOnTimeout by rememberUpdatedState(onTimeout)

    val infiniteTransition = rememberInfiniteTransition(label = "volna_wave")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val titleBrush = Brush.linearGradient(
        colors = listOf(VolnaColors.DeepBlue, VolnaColors.OceanBlue, VolnaColors.SkyBlue)
    )

    LaunchedEffect(key1 = Unit) {
        delay(AppConstants.SPLASH_SCREEN_TIME)
        currentOnTimeout()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(modifier = Modifier.size(96.dp)) {
                val radius = size.minDimension / 2f
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = listOf(VolnaColors.DeepBlue, VolnaColors.SkyBlue),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height)
                    ),
                    radius = radius
                )

                val wavePath1 = Path()
                val wavePath2 = Path()
                val startX = size.width * 0.22f
                val endX = size.width * 0.78f
                val steps = 28
                for (i in 0..steps) {
                    val t = i.toFloat() / steps
                    val x = startX + (endX - startX) * t
                    val y1 = size.height * 0.44f + sin(t * 2.2 * PI + phase).toFloat() * size.height * 0.065f
                    val y2 = size.height * 0.60f + sin(t * 2.2 * PI + phase + 1.1f).toFloat() * size.height * 0.055f
                    if (i == 0) {
                        wavePath1.moveTo(x, y1)
                        wavePath2.moveTo(x, y2)
                    } else {
                        wavePath1.lineTo(x, y1)
                        wavePath2.lineTo(x, y2)
                    }
                }
                drawPath(
                    path = wavePath1,
                    color = Color.White,
                    style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                )
                drawPath(
                    path = wavePath2,
                    color = VolnaColors.PaleSky.copy(alpha = 0.85f),
                    style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round)
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "Волна",
                style = TextStyle(
                    brush = titleBrush,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.5.sp
                ),
                fontSize = 34.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}
