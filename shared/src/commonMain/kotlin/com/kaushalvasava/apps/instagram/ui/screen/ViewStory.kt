package com.kaushalvasava.apps.instagram.ui.screen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kaushalvasava.apps.instagram.models.ApiFailure
import com.kaushalvasava.apps.instagram.models.BaseState
import com.kaushalvasava.apps.instagram.models.Story
import com.kaushalvasava.apps.instagram.models.User
import com.kaushalvasava.apps.instagram.ui.components.CenterCircularProgressBar
import com.kaushalvasava.apps.instagram.ui.components.CenterErrorText
import com.kaushalvasava.apps.instagram.ui.components.CircularImage
import com.kaushalvasava.apps.instagram.ui.components.ToggleIconButton
import com.kaushalvasava.apps.instagram.ui.navigation.NavigationItem
import com.kaushalvasava.apps.instagram.viewmodel.HomeViewModel
import io.kamel.image.KamelImage
import io.kamel.image.asyncPainterResource
import moe.tlaster.precompose.navigation.Navigator

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ViewStory(
    storyId: String,
    userId: String,
    homeViewModel: HomeViewModel,
    navController: Navigator,
) {
    val storyState by homeViewModel.stories.collectAsState()
    val usersState by homeViewModel.users.collectAsState()

    when (val state = storyState) {
        is BaseState.Failed -> {
            val msg = when (state.error) {
                is ApiFailure.Unknown -> state.error.error
            }
            CenterErrorText(
                msg = msg,
                onRetry = { homeViewModel.getStories() },
            )
        }

        BaseState.Loading -> CenterCircularProgressBar()

        is BaseState.Success -> {
            val stories = remember(state.data, userId) {
                state.data.filter { it.userId == userId }
            }
            if (stories.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "История недоступна",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                val initialIndex = remember(stories, storyId) {
                    stories.indexOfFirst { it.id == storyId }.coerceAtLeast(0)
                }
                val pagerState = rememberPagerState(
                    initialPage = initialIndex,
                    pageCount = { stories.size },
                )
                val allUsers = (usersState as? BaseState.Success)?.data.orEmpty()
                HorizontalPager(state = pagerState) { page ->
                    val currentStory = stories[page]
                    val user = allUsers.find { it.id == currentStory.userId }
                    if (user != null) {
                        StoryItem(
                            story = currentStory,
                            user = user,
                            onImageClick = {
                                navController.navigate("${NavigationItem.Profile.route}/${user.id}")
                            },
                            onMoreClick = {
                                navController.popBackStack()
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryItem(
    story: Story,
    user: User,
    onImageClick: () -> Unit,
    onMoreClick: () -> Unit,
) {
    var likes by remember(story.id) { mutableIntStateOf(story.likeCount) }
    var isTouched by remember { mutableStateOf(true) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        KamelImage(
            resource = asyncPainterResource(story.image),
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .clickable { isTouched = !isTouched },
            contentScale = ContentScale.Crop,
        )

        AnimatedVisibility(
            visible = isTouched,
            enter = slideInVertically(),
            exit = slideOutVertically(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.35f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularImage(
                    imageUrl = user.profileImage,
                    imageSize = 38.dp,
                    name = user.name,
                    modifier = Modifier.clickable(onClick = onImageClick),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = user.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onMoreClick) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Закрыть",
                        tint = Color.White,
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = isTouched,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
            ) {
                var isFavorite by remember(story.id) { mutableStateOf(false) }
                var text by remember(story.id) { mutableStateOf("") }

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    modifier = Modifier.weight(1f),
                ) {
                    TextField(
                        value = text,
                        onValueChange = { text = it },
                        singleLine = true,
                        placeholder = { Text("Ответить") },
                        colors = TextFieldDefaults.textFieldColors(
                            containerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                ToggleIconButton(
                    enableTint = MaterialTheme.colorScheme.primary,
                    enableIcon = Icons.Filled.Favorite,
                    disableIcon = Icons.Filled.FavoriteBorder,
                    initialState = isFavorite,
                    onCheckedChange = {
                        if (isFavorite) likes-- else likes++
                        isFavorite = !isFavorite
                    },
                )
            }
        }
    }
}