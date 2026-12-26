package dev.onlychat.app.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dev.onlychat.app.data.db.DatabaseMaintenanceCoordinator
import dev.onlychat.app.data.prefs.UiPrefs
import dev.onlychat.app.data.websearch.WebSearchEngine
import dev.onlychat.app.data.websearch.WebSearchMode
import dev.onlychat.app.ui.assistants.AssistantDetailScreen
import dev.onlychat.app.ui.assistants.AssistantsScreen
import dev.onlychat.app.ui.chat.ChatScreen
import dev.onlychat.app.ui.chat.ChatViewModel
import dev.onlychat.app.ui.home.HomeScreen
import dev.onlychat.app.ui.importer.ImportScreen
import dev.onlychat.app.ui.onboarding.FontOnboardingScreen
import dev.onlychat.app.ui.search.SearchScreen
import dev.onlychat.app.ui.settings.AboutSettingsScreen
import dev.onlychat.app.ui.settings.AppearanceSettingsScreen
import dev.onlychat.app.ui.settings.ChatContextSettingsScreen
import dev.onlychat.app.ui.settings.DataIndexSettingsScreen
import dev.onlychat.app.ui.settings.DisplayDebugSettingsScreen
import dev.onlychat.app.ui.settings.ModelsSettingsScreen
import dev.onlychat.app.ui.settings.ProviderDetailScreen
import dev.onlychat.app.ui.settings.ProvidersScreen
import dev.onlychat.app.ui.settings.RemoteSyncScreen
import dev.onlychat.app.ui.settings.SettingsRoutes
import dev.onlychat.app.ui.settings.SettingsScreen
import dev.onlychat.app.ui.settings.UsageStatsScreen
import dev.onlychat.app.ui.theme.Motion

@Composable
fun OnlyChatApp(
    viewModel: ChatViewModel,
    uiPrefs: UiPrefs,
    maintenanceCoordinator: DatabaseMaintenanceCoordinator? = null
) {
    val navController = rememberNavController()
    // Determine startDestination once at composition start so toggling onboarding never recreates NavHost
    val startDestination = remember {
        if (!uiPrefs.fontOnboardingCompleted.value && uiPrefs.customFontFile.value.isBlank()) {
            SettingsRoutes.FONT_ONBOARDING
        } else {
            "home"
        }
    }

    // Intentionally do NOT collect uiState or uiPrefs above NavHost so streaming
    // chunks, search keystrokes, or setting toggles never recompose NavHost itself.
    NavHost(
        navController = navController,
        startDestination = startDestination,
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
        composable(SettingsRoutes.FONT_ONBOARDING) {
            val uiFontId by uiPrefs.uiFontId.collectAsStateWithLifecycle()
            val uiFontLabel by uiPrefs.uiFontLabel.collectAsStateWithLifecycle()
            val codeFontId by uiPrefs.codeFontId.collectAsStateWithLifecycle()
            val hasBackStack = navController.previousBackStackEntry != null
            FontOnboardingScreen(
                uiFontId = uiFontId,
                uiFontLabel = uiFontLabel,
                codeFontId = codeFontId,
                canNavigateBack = hasBackStack,
                onApplyUiFont = uiPrefs::setUiFont,
                onApplyCodeFont = uiPrefs::setCodeFont,
                onComplete = {
                    uiPrefs.setFontOnboardingCompleted(true)
                    if (hasBackStack) {
                        navController.popBackStack()
                    } else {
                        navController.navigate("home") {
                            popUpTo(SettingsRoutes.FONT_ONBOARDING) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                }
            )
        }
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
                onStartNewChatWithAssistant = { roleId ->
                    if (!roleId.isNullOrBlank()) {
                        viewModel.selectAssistantFilter(roleId)
                    }
                    viewModel.newConversation()
                    navController.navigate("chat") {
                        launchSingleTop = true
                    }
                },
                onStartNewResearch = {
                    viewModel.newResearchConversation()
                    navController.navigate("chat") {
                        launchSingleTop = true
                    }
                },
                onOpenConversation = { id ->
                    viewModel.selectConversation(id, targetNodeId = null)
                    navController.navigate("chat") {
                        launchSingleTop = true
                    }
                },
                onOpenSearch = { navController.navigate("search") },
                onOpenProviders = { navController.navigate(SettingsRoutes.PROVIDERS) },
                onOpenAssistants = { navController.navigate(SettingsRoutes.ASSISTANTS) },
                onOpenUsageStats = { navController.navigate(SettingsRoutes.USAGE_STATS) },
                onOpenSettings = { navController.navigate(SettingsRoutes.HUB) }
            )
        }
        composable("search") {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val searchHistory by uiPrefs.searchHistory.collectAsStateWithLifecycle()
            val searchIndexState by viewModel.searchIndexState.collectAsStateWithLifecycle()
            SearchScreen(
                assistants = uiState.assistants,
                selectedAssistantId = uiState.selectedAssistantFilterId,
                allSummaries = uiState.summaries,
                searchQuery = uiState.searchQuery,
                searchUiResults = uiState.searchUiResults,
                isSearching = uiState.isSearching,
                searchError = uiState.searchError,
                searchIndexState = searchIndexState,
                searchHistory = searchHistory,
                onAddHistory = uiPrefs::addSearchHistory,
                onRemoveHistory = uiPrefs::removeSearchHistory,
                onClearHistory = uiPrefs::clearSearchHistory,
                onSearch = viewModel::onSearch,
                onSelectConversation = { id, targetNodeId ->
                    viewModel.selectConversation(id, targetNodeId = targetNodeId)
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
            val streamingAnimStyle by uiPrefs.streamingAnimStyle.collectAsStateWithLifecycle()
            val streamingIndicatorSkin by uiPrefs.streamingIndicatorSkin.collectAsStateWithLifecycle()
            val postStreamScrollMode by uiPrefs.postStreamScrollMode.collectAsStateWithLifecycle()
            val showUsageBar by uiPrefs.showUsageBar.collectAsStateWithLifecycle()
            val showDetailedMetrics by uiPrefs.showDetailedMetrics.collectAsStateWithLifecycle()
            val compactPrompt by uiPrefs.compactPrompt.collectAsStateWithLifecycle()
            val chatBackgroundStyle by uiPrefs.chatBackgroundStyle.collectAsStateWithLifecycle()
            val chatBackgroundImagePath by uiPrefs.chatBackgroundImagePath.collectAsStateWithLifecycle()
            val chatBackgroundDim by uiPrefs.chatBackgroundDim.collectAsStateWithLifecycle()
            val chatBackgroundBlur by uiPrefs.chatBackgroundBlur.collectAsStateWithLifecycle()
            val webSearchModeRaw by uiPrefs.webSearchMode.collectAsStateWithLifecycle()
            val webSearchEngineRaw by uiPrefs.webSearchEngine.collectAsStateWithLifecycle()
            val appWebSearchMode = remember(webSearchModeRaw) {
                runCatching { WebSearchMode.valueOf(webSearchModeRaw) }.getOrDefault(WebSearchMode.OFF)
            }
            val appWebSearchEngine = remember(webSearchEngineRaw) {
                runCatching { WebSearchEngine.valueOf(webSearchEngineRaw) }.getOrDefault(WebSearchEngine.GOOGLE_GROUNDING)
            }
            ChatScreen(
                state = uiState,
                enterToSend = enterToSend,
                autoScrollStreaming = autoScrollStreaming,
                streamingAnimStyle = streamingAnimStyle,
                streamingIndicatorSkin = streamingIndicatorSkin,
                postStreamScrollMode = postStreamScrollMode,
                showUsageBar = showUsageBar,
                showDetailedMetrics = showDetailedMetrics,
                defaultCompactPrompt = compactPrompt,
                chatBackgroundStyle = chatBackgroundStyle,
                chatBackgroundImagePath = chatBackgroundImagePath,
                chatBackgroundDim = chatBackgroundDim,
                chatBackgroundBlur = chatBackgroundBlur,
                appWebSearchMode = appWebSearchMode,
                appWebSearchEngineLabel = appWebSearchEngine.label,
                onSelectAppWebSearchMode = { m -> uiPrefs.setWebSearchMode(m.name) },
                onOpenWebSearchSettings = {
                    navController.navigate(SettingsRoutes.withFocus(SettingsRoutes.CHAT_CONTEXT, "web_search_config"))
                },
                onSelectConversation = { id -> viewModel.selectConversation(id, targetNodeId = null) },
                onConsumePendingJumpNode = viewModel::consumePendingJumpNode,
                onNewConversation = viewModel::newConversation,
                onNewResearchConversation = viewModel::newResearchConversation,
                onToggleResearchMode = viewModel::toggleActiveConversationResearchMode,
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
                onBranchAndEditUser = viewModel::branchAndEditUserMessageAndResend,
                onToggleBookmark = viewModel::toggleBookmark,
                onBranchFromNode = viewModel::branchFromNode,
                onDeleteNode = viewModel::deleteNode,
                onCompactContext = viewModel::compactContext,
                onEditCompaction = viewModel::editCompaction,
                onSelectModel = viewModel::selectModel,
                onToggleModelFavorite = viewModel::toggleModelFavorite,
                onSavePolicy = viewModel::updateSessionPolicy,
                onSaveSystemPrompt = viewModel::updateSystemPrompt,
                onSavePromptConfig = viewModel::updatePromptConfig,
                onInspectWire = viewModel::openWireInspector,
                onCloseWireInspector = viewModel::closeWireInspector,
                onClearBanner = viewModel::clearBanner,
                onSelectAssistant = viewModel::selectAssistantFilter,
                onEditAssistant = { id -> navController.navigate("assistant/$id") },
                onMoveConversation = viewModel::moveConversationToAssistant,
                onCopyConversation = viewModel::copyConversationToAssistant,
                onOpenAssistants = { navController.navigate(SettingsRoutes.ASSISTANTS) },
                onOpenSearch = { navController.navigate("search") },
                onOpenHome = {
                    navController.popBackStack("home", inclusive = false)
                },
                onOpenSettings = { navController.navigate(SettingsRoutes.HUB) }
            )
        }
        composable(SettingsRoutes.ASSISTANTS) {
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

        // ---- Settings Hub (v1.0.0) ----
        composable(SettingsRoutes.HUB) {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val themeMode by uiPrefs.themeMode.collectAsStateWithLifecycle()
            val colorPreset by uiPrefs.colorPreset.collectAsStateWithLifecycle()
            val chatBackgroundStyle by uiPrefs.chatBackgroundStyle.collectAsStateWithLifecycle()
            val uiFontLabel by uiPrefs.uiFontLabel.collectAsStateWithLifecycle()
            val panguSpacingEnabled by uiPrefs.panguSpacingEnabled.collectAsStateWithLifecycle()
            val contextTurnLimit by uiPrefs.contextTurnLimit.collectAsStateWithLifecycle()
            val contextTokenLimit by uiPrefs.contextTokenLimit.collectAsStateWithLifecycle()
            val showUsageBar by uiPrefs.showUsageBar.collectAsStateWithLifecycle()
            val showDetailedMetrics by uiPrefs.showDetailedMetrics.collectAsStateWithLifecycle()
            val searchIndexState by viewModel.searchIndexState.collectAsStateWithLifecycle()
            val configuredProviders = remember(uiState.providers) {
                uiState.providers.count { it.apiKey.isNotBlank() }
            }
            SettingsScreen(
                providerCount = uiState.providers.size,
                configuredProviderCount = configuredProviders,
                modelCount = uiState.models.size,
                assistantCount = uiState.assistants.size,
                themeMode = themeMode,
                colorPreset = colorPreset,
                chatBackgroundStyle = chatBackgroundStyle,
                uiFontLabel = uiFontLabel,
                panguSpacingEnabled = panguSpacingEnabled,
                contextTurnLimit = contextTurnLimit,
                contextTokenLimit = contextTokenLimit,
                showUsageBar = showUsageBar,
                showDetailedMetrics = showDetailedMetrics,
                searchIndexState = searchIndexState,
                onNavigateRoute = { route, focusKey ->
                    navController.navigate(SettingsRoutes.withFocus(route, focusKey))
                },
                onBack = { navController.popBackStack() }
            )
        }

        // ---- 1. 模型与服务商 ----
        composable(
            route = "${SettingsRoutes.MODELS}?focus={focus}",
            arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })
        ) { entry ->
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val auxModelId by uiPrefs.auxModelId.collectAsStateWithLifecycle()
            val auxThinkingMode by uiPrefs.auxThinkingMode.collectAsStateWithLifecycle()
            ModelsSettingsScreen(
                providers = uiState.providers,
                models = uiState.models,
                auxModelId = auxModelId,
                auxThinkingMode = auxThinkingMode,
                focusKey = entry.arguments?.getString("focus"),
                onAuxModelIdChange = uiPrefs::setAuxModelId,
                onAuxThinkingModeChange = uiPrefs::setAuxThinkingMode,
                onTestAuxModel = viewModel::testAuxModel,
                onOpenProviders = { navController.navigate(SettingsRoutes.PROVIDERS) },
                onBack = { navController.popBackStack() }
            )
        }

        // ---- 3. 外观与排版 ----
        composable(
            route = "${SettingsRoutes.APPEARANCE}?focus={focus}",
            arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })
        ) { entry ->
            val themeMode by uiPrefs.themeMode.collectAsStateWithLifecycle()
            val colorPreset by uiPrefs.colorPreset.collectAsStateWithLifecycle()
            val pureBlack by uiPrefs.pureBlack.collectAsStateWithLifecycle()
            val chatBackgroundStyle by uiPrefs.chatBackgroundStyle.collectAsStateWithLifecycle()
            val chatBackgroundImagePath by uiPrefs.chatBackgroundImagePath.collectAsStateWithLifecycle()
            val chatBackgroundDim by uiPrefs.chatBackgroundDim.collectAsStateWithLifecycle()
            val chatBackgroundBlur by uiPrefs.chatBackgroundBlur.collectAsStateWithLifecycle()
            val uiFontId by uiPrefs.uiFontId.collectAsStateWithLifecycle()
            val uiFontLabel by uiPrefs.uiFontLabel.collectAsStateWithLifecycle()
            val codeFontId by uiPrefs.codeFontId.collectAsStateWithLifecycle()
            val codeFontLabel by uiPrefs.codeFontLabel.collectAsStateWithLifecycle()
            val fontScale by uiPrefs.fontScale.collectAsStateWithLifecycle()
            val panguSpacingEnabled by uiPrefs.panguSpacingEnabled.collectAsStateWithLifecycle()
            val punctCompressionEnabled by uiPrefs.punctuationCompressionEnabled.collectAsStateWithLifecycle()
            val codeLigaturesEnabled by uiPrefs.codeLigaturesEnabled.collectAsStateWithLifecycle()
            val hapticsEnabled by uiPrefs.haptics.collectAsStateWithLifecycle()
            AppearanceSettingsScreen(
                themeMode = themeMode,
                colorPreset = colorPreset,
                pureBlack = pureBlack,
                chatBackgroundStyle = chatBackgroundStyle,
                chatBackgroundImagePath = chatBackgroundImagePath,
                chatBackgroundDim = chatBackgroundDim,
                chatBackgroundBlur = chatBackgroundBlur,
                uiFontId = uiFontId,
                uiFontLabel = uiFontLabel,
                codeFontId = codeFontId,
                codeFontLabel = codeFontLabel,
                fontScale = fontScale,
                panguSpacingEnabled = panguSpacingEnabled,
                punctuationCompressionEnabled = punctCompressionEnabled,
                codeLigaturesEnabled = codeLigaturesEnabled,
                hapticsEnabled = hapticsEnabled,
                focusKey = entry.arguments?.getString("focus"),
                onThemeModeChange = uiPrefs::setThemeMode,
                onColorPresetChange = uiPrefs::setColorPreset,
                onPureBlackChange = uiPrefs::setPureBlack,
                onChatBackgroundStyleChange = uiPrefs::setChatBackgroundStyle,
                onChatBackgroundImageChange = uiPrefs::setChatBackgroundImagePath,
                onChatBackgroundDimChange = uiPrefs::setChatBackgroundDim,
                onChatBackgroundBlurChange = uiPrefs::setChatBackgroundBlur,
                onUiFontChange = uiPrefs::setUiFont,
                onCodeFontChange = uiPrefs::setCodeFont,
                onFontScaleChange = uiPrefs::setFontScale,
                onPanguSpacingChange = uiPrefs::setPanguSpacingEnabled,
                onPunctuationCompressionChange = uiPrefs::setPunctuationCompressionEnabled,
                onCodeLigaturesChange = uiPrefs::setCodeLigaturesEnabled,
                onHapticsChange = uiPrefs::setHaptics,
                onOpenFontOnboarding = { navController.navigate(SettingsRoutes.FONT_ONBOARDING) },
                onBack = { navController.popBackStack() }
            )
        }

        // ---- 4. 对话与上下文 ----
        composable(
            route = "${SettingsRoutes.CHAT_CONTEXT}?focus={focus}",
            arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })
        ) { entry ->
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val enterToSend by uiPrefs.enterToSend.collectAsStateWithLifecycle()
            val autoScrollStreaming by uiPrefs.autoScrollStreaming.collectAsStateWithLifecycle()
            val streamingAnimStyle by uiPrefs.streamingAnimStyle.collectAsStateWithLifecycle()
            val streamingIndicatorSkin by uiPrefs.streamingIndicatorSkin.collectAsStateWithLifecycle()
            val postStreamScrollMode by uiPrefs.postStreamScrollMode.collectAsStateWithLifecycle()
            val autoTitleEnabled by uiPrefs.autoTitleEnabled.collectAsStateWithLifecycle()
            val contextTurnLimit by uiPrefs.contextTurnLimit.collectAsStateWithLifecycle()
            val contextTokenLimit by uiPrefs.contextTokenLimit.collectAsStateWithLifecycle()
            val cacheFriendlyTrimming by uiPrefs.cacheFriendlyTrimming.collectAsStateWithLifecycle()
            val compactPrompt by uiPrefs.compactPrompt.collectAsStateWithLifecycle()
            val webSearchEngineRaw by uiPrefs.webSearchEngine.collectAsStateWithLifecycle()
            val webSearchBaseUrl by uiPrefs.webSearchBaseUrl.collectAsStateWithLifecycle()
            val webSearchApiKey by uiPrefs.webSearchApiKey.collectAsStateWithLifecycle()
            val webSearchGoogleCx by uiPrefs.webSearchGoogleCx.collectAsStateWithLifecycle()
            val webSearchMaxResults by uiPrefs.webSearchMaxResults.collectAsStateWithLifecycle()
            val webSearchRewriteQuery by uiPrefs.webSearchRewriteQuery.collectAsStateWithLifecycle()
            val researchMaxRounds by uiPrefs.researchMaxRounds.collectAsStateWithLifecycle()
            val researchFetchPages by uiPrefs.researchFetchPages.collectAsStateWithLifecycle()
            val researchUseAuxPlanner by uiPrefs.researchUseAuxPlanner.collectAsStateWithLifecycle()
            val remoteMcpUrl by uiPrefs.remoteMcpUrl.collectAsStateWithLifecycle()
            val remoteMcpAuthHeader by uiPrefs.remoteMcpAuthHeader.collectAsStateWithLifecycle()
            val remoteMcpToolName by uiPrefs.remoteMcpToolName.collectAsStateWithLifecycle()
            val webSearchEngine = remember(webSearchEngineRaw) {
                runCatching { WebSearchEngine.valueOf(webSearchEngineRaw) }.getOrDefault(WebSearchEngine.GOOGLE_GROUNDING)
            }
            val hasGoogleStudioProvider = remember(uiState.providers) {
                uiState.providers.any {
                    it.type == dev.onlychat.app.data.model.ProviderType.GOOGLE_AI_STUDIO.name && it.apiKey.isNotBlank()
                }
            }
            ChatContextSettingsScreen(
                enterToSend = enterToSend,
                autoScrollStreaming = autoScrollStreaming,
                streamingAnimStyle = streamingAnimStyle,
                streamingIndicatorSkin = streamingIndicatorSkin,
                postStreamScrollMode = postStreamScrollMode,
                autoTitleEnabled = autoTitleEnabled,
                contextTurnLimit = contextTurnLimit,
                contextTokenLimit = contextTokenLimit,
                cacheFriendlyTrimming = cacheFriendlyTrimming,
                compactPrompt = compactPrompt,
                webSearchEngine = webSearchEngine,
                webSearchBaseUrl = webSearchBaseUrl,
                webSearchApiKey = webSearchApiKey,
                webSearchGoogleCx = webSearchGoogleCx,
                hasGoogleStudioProvider = hasGoogleStudioProvider,
                webSearchMaxResults = webSearchMaxResults,
                webSearchRewriteQuery = webSearchRewriteQuery,
                researchMaxRounds = researchMaxRounds,
                researchFetchPages = researchFetchPages,
                researchUseAuxPlanner = researchUseAuxPlanner,
                remoteMcpUrl = remoteMcpUrl,
                remoteMcpAuthHeader = remoteMcpAuthHeader,
                remoteMcpToolName = remoteMcpToolName,
                focusKey = entry.arguments?.getString("focus"),
                onEnterToSendChange = uiPrefs::setEnterToSend,
                onAutoScrollChange = uiPrefs::setAutoScrollStreaming,
                onStreamingAnimStyleChange = uiPrefs::setStreamingAnimStyle,
                onStreamingIndicatorSkinChange = uiPrefs::setStreamingIndicatorSkin,
                onPostStreamScrollModeChange = uiPrefs::setPostStreamScrollMode,
                onAutoTitleEnabledChange = uiPrefs::setAutoTitleEnabled,
                onContextTurnLimitChange = uiPrefs::setContextTurnLimit,
                onContextTokenLimitChange = uiPrefs::setContextTokenLimit,
                onCacheFriendlyTrimmingChange = uiPrefs::setCacheFriendlyTrimming,
                onCompactPromptChange = uiPrefs::setCompactPrompt,
                onWebSearchEngineChange = { eng -> uiPrefs.setWebSearchEngine(eng.name) },
                onWebSearchBaseUrlChange = uiPrefs::setWebSearchBaseUrl,
                onWebSearchApiKeyChange = uiPrefs::setWebSearchApiKey,
                onWebSearchGoogleCxChange = uiPrefs::setWebSearchGoogleCx,
                onWebSearchMaxResultsChange = uiPrefs::setWebSearchMaxResults,
                onWebSearchRewriteQueryChange = uiPrefs::setWebSearchRewriteQuery,
                onResearchMaxRoundsChange = uiPrefs::setResearchMaxRounds,
                onResearchFetchPagesChange = uiPrefs::setResearchFetchPages,
                onResearchUseAuxPlannerChange = uiPrefs::setResearchUseAuxPlanner,
                onRemoteMcpUrlChange = uiPrefs::setRemoteMcpUrl,
                onRemoteMcpAuthHeaderChange = uiPrefs::setRemoteMcpAuthHeader,
                onRemoteMcpToolNameChange = uiPrefs::setRemoteMcpToolName,
                onTestWebSearch = viewModel::testWebSearch,
                onTestRemoteMcp = viewModel::testRemoteMcp,
                onBack = { navController.popBackStack() }
            )
        }

        // ---- 5. 信息与调试显示 ----
        composable(
            route = "${SettingsRoutes.DISPLAY_DEBUG}?focus={focus}",
            arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })
        ) { entry ->
            val showUsageBar by uiPrefs.showUsageBar.collectAsStateWithLifecycle()
            val showDetailedMetrics by uiPrefs.showDetailedMetrics.collectAsStateWithLifecycle()
            DisplayDebugSettingsScreen(
                showUsageBar = showUsageBar,
                showDetailedMetrics = showDetailedMetrics,
                focusKey = entry.arguments?.getString("focus"),
                onShowUsageBarChange = uiPrefs::setShowUsageBar,
                onShowDetailedMetricsChange = uiPrefs::setShowDetailedMetrics,
                onBack = { navController.popBackStack() }
            )
        }

        // ---- 6. 数据与搜索索引 ----
        composable(
            route = "${SettingsRoutes.DATA_INDEX}?focus={focus}",
            arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })
        ) { entry ->
            val searchIndexState by viewModel.searchIndexState.collectAsStateWithLifecycle()
            val uiFontId by uiPrefs.uiFontId.collectAsStateWithLifecycle()
            val codeFontId by uiPrefs.codeFontId.collectAsStateWithLifecycle()
            val coroutineScope = rememberCoroutineScope()
            val maintenanceState by (maintenanceCoordinator?.state
                ?: remember { kotlinx.coroutines.flow.MutableStateFlow<dev.onlychat.app.data.db.MaintenanceState>(dev.onlychat.app.data.db.MaintenanceState.Idle) }
            ).collectAsStateWithLifecycle()
            DataIndexSettingsScreen(
                searchIndexState = searchIndexState,
                maintenanceState = maintenanceState,
                activeUiFontId = uiFontId,
                activeCodeFontId = codeFontId,
                focusKey = entry.arguments?.getString("focus"),
                onRebuildSearchIndex = viewModel::rebuildSearchIndex,
                onRunVacuumMaintenance = { onDone ->
                    val coord = maintenanceCoordinator
                    if (coord == null) {
                        onDone(Result.success(false))
                    } else {
                        coroutineScope.launch {
                            onDone(coord.runPendingMaintenanceIfNeeded(force = true))
                        }
                    }
                },
                onOpenImport = { navController.navigate(SettingsRoutes.IMPORT) },
                onBack = { navController.popBackStack() }
            )
        }

        // ---- 6b. 远端同步 ----
        composable(
            route = "${SettingsRoutes.REMOTE_SYNC}?focus={focus}",
            arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })
        ) { entry ->
            RemoteSyncScreen(
                focusKey = entry.arguments?.getString("focus"),
                onBack = { navController.popBackStack() }
            )
        }

        // ---- 6c. 使用统计 ----
        composable(
            route = "${SettingsRoutes.USAGE_STATS}?focus={focus}",
            arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })
        ) {
            UsageStatsScreen(onBack = { navController.popBackStack() })
        }

        // ---- 7. 关于与许可 ----
        composable(
            route = "${SettingsRoutes.ABOUT}?focus={focus}",
            arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })
        ) { entry ->
            AboutSettingsScreen(
                focusKey = entry.arguments?.getString("focus"),
                onBack = { navController.popBackStack() }
            )
        }

        composable(SettingsRoutes.PROVIDERS) {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            ProvidersScreen(
                providers = uiState.providers,
                models = uiState.models,
                onOpenProvider = { id -> navController.navigate("provider/$id") },
                onAddProvider = { navController.navigate("provider/new") },
                onBack = { navController.popBackStack() }
            )
        }
        composable(SettingsRoutes.IMPORT) {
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
