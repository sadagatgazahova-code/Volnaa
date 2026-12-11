package com.kaushalvasava.apps.instagram.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kaushalvasava.apps.instagram.models.ApiFailure
import com.kaushalvasava.apps.instagram.models.BaseState
import com.kaushalvasava.apps.instagram.ui.components.CenterCircularProgressBar
import com.kaushalvasava.apps.instagram.ui.components.CenterErrorText
import com.kaushalvasava.apps.instagram.ui.components.CircularImage
import com.kaushalvasava.apps.instagram.ui.components.PostItem
import com.kaushalvasava.apps.instagram.ui.navigation.NavigationItem
import com.kaushalvasava.apps.instagram.viewmodel.HomeViewModel
import moe.tlaster.precompose.navigation.Navigator

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    homeViewModel: HomeViewModel,
    navController: Navigator,
) {
    val userState by homeViewModel.users.collectAsState()
    val storiesState by homeViewModel.stories.collectAsState()
    val postsState by homeViewModel.posts.collectAsState()
    val activeUserId by homeViewModel.currentUserId.collectAsState()

    val bottomSheetState = rememberModalBottomSheetState()
    var selectedPostAuthorId by remember { mutableStateOf<String?>(null) }

    if (selectedPostAuthorId != null) {
        val authorId = selectedPostAuthorId!!
        ModalBottomSheet(
            sheetState = bottomSheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { selectedPostAuthorId = null },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Действия",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            selectedPostAuthorId = null
                            navController.navigate("${NavigationItem.Profile.route}/$authorId")
                        },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Открыть профиль", style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            selectedPostAuthorId = null
                            navController.navigate("${NavigationItem.Chat.route}/$authorId")
                        },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Написать автору", style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
                titleContentColor = MaterialTheme.colorScheme.onBackground,
            ),
            title = {
                Text(
                    text = "Лента",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            },
            actions = {
                IconButton(onClick = { homeViewModel.retryAll() }) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Обновить",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(onClick = { navController.navigate(NavigationItem.Notification.route) }) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = "Уведомления",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { navController.navigate(NavigationItem.ChatList.route) }) {
                    Icon(
                        imageVector = Icons.Default.Chat,
                        contentDescription = "Чаты",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            },
        )

        when (val state = userState) {
            is BaseState.Failed -> {
                val msg = when (state.error) {
                    is ApiFailure.Unknown -> state.error.error
                }
                CenterErrorText(
                    msg = msg,
                    onRetry = { homeViewModel.retryAll() },
                )
            }

            BaseState.Loading -> CenterCircularProgressBar()

            is BaseState.Success -> {
                val currentUser = state.data.find { it.id == activeUserId } ?: state.data.firstOrNull()
                val usersById = remember(state.data) { state.data.associateBy { it.id } }

                LazyColumn(
                    contentPadding = PaddingValues(bottom = 16.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (currentUser != null) {
                                item {
                                    Box(contentAlignment = Alignment.BottomEnd) {
                                        CircularImage(
                                            imageUrl = currentUser.profileImage,
                                            imageSize = 62.dp,
                                            isBorderVisible = false,
                                            isNameVisible = true,
                                            name = "Ваша история",
                                            modifier = Modifier.clickable {
                                                navController.navigate(NavigationItem.CreatePost.route)
                                            },
                                        )
                                        Icon(
                                            tint = MaterialTheme.colorScheme.primary,
                                            imageVector = Icons.Default.AddCircle,
                                            contentDescription = null,
                                            modifier = Modifier
                                                .padding(bottom = 22.dp, end = 4.dp)
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.background)
                                                .border(
                                                    width = 1.5.dp,
                                                    color = MaterialTheme.colorScheme.background,
                                                    shape = CircleShape,
                                                )
                                        )
                                    }
                                }
                            }
                            when (val s = storiesState) {
                                is BaseState.Success -> {
                                    val stories = s.data.distinctBy { it.userId }
                                    items(stories, key = { it.id }) { story ->
                                        val usr = usersById[story.userId]
                                        if (usr != null) {
                                            CircularImage(
                                                imageUrl = usr.profileImage,
                                                imageSize = 62.dp,
                                                isBorderVisible = true,
                                                isNameVisible = true,
                                                name = usr.name,
                                                modifier = Modifier.clickable {
                                                    navController.navigate(
                                                        "${NavigationItem.ViewStory.route}/${story.id}/${story.userId}"
                                                    )
                                                },
                                            )
                                        }
                                    }
                                }

                                else -> Unit
                            }
                        }
                    }

                    when (val p = postsState) {
                        is BaseState.Failed -> {
                            item {
                                val msg = when (p.error) {
                                    is ApiFailure.Unknown -> p.error.error
                                }
                                CenterErrorText(
                                    msg = msg,
                                    onRetry = { homeViewModel.retryAll() },
                                )
                            }
                        }

                        BaseState.Loading -> {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(200.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CenterCircularProgressBar()
                                }
                            }
                        }

                        is BaseState.Success -> {
                            val followingIds = currentUser?.followingIds.orEmpty()
                            val visiblePosts = if (followingIds.isEmpty()) {
                                p.data
                            } else {
                                p.data.filter { post ->
                                    (followingIds + activeUserId).any { post.userId == it }
                                }.ifEmpty { p.data }
                            }

                            items(visiblePosts, key = { it.id }) { post ->
                                val usr = usersById[post.userId]
                                if (usr != null) {
                                    PostItem(
                                        post = post,
                                        user = usr,
                                        onImageClick = {
                                            navController.navigate(
                                                "${NavigationItem.Profile.route}/${usr.id}"
                                            )
                                        },
                                        onMoreClick = {
                                            selectedPostAuthorId = usr.id
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}