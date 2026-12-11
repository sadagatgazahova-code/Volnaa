@file:OptIn(ExperimentalFoundationApi::class)

package com.kaushalvasava.apps.instagram.ui.screen

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kaushalvasava.apps.instagram.api.KtorModule
import com.kaushalvasava.apps.instagram.models.ApiFailure
import com.kaushalvasava.apps.instagram.models.BaseState
import com.kaushalvasava.apps.instagram.models.User
import com.kaushalvasava.apps.instagram.models.UserType
import com.kaushalvasava.apps.instagram.ui.components.ButtonSection
import com.kaushalvasava.apps.instagram.ui.components.CenterCircularProgressBar
import com.kaushalvasava.apps.instagram.ui.components.CenterErrorText
import com.kaushalvasava.apps.instagram.ui.components.HighlightSection
import com.kaushalvasava.apps.instagram.ui.components.MiddlePart
import com.kaushalvasava.apps.instagram.ui.components.PostSection
import com.kaushalvasava.apps.instagram.ui.components.PostTabView
import com.kaushalvasava.apps.instagram.ui.components.ProfileDescription
import com.kaushalvasava.apps.instagram.ui.navigation.NavigationItem
import com.kaushalvasava.apps.instagram.util.AppConstants.MY_USER_ID
import com.kaushalvasava.apps.instagram.viewmodel.HomeViewModel
import moe.tlaster.precompose.navigation.Navigator

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ProfileScreen(
    userId: String,
    homeViewModel: HomeViewModel,
    navController: Navigator,
) {
    val usersState by homeViewModel.users.collectAsState()
    val postsState by homeViewModel.posts.collectAsState()
    val storiesState by homeViewModel.stories.collectAsState()
    val activeUserId by homeViewModel.currentUserId.collectAsState()
    val activeDisplayName by homeViewModel.currentDisplayName.collectAsState()
    val currentServerUrl by homeViewModel.serverUrl.collectAsState()
    val authError by homeViewModel.authError.collectAsState()
    val isAuthBusy by homeViewModel.isAuthBusy.collectAsState()

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var showServerSheet by remember { mutableStateOf(false) }

    val effectiveUserId = if (userId.isBlank()) activeUserId else userId
    val isSelf = effectiveUserId == activeUserId || effectiveUserId == MY_USER_ID && activeUserId == MY_USER_ID

    val allUsers = (usersState as? BaseState.Success)?.data.orEmpty()
    val resolvedUser = allUsers.find { it.id == effectiveUserId } ?: if (isSelf) {
        User(
            id = activeUserId,
            name = activeDisplayName,
            profileImage = "",
            bio = "Профиль Волна",
            links = emptyList(),
            followerIds = emptyList(),
            followingIds = emptyList(),
            postIds = emptyList(),
            storyIds = emptyList(),
        )
    } else {
        null
    }

    val admin = allUsers.find { it.id == activeUserId }
    val userType = when {
        isSelf -> UserType.ADMIN
        admin?.followingIds?.any { it == effectiveUserId } == true -> UserType.FOLLOWING
        else -> UserType.FOLLOWER
    }

    val allPosts = (postsState as? BaseState.Success)?.data.orEmpty()
    val allStories = (storiesState as? BaseState.Success)?.data.orEmpty()
    val userPosts = remember(allPosts, resolvedUser?.id, resolvedUser?.postIds) {
        if (resolvedUser == null) emptyList()
        else allPosts.filter { post ->
            post.userId == resolvedUser.id || resolvedUser.postIds.contains(post.id)
        }
    }
    val userStories = remember(allStories, resolvedUser?.id, resolvedUser?.storyIds) {
        if (resolvedUser == null) emptyList()
        else allStories.filter { story ->
            story.userId == resolvedUser.id || resolvedUser.storyIds.contains(story.id)
        }
    }

    if (showAccountSheet) {
        AccountBottomSheet(
            activeUserId = activeUserId,
            activeDisplayName = activeDisplayName,
            authError = authError,
            isAuthBusy = isAuthBusy,
            onDismiss = {
                homeViewModel.clearAuthError()
                showAccountSheet = false
            },
            onLogin = { u, p ->
                homeViewModel.loginAccount(u, p) {
                    showAccountSheet = false
                }
            },
            onRegister = { u, p, d ->
                homeViewModel.registerAccount(u, p, d) {
                    showAccountSheet = false
                }
            },
            onLogout = {
                homeViewModel.logoutAccount()
                showAccountSheet = false
            },
        )
    }

    if (showServerSheet) {
        ServerBottomSheet(
            currentUrl = currentServerUrl,
            onDismiss = { showServerSheet = false },
            onSave = { newUrl ->
                homeViewModel.updateServerUrl(newUrl)
                showServerSheet = false
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
                titleContentColor = MaterialTheme.colorScheme.onBackground,
            ),
            navigationIcon = {
                if (!isSelf) {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Назад",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            },
            title = {
                Text(
                    text = resolvedUser?.let { "@${it.id}" } ?: "Профиль",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            actions = {
                IconButton(onClick = { navController.navigate(NavigationItem.Notification.route) }) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = "Уведомления",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (isSelf) {
                    IconButton(onClick = { showServerSheet = true }) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Настройки сервера",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            },
        )

        if (!isSelf && usersState is BaseState.Failed) {
            val msg = when (val err = (usersState as BaseState.Failed).error) {
                is ApiFailure.Unknown -> err.error
            }
            CenterErrorText(
                msg = msg,
                onRetry = { homeViewModel.retryAll() },
            )
        } else if (resolvedUser == null) {
            CenterCircularProgressBar()
        } else {
            ElevatedCard(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    MiddlePart(
                        user = resolvedUser,
                        navController = navController,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    ProfileDescription(
                        displayName = resolvedUser.name,
                        description = resolvedUser.bio,
                        url = resolvedUser.links.firstOrNull(),
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    ButtonSection(
                        userType = userType,
                        onPrimaryClick = {
                            if (isSelf) {
                                homeViewModel.clearAuthError()
                                showAccountSheet = true
                            }
                        },
                        onSecondaryClick = {
                            if (isSelf) {
                                showServerSheet = true
                            } else {
                                navController.navigate("${NavigationItem.Chat.route}/${resolvedUser.id}")
                            }
                        },
                    )
                }
            }

            if (userStories.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                HighlightSection(
                    modifier = Modifier.fillMaxWidth(),
                    highlights = userStories,
                    navController = navController,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            PostTabView(
                imageWithText = listOf(
                    "Посты" to Icons.Default.Photo,
                    "Видео" to Icons.Default.Videocam,
                    "Отметки" to Icons.Default.Tag,
                )
            ) {
                selectedTabIndex = it
            }

            when (selectedTabIndex) {
                0 -> {
                    if (userPosts.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Пока нет публикаций",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        PostSection(
                            posts = userPosts,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            navController = navController,
                        )
                    }
                }

                else -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Раздел пока пуст",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountBottomSheet(
    activeUserId: String,
    activeDisplayName: String,
    authError: String?,
    isAuthBusy: Boolean,
    onDismiss: () -> Unit,
    onLogin: (String, String) -> Unit,
    onRegister: (String, String, String) -> Unit,
    onLogout: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    var isRegisterMode by rememberSaveable { mutableStateOf(false) }
    var username by rememberSaveable { mutableStateOf("") }
    var displayName by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }

    ModalBottomSheet(
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Аккаунт",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Текущий профиль: $activeDisplayName (@$activeUserId)",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(false to "Вход", true to "Регистрация").forEach { (registerTab, title) ->
                    val selected = isRegisterMode == registerTab
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { isRegisterMode = registerTab },
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 10.dp),
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Логин") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            if (isRegisterMode) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Имя") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Пароль") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            if (!authError.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = authError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }

            Button(
                enabled = !isAuthBusy,
                shape = RoundedCornerShape(14.dp),
                onClick = {
                    if (isRegisterMode) {
                        onRegister(username, password, displayName)
                    } else {
                        onLogin(username, password)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                if (isAuthBusy) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(if (isRegisterMode) "Создать аккаунт" else "Войти")
            }

            if (activeUserId != MY_USER_ID) {
                OutlinedButton(
                    enabled = !isAuthBusy,
                    shape = RoundedCornerShape(14.dp),
                    onClick = onLogout,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                ) {
                    Text("Выйти из аккаунта")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ServerBottomSheet(
    currentUrl: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    var urlInput by rememberSaveable(currentUrl) { mutableStateOf(currentUrl) }

    ModalBottomSheet(
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Адрес сервера",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                label = { Text("URL API") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextButton(
                    onClick = { urlInput = KtorModule.DEFAULT_BASE_URL },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("По умолчанию")
                }
                FilledTonalButton(
                    shape = RoundedCornerShape(14.dp),
                    onClick = { onSave(urlInput) },
                    modifier = Modifier.weight(1.3f),
                ) {
                    Text("Подключиться")
                }
            }
        }
    }
}