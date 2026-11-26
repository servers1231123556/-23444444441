package com.aura.assistant

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.aura.assistant.ui.components.AuraBackground
import com.aura.assistant.ui.components.AuraNavBar
import com.aura.assistant.ui.components.AuraNavItems
import com.aura.assistant.ui.screens.arena.ArenaScreen
import com.aura.assistant.ui.screens.arena.ArenaViewModel
import com.aura.assistant.ui.screens.chat.ChatScreen
import com.aura.assistant.ui.screens.chat.ChatViewModel
import com.aura.assistant.ui.screens.home.HomeScreen
import com.aura.assistant.ui.screens.home.HomeViewModel
import com.aura.assistant.ui.screens.models.ModelsScreen
import com.aura.assistant.ui.screens.models.ModelsViewModel
import com.aura.assistant.ui.screens.settings.SettingsScreen
import com.aura.assistant.ui.screens.settings.SettingsViewModel
import com.aura.assistant.ui.theme.AuraTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as AuraApp).container
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle()
            val dark = when (settings.themeMode) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }
            AuraTheme(darkTheme = dark) {
                AuraRoot(container)
            }
        }
    }
}

@Composable
private fun AuraRoot(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showNav = currentRoute == null || AuraNavItems.any { it.route == currentRoute }

    AuraBackground {
        Box(Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = "home",
                modifier = Modifier.fillMaxSize(),
                enterTransition = {
                    fadeIn(tween(220)) + slideInHorizontally(tween(280)) { it / 12 }
                },
                exitTransition = {
                    fadeOut(tween(150)) + slideOutHorizontally(tween(240)) { -it / 16 }
                },
                popEnterTransition = {
                    fadeIn(tween(220)) + slideInHorizontally(tween(280)) { -it / 12 }
                },
                popExitTransition = {
                    fadeOut(tween(150)) + slideOutHorizontally(tween(240)) { it / 16 }
                },
            ) {
                composable("home") {
                    val vm: HomeViewModel = viewModel(factory = homeFactory(container))
                    val state by vm.state.collectAsStateWithLifecycle()
                    HomeScreen(
                        state = state,
                        onQueryChange = vm::onQueryChange,
                        onFilterChange = vm::onFilterChange,
                        onNewChat = { prompt -> vm.newChat(prompt) },
                        onOpenChat = { id, prompt ->
                            container.pendingPrompt = prompt
                            navController.navigate("chat/$id")
                        },
                        onRefresh = vm::refresh,
                        onRename = vm::renameChat,
                        onTogglePin = vm::togglePin,
                        onToggleArchive = vm::toggleArchive,
                        onDelete = vm::deleteChat,
                        onDismissError = vm::dismissError,
                        onConsumeCreatedChat = vm::consumeCreatedChat,
                    )
                }

                composable("arena") {
                    val vm: ArenaViewModel = viewModel(factory = arenaFactory(container))
                    ArenaScreen(
                        viewModel = vm,
                        onOpenModels = { navigateTop(navController, "models") },
                    )
                }

                composable("models") {
                    val vm: ModelsViewModel = viewModel(factory = modelsFactory(container))
                    ModelsScreen(
                        viewModel = vm,
                        onOpenChat = { id -> navController.navigate("chat/$id") },
                    )
                }

                composable("settings") {
                    val vm: SettingsViewModel = viewModel(factory = settingsFactory(container))
                    SettingsScreen(viewModel = vm)
                }

                composable(
                    route = "chat/{chatId}",
                    arguments = listOf(navArgument("chatId") { type = NavType.LongType }),
                ) { entry ->
                    val chatId = entry.arguments?.getLong("chatId") ?: return@composable
                    val vm: ChatViewModel = viewModel(
                        key = "chat_$chatId",
                        factory = chatFactory(container, chatId),
                    )
                    LaunchedEffect(chatId) {
                        container.takePendingPrompt()?.let { prompt -> vm.prefill(prompt) }
                    }
                    ChatScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onOpenChat = { id -> navController.navigate("chat/$id") },
                        onOpenModels = { navigateTop(navController, "models") },
                    )
                }
            }

            if (showNav) {
                AuraNavBar(
                    currentRoute = currentRoute,
                    onNavigate = { route -> navigateTop(navController, route) },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}

private fun navigateTop(navController: androidx.navigation.NavHostController, route: String) {
    navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun homeFactory(container: AppContainer) = viewModelFactory {
    initializer {
        HomeViewModel(
            chatRepository = container.chats,
            serverRepository = container.server,
            settingsStore = container.settings,
        )
    }
}

private fun arenaFactory(container: AppContainer) = viewModelFactory {
    initializer {
        ArenaViewModel(
            appContext = container.appContext,
            serverRepository = container.server,
            settingsStore = container.settings,
            ollama = container.ollama,
            autopilot = container.autopilot,
        )
    }
}

private fun modelsFactory(container: AppContainer) = viewModelFactory {
    initializer {
        ModelsViewModel(
            appContext = container.appContext,
            serverRepository = container.server,
            settingsStore = container.settings,
            autopilot = container.autopilot,
            contextLab = container.contextLab,
            chatRepository = container.chats,
        )
    }
}

private fun settingsFactory(container: AppContainer) = viewModelFactory {
    initializer {
        SettingsViewModel(
            appContext = container.appContext,
            settingsStore = container.settings,
            serverRepository = container.server,
            knowledgeRepository = container.knowledge,
            promptRepository = container.prompts,
            chatRepository = container.chats,
        )
    }
}

private fun chatFactory(container: AppContainer, chatId: Long) = viewModelFactory {
    initializer {
        ChatViewModel(
            chatId = chatId,
            appContext = container.appContext,
            chatRepository = container.chats,
            serverRepository = container.server,
            settingsStore = container.settings,
            ollama = container.ollama,
            webSearch = container.web,
            knowledge = container.knowledge,
            promptRepository = container.prompts,
            images = container.images,
            autopilot = container.autopilot,
        )
    }
}
