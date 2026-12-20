package dev.onlychat.app.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import dev.onlychat.app.data.prefs.UiPrefs
import dev.onlychat.app.ui.assistants.AssistantDetailScreen
import dev.onlychat.app.ui.assistants.AssistantsScreen
import dev.onlychat.app.ui.chat.ChatScreen
import dev.onlychat.app.ui.chat.ChatViewModel
import dev.onlychat.app.ui.home.HomeScreen
import dev.onlychat.app.ui.importer.ImportScreen
import dev.onlychat.app.ui.search.SearchScreen
import dev.onlychat.app.ui.settings.ProviderDetailScreen
import dev.onlychat.app.ui.settings.ProvidersScreen
import dev.onlychat.app.ui.settings.SettingsScreen
import dev.onlychat.app.ui.theme.Motion

@Composable
fun OnlyChatApp(
    viewModel: ChatViewModel,
    uiPrefs: UiPrefs
) {
    val navController = rememberNavController()

    // Intentionally do NOT collect uiState or uiPrefs above NavHost so streaming
    // chunks, search keystrokes, or setting toggles never recompose NavHost itself.
    NavHost(
        navController = navController,
        startDestination = "home",
        enterTransition = {
            slideInHorizontally(animationSpec = Motion.spatialDefault()) { it / 4 } +
                fadeIn(animationSpec = Motion.effectsDefault())
        },
        exitTransition = {
            slideOutHorizontally(animationSpec = Motion.spatialDefault()) { -it / 6 } +
                scaleOut(animationSpec = Motion.spatialDefault(), targetScale = 0.96f) +
                fadeOut(animationSpec = Motion.effectsFast())
        },
        popEnterTransition = {
            slideInHorizontally(animationSpec = Motion.spatialDefault()) { -it / 6 } +
                scaleIn(animationSpec = Motion.spatialDefault(), initialScale = 0.96f) +
                fadeIn(animationSpec = Motion.effectsDefault())
        },
        popExitTransition = {
            slideOutHorizontally(animationSpec = Motion.spatialDefault()) { it / 4 } +
                fadeOut(animationSpec = Motion.effectsFast())
        }
    ) {
        composable("home") {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val colorPreset by uiPrefs.colorPreset.collectAsStateWithLifecycle()
            val auxModelId by uiPrefs.auxModelId.collectAsStateWithLifecycle()
            val auxModelName = uiState.models.firstOrNull { it.id == auxModelId }?.displayName
            HomeScreen(
                assistants = uiState.assistants,
                activeAssistant = uiState.activeAssistant,
                providers = uiState.providers,
                models = uiState.models,
                recentSummaries = uiState.summaries,
                colorPreset = colorPreset,
                auxModelName = auxModelName,
                onStartNewChat = {
                    viewModel.newConversation()
                    navController.navigate("chat") {
                        launchSingleTop = true
                    }
                },
                onOpenConversation = { id ->
                    viewModel.selectConversation(id)
                    navController.navigate("chat") {
                        launchSingleTop = true
                    }
                },
                onOpenSearch = { navController.navigate("search") },
                onOpenProviders = { navController.navigate("providers") },
                onOpenAssistants = { navController.navigate("assistants") },
                onOpenSettings = { navController.navigate("settings") }
            )
        }
        composable("search") {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val searchHistory by uiPrefs.searchHistory.collectAsStateWithLifecycle()
            SearchScreen(
                assistants = uiState.assistants,
                selectedAssistantId = uiState.selectedAssistantFilterId,
                allSummaries = uiState.summaries,
                searchQuery = uiState.searchQuery,
                searchUiResults = uiState.searchUiResults,
                isSearching = uiState.isSearching,
                searchError = uiState.searchError,
                searchHistory = searchHistory,
                onAddHistory = uiPrefs::addSearchHistory,
                onRemoveHistory = uiPrefs::removeSearchHistory,
                onClearHistory = uiPrefs::clearSearchHistory,
                onSearch = viewModel::onSearch,
                onSelectConversation = { id ->
                    viewModel.selectConversation(id)
                    navController.navigate("chat") {
                        popUpTo("home") { inclusive = false }
                        launchSingleTop = true
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }
        composable("chat") {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val enterToSend by uiPrefs.enterToSend.collectAsStateWithLifecycle()
            val autoScrollStreaming by uiPrefs.autoScrollStreaming.collectAsStateWithLifecycle()
            val showUsageBar by uiPrefs.showUsageBar.collectAsStateWithLifecycle()
            val showDetailedMetrics by uiPrefs.showDetailedMetrics.collectAsStateWithLifecycle()
            val compactPrompt by uiPrefs.compactPrompt.collectAsStateWithLifecycle()
            val chatBackgroundStyle by uiPrefs.chatBackgroundStyle.collectAsStateWithLifecycle()
            val chatBackgroundImagePath by uiPrefs.chatBackgroundImagePath.collectAsStateWithLifecycle()
            val chatBackgroundDim by uiPrefs.chatBackgroundDim.collectAsStateWithLifecycle()
            val chatBackgroundBlur by uiPrefs.chatBackgroundBlur.collectAsStateWithLifecycle()
            ChatScreen(
                state = uiState,
                enterToSend = enterToSend,
                autoScrollStreaming = autoScrollStreaming,
                showUsageBar = showUsageBar,
                showDetailedMetrics = showDetailedMetrics,
                defaultCompactPrompt = compactPrompt,
                chatBackgroundStyle = chatBackgroundStyle,
                chatBackgroundImagePath = chatBackgroundImagePath,
                chatBackgroundDim = chatBackgroundDim,
                chatBackgroundBlur = chatBackgroundBlur,
                onSelectConversation = viewModel::selectConversation,
                onNewConversation = viewModel::newConversation,
                onDeleteConversation = viewModel::deleteConversation,
                onTogglePin = viewModel::togglePin,
                onRenameConversation = viewModel::renameConversation,
                onRegenerateTitle = viewModel::regenerateConversationTitle,
                onSearchQueryChange = viewModel::onSearchQueryChange,
                onSendMessage = viewModel::sendMessage,
                onStopStreaming = viewModel::stopStreaming,
                onRegenerateNode = viewModel::regenerateNode,
                onSwitchVariant = viewModel::switchVariant,
                onEditMessage = viewModel::editMessageText,
                onEditUserAndResend = viewModel::editUserMessageAndResend,
                onToggleBookmark = viewModel::toggleBookmark,
                onBranchFromNode = viewModel::branchFromNode,
                onDeleteNode = viewModel::deleteNode,
                onCompactContext = viewModel::compactContext,
                onEditCompaction = viewModel::editCompaction,
                onSelectModel = viewModel::selectModel,
                onToggleModelFavorite = viewModel::toggleModelFavorite,
                onSavePolicy = viewModel::updateSessionPolicy,
                onSaveSystemPrompt = viewModel::updateSystemPrompt,
                onInspectWire = viewModel::openWireInspector,
                onCloseWireInspector = viewModel::closeWireInspector,
                onClearBanner = viewModel::clearBanner,
                onSelectAssistant = viewModel::selectAssistantFilter,
                onEditAssistant = { id -> navController.navigate("assistant/$id") },
                onMoveConversation = viewModel::moveConversationToAssistant,
                onOpenAssistants = { navController.navigate("assistants") },
                onOpenSearch = { navController.navigate("search") },
                onOpenHome = {
                    navController.popBackStack("home", inclusive = false)
                },
                onOpenSettings = { navController.navigate("settings") }
            )
        }
        composable("assistants") {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            AssistantsScreen(
                assistants = uiState.assistants,
                promptModules = uiState.promptModules,
                summaries = uiState.summaries,
                onOpenAssistant = { id -> navController.navigate("assistant/$id") },
                onAddAssistant = { navController.navigate("assistant/new") },
                onSaveAssistant = viewModel::saveAssistant,
                onMergeDuplicates = viewModel::mergeDuplicateAssistantsByName,
                onSaveModule = viewModel::savePromptModule,
                onDeleteModule = viewModel::deletePromptModule,
                onBack = { navController.popBackStack() }
            )
        }
        composable("assistant/new") {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            AssistantDetailScreen(
                assistant = null,
                allModules = uiState.promptModules,
                providers = uiState.providers,
                models = uiState.models,
                currentProvider = uiState.activeProvider,
                currentModel = uiState.activeModel,
                currentSessionPolicy = uiState.sessionPolicyOverride,
                sortOrderForNew = uiState.assistants.size,
                onToggleModelFavorite = viewModel::toggleModelFavorite,
                onGenerateDescription = viewModel::generateAssistantDescription,
                onSaveAssistant = viewModel::saveAssistant,
                onDeleteAssistant = viewModel::deleteAssistant,
                onSaveNewModule = viewModel::savePromptModule,
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = "assistant/{assistantId}",
            arguments = listOf(navArgument("assistantId") { type = NavType.StringType })
        ) { backStackEntry ->
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val assistantId = backStackEntry.arguments?.getString("assistantId")
            val assistant = uiState.assistants.find { it.id == assistantId }
            AssistantDetailScreen(
                assistant = assistant,
                allModules = uiState.promptModules,
                providers = uiState.providers,
                models = uiState.models,
                currentProvider = uiState.activeProvider,
                currentModel = uiState.activeModel,
                currentSessionPolicy = uiState.sessionPolicyOverride,
                sortOrderForNew = uiState.assistants.size,
                onToggleModelFavorite = viewModel::toggleModelFavorite,
                onGenerateDescription = viewModel::generateAssistantDescription,
                onSaveAssistant = viewModel::saveAssistant,
                onDeleteAssistant = viewModel::deleteAssistant,
                onSaveNewModule = viewModel::savePromptModule,
                onBack = { navController.popBackStack() }
            )
        }
        composable("settings") {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val themeMode by uiPrefs.themeMode.collectAsStateWithLifecycle()
            val dynamicColor by uiPrefs.dynamicColor.collectAsStateWithLifecycle()
            val colorPreset by uiPrefs.colorPreset.collectAsStateWithLifecycle()
            val pureBlack by uiPrefs.pureBlack.collectAsStateWithLifecycle()
            val chatBackgroundStyle by uiPrefs.chatBackgroundStyle.collectAsStateWithLifecycle()
            val chatBackgroundImagePath by uiPrefs.chatBackgroundImagePath.collectAsStateWithLifecycle()
            val chatBackgroundDim by uiPrefs.chatBackgroundDim.collectAsStateWithLifecycle()
            val chatBackgroundBlur by uiPrefs.chatBackgroundBlur.collectAsStateWithLifecycle()
            val hapticsEnabled by uiPrefs.haptics.collectAsStateWithLifecycle()
            val fontScale by uiPrefs.fontScale.collectAsStateWithLifecycle()
            val customFontFile by uiPrefs.customFontFile.collectAsStateWithLifecycle()
            val customFontLabel by uiPrefs.customFontLabel.collectAsStateWithLifecycle()
            val enterToSend by uiPrefs.enterToSend.collectAsStateWithLifecycle()
            val autoScrollStreaming by uiPrefs.autoScrollStreaming.collectAsStateWithLifecycle()
            val showUsageBar by uiPrefs.showUsageBar.collectAsStateWithLifecycle()
            val showDetailedMetrics by uiPrefs.showDetailedMetrics.collectAsStateWithLifecycle()
            val contextTurnLimit by uiPrefs.contextTurnLimit.collectAsStateWithLifecycle()
            val contextTokenLimit by uiPrefs.contextTokenLimit.collectAsStateWithLifecycle()
            val compactPrompt by uiPrefs.compactPrompt.collectAsStateWithLifecycle()
            val auxModelId by uiPrefs.auxModelId.collectAsStateWithLifecycle()
            val auxThinkingMode by uiPrefs.auxThinkingMode.collectAsStateWithLifecycle()
            val autoTitleEnabled by uiPrefs.autoTitleEnabled.collectAsStateWithLifecycle()
            SettingsScreen(
                providers = uiState.providers,
                models = uiState.models,
                assistants = uiState.assistants,
                themeMode = themeMode,
                dynamicColor = dynamicColor,
                colorPreset = colorPreset,
                pureBlack = pureBlack,
                chatBackgroundStyle = chatBackgroundStyle,
                chatBackgroundImagePath = chatBackgroundImagePath,
                chatBackgroundDim = chatBackgroundDim,
                chatBackgroundBlur = chatBackgroundBlur,
                hapticsEnabled = hapticsEnabled,
                fontScale = fontScale,
                customFontFile = customFontFile,
                customFontLabel = customFontLabel,
                enterToSend = enterToSend,
                autoScrollStreaming = autoScrollStreaming,
                showUsageBar = showUsageBar,
                showDetailedMetrics = showDetailedMetrics,
                contextTurnLimit = contextTurnLimit,
                contextTokenLimit = contextTokenLimit,
                compactPrompt = compactPrompt,
                auxModelId = auxModelId,
                auxThinkingMode = auxThinkingMode,
                autoTitleEnabled = autoTitleEnabled,
                onThemeModeChange = uiPrefs::setThemeMode,
                onDynamicColorChange = uiPrefs::setDynamicColor,
                onColorPresetChange = uiPrefs::setColorPreset,
                onCustomFontChange = uiPrefs::setCustomFont,
                onClearCustomFont = uiPrefs::clearCustomFont,
                onPureBlackChange = uiPrefs::setPureBlack,
                onChatBackgroundStyleChange = uiPrefs::setChatBackgroundStyle,
                onChatBackgroundImageChange = uiPrefs::setChatBackgroundImagePath,
                onChatBackgroundDimChange = uiPrefs::setChatBackgroundDim,
                onChatBackgroundBlurChange = uiPrefs::setChatBackgroundBlur,
                onHapticsChange = uiPrefs::setHaptics,
                onFontScaleChange = uiPrefs::setFontScale,
                onEnterToSendChange = uiPrefs::setEnterToSend,
                onAutoScrollChange = uiPrefs::setAutoScrollStreaming,
                onShowUsageBarChange = uiPrefs::setShowUsageBar,
                onShowDetailedMetricsChange = uiPrefs::setShowDetailedMetrics,
                onContextTurnLimitChange = uiPrefs::setContextTurnLimit,
                onContextTokenLimitChange = uiPrefs::setContextTokenLimit,
                onCompactPromptChange = uiPrefs::setCompactPrompt,
                onAuxModelIdChange = uiPrefs::setAuxModelId,
                onAuxThinkingModeChange = uiPrefs::setAuxThinkingMode,
                onTestAuxModel = viewModel::testAuxModel,
                onAutoTitleEnabledChange = uiPrefs::setAutoTitleEnabled,
                onOpenProviders = { navController.navigate("providers") },
                onOpenAssistants = { navController.navigate("assistants") },
                onOpenImport = { navController.navigate("import") },
                onBack = { navController.popBackStack() }
            )
        }
        composable("providers") {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            ProvidersScreen(
                providers = uiState.providers,
                models = uiState.models,
                onOpenProvider = { id -> navController.navigate("provider/$id") },
                onAddProvider = { navController.navigate("provider/new") },
                onBack = { navController.popBackStack() }
            )
        }
        composable("import") {
            ImportScreen(
                onBack = { navController.popBackStack() }
            )
        }
        composable("provider/new") {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            ProviderDetailScreen(
                provider = null,
                models = emptyList(),
                sortOrderForNew = uiState.providers.size,
                onSaveProvider = viewModel::saveProvider,
                onDeleteProvider = viewModel::deleteProvider,
                onSaveModel = viewModel::saveModel,
                onToggleModelFavorite = viewModel::toggleModelFavorite,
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
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val providerId = backStackEntry.arguments?.getString("providerId")
            val provider = uiState.providers.find { it.id == providerId }
            ProviderDetailScreen(
                provider = provider,
                models = uiState.models,
                sortOrderForNew = uiState.providers.size,
                onSaveProvider = viewModel::saveProvider,
                onDeleteProvider = viewModel::deleteProvider,
                onSaveModel = viewModel::saveModel,
                onToggleModelFavorite = viewModel::toggleModelFavorite,
                onDeleteModel = viewModel::deleteModel,
                onFetchModels = viewModel::fetchModelsForProvider,
                onImportFetchedModels = viewModel::importFetchedModels,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
