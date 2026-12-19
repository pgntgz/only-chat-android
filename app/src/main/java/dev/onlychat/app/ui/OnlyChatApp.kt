package dev.onlychat.app.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dev.onlychat.app.data.prefs.ThemeMode
import dev.onlychat.app.ui.chat.ChatScreen
import dev.onlychat.app.ui.chat.ChatViewModel
import dev.onlychat.app.ui.settings.ProviderDetailScreen
import dev.onlychat.app.ui.settings.SettingsScreen
import dev.onlychat.app.ui.theme.Motion

@Composable
fun OnlyChatApp(
    viewModel: ChatViewModel,
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    pureBlack: Boolean,
    hapticsEnabled: Boolean,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onPureBlackChange: (Boolean) -> Unit,
    onHapticsChange: (Boolean) -> Unit
) {
    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    NavHost(
        navController = navController,
        startDestination = "chat",
        enterTransition = {
            slideInHorizontally(animationSpec = Motion.spatialDefault()) { it / 10 } +
                fadeIn(animationSpec = Motion.effectsDefault())
        },
        exitTransition = {
            slideOutHorizontally(animationSpec = Motion.spatialDefault()) { -it / 10 } +
                fadeOut(animationSpec = Motion.effectsDefault())
        },
        popEnterTransition = {
            slideInHorizontally(animationSpec = Motion.spatialDefault()) { -it / 10 } +
                fadeIn(animationSpec = Motion.effectsDefault())
        },
        popExitTransition = {
            slideOutHorizontally(animationSpec = Motion.spatialDefault()) { it / 10 } +
                fadeOut(animationSpec = Motion.effectsDefault())
        }
    ) {
        composable("chat") {
            ChatScreen(
                state = uiState,
                onSelectConversation = viewModel::selectConversation,
                onNewConversation = viewModel::newConversation,
                onDeleteConversation = viewModel::deleteConversation,
                onTogglePin = viewModel::togglePin,
                onSearchQueryChange = viewModel::onSearchQueryChange,
                onSendMessage = viewModel::sendMessage,
                onStopStreaming = viewModel::stopStreaming,
                onRegenerateNode = viewModel::regenerateNode,
                onSwitchVariant = viewModel::switchVariant,
                onSelectModel = viewModel::selectModel,
                onSavePolicy = viewModel::updateSessionPolicy,
                onSaveSystemPrompt = viewModel::updateSystemPrompt,
                onInspectWire = viewModel::openWireInspector,
                onCloseWireInspector = viewModel::closeWireInspector,
                onClearBanner = viewModel::clearBanner,
                onOpenSettings = { navController.navigate("settings") }
            )
        }
        composable("settings") {
            SettingsScreen(
                providers = uiState.providers,
                models = uiState.models,
                themeMode = themeMode,
                dynamicColor = dynamicColor,
                pureBlack = pureBlack,
                hapticsEnabled = hapticsEnabled,
                onThemeModeChange = onThemeModeChange,
                onDynamicColorChange = onDynamicColorChange,
                onPureBlackChange = onPureBlackChange,
                onHapticsChange = onHapticsChange,
                onOpenProvider = { id -> navController.navigate("provider/$id") },
                onAddProvider = { navController.navigate("provider/new") },
                onBack = { navController.popBackStack() }
            )
        }
        composable("provider/new") {
            ProviderDetailScreen(
                provider = null,
                models = emptyList(),
                sortOrderForNew = uiState.providers.size,
                onSaveProvider = viewModel::saveProvider,
                onDeleteProvider = viewModel::deleteProvider,
                onSaveModel = viewModel::saveModel,
                onDeleteModel = viewModel::deleteModel,
                onFetchModels = viewModel::fetchModelsForProvider,
                onImportFetchedModels = viewModel::importFetchedModels,
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = "provider/{providerId}",
            arguments = listOf(navArgument("providerId") { type = NavType.StringType })
        ) { backStackEntry ->
            val providerId = backStackEntry.arguments?.getString("providerId")
            val provider = uiState.providers.find { it.id == providerId }
            ProviderDetailScreen(
                provider = provider,
                models = uiState.models,
                sortOrderForNew = uiState.providers.size,
                onSaveProvider = viewModel::saveProvider,
                onDeleteProvider = viewModel::deleteProvider,
                onSaveModel = viewModel::saveModel,
                onDeleteModel = viewModel::deleteModel,
                onFetchModels = viewModel::fetchModelsForProvider,
                onImportFetchedModels = viewModel::importFetchedModels,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
