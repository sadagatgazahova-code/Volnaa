package com.kaushalvasava.apps.instagram.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaushalvasava.apps.instagram.ui.theme.VolnaColors
import io.kamel.image.KamelImage
import io.kamel.image.asyncPainterResource

@Composable
fun CircularImage(
    modifier: Modifier = Modifier,
    imageUrl: String,
    imageSize: Dp = 68.dp,
    isBorderVisible: Boolean = false,
    isNameVisible: Boolean = false,
    name: String? = null,
    isAnimated: Boolean = false,
    contentScale: ContentScale = ContentScale.Crop,
    width: Dp = 2.5.dp,
) {
    val borderBrush = Brush.linearGradient(
        listOf(VolnaColors.DeepBlue, VolnaColors.OceanBlue, VolnaColors.SkyBlue)
    )
    val initial = name?.trim()?.firstOrNull()?.uppercase() ?: "В"

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val ringModifier = if (isBorderVisible) {
            Modifier
                .size(imageSize + 6.dp)
                .clip(CircleShape)
                .border(width = width, brush = borderBrush, shape = CircleShape)
                .padding(3.dp)
        } else {
            Modifier.size(imageSize)
        }

        Box(
            modifier = modifier
                .then(ringModifier)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            if (imageUrl.isBlank()) {
                AvatarFallback(initial = initial)
            } else {
                KamelImage(
                    resource = asyncPainterResource(imageUrl),
                    contentDescription = name,
                    contentScale = contentScale,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape),
                    onLoading = { _ -> AvatarFallback(initial = initial) },
                    onFailure = { _ -> AvatarFallback(initial = initial) },
                )
            }
        }

        if (isNameVisible && !name.isNullOrEmpty()) {
            Text(
                text = name,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .widthIn(max = imageSize + 14.dp)
                    .padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun AvatarFallback(initial: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(VolnaColors.PrimaryBlue, VolnaColors.SkyBlue)
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
