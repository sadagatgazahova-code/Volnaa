package com.kaushalvasava.apps.instagram

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.kaushalvasava.apps.instagram.ui.components.BottomNavItem
import com.kaushalvasava.apps.instagram.ui.components.BottomNavigationBar
import com.kaushalvasava.apps.instagram.ui.navigation.AppNavHost
import com.kaushalvasava.apps.instagram.ui.navigation.NavigationItem
import com.kaushalvasava.apps.instagram.ui.theme.VolnaTheme
import com.kaushalvasava.apps.instagram.viewmodel.HomeViewModel
import moe.tlaster.precompose.PreComposeApp
import moe.tlaster.precompose.navigation.BackStackEntry
import moe.tlaster.precompose.navigation.path
import moe.tlaster.precompose.navigation.rememberNavigator

@Composable
fun App() {
    PreComposeApp {
        VolnaTheme {
            val navController = rememberNavigator()
            val mainViewModel = remember { HomeViewModel() }
            val activeUserId by mainViewModel.currentUserId.collectAsState()

            val topLevelRoutes = listOf(
                NavigationItem.ChatList.route,
                NavigationItem.Home.route,
                NavigationItem.Search.route,
                "${NavigationItem.Profile.route}/{userid}",
            )
            val entry by navController.currentEntry.collectAsState(null)
            val currentRoute: String = (entry as? BackStackEntry)?.route?.route ?: ""
            val isBottomNavVisible: Boolean = topLevelRoutes.contains(currentRoute)

            val navItems = remember {
                listOf(
                    BottomNavItem(
                        label = "Чаты",
                        route = NavigationItem.ChatList.route,
                        icon = Icons.Outlined.ChatBubbleOutline,
                        selectedIcon = Icons.Filled.ChatBubble,
                    ),
                    BottomNavItem(
                        label = "Лента",
                        route = NavigationItem.Home.route,
                        icon = Icons.Outlined.Home,
                        selectedIcon = Icons.Filled.Home,
                    ),
                    BottomNavItem(
                        label = "Поиск",
                        route = NavigationItem.Search.route,
                        icon = Icons.Outlined.Explore,
                        selectedIcon = Icons.Filled.Explore,
                    ),
                    BottomNavItem(
                        label = "Профиль",
                        route = NavigationItem.Profile.route,
                        icon = Icons.Outlined.Person,
                        selectedIcon = Icons.Filled.Person,
                    ),
                )
            }

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    AnimatedVisibility(
                        visible = isBottomNavVisible,
                        enter = fadeIn() + slideInVertically { it / 2 },
                        exit = fadeOut() + slideOutVertically { it / 2 },
                    ) {
                        BottomNavigationBar(
                            items = navItems,
                            currentRoute = currentRoute,
                            onItemClick = { item ->
                                if (item.route == NavigationItem.Profile.route) {
                                    val viewingUserId = (entry as? BackStackEntry)?.path<String>("userid")
                                    if (!currentRoute.startsWith("${item.route}/") || viewingUserId != activeUserId) {
                                        navController.navigate("${NavigationItem.Profile.route}/$activeUserId")
                                    }
                                } else if (currentRoute != item.route && !currentRoute.startsWith("${item.route}/")) {
                                    navController.navigate(item.route)
                                }
                            },
                        )
                    }
                }
            ) { innerPadding ->
                AppNavHost(
                    homeViewModel = mainViewModel,
                    navController = navController,
                    modifier = Modifier.padding(innerPadding),
                )
            }
        }
    }
}

expect fun getDeviceType(): Int

expect fun getPlatformName(): String
