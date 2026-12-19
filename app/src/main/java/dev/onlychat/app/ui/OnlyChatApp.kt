package dev.onlychat.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import dev.onlychat.app.ui.chat.ChatScreen
import dev.onlychat.app.ui.chat.ChatViewModel
import dev.onlychat.app.ui.settings.SettingsScreen

@Composable
fun OnlyChatApp(viewModel: ChatViewModel) {
    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsState()

    NavHost(navController = navController, startDestination = "chat") {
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
