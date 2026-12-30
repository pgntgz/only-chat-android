package dev.onlychat.app.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.onlychat.app.ui.common.RoleAvatarStorage
import dev.onlychat.app.ui.theme.M3EColorEngine
import dev.onlychat.app.ui.theme.resolveDarkTheme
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
import dev.onlychat.app.ui.settings.SearchResearchSettingsScreen
import dev.onlychat.app.ui.settings.SettingsRoutes
import dev.onlychat.app.ui.settings.SettingsScreen
import dev.onlychat.app.ui.settings.StyleTypographySettingsScreen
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
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val uiFontId by uiPrefs.uiFontId.collectAsStateWithLifecycle()
            val uiFontLabel by uiPrefs.uiFontLabel.collectAsStateWithLifecycle()
            val codeFontId by uiPrefs.codeFontId.collectAsStateWithLifecycle()
            val themeMode by uiPrefs.themeMode.collectAsStateWithLifecycle()
            val colorPreset by uiPrefs.colorPreset.collectAsStateWithLifecycle()
            val customSeedArgb by uiPrefs.customSeedArgb.collectAsStateWithLifecycle()
            val hasBackStack = navController.previousBackStackEntry != null
            FontOnboardingScreen(
                uiFontId = uiFontId,
                uiFontLabel = uiFontLabel,
                codeFontId = codeFontId,
                canNavigateBack = hasBackStack,
                providers = uiState.providers,
                themeMode = themeMode,
                colorPreset = colorPreset,
                customSeedArgb = customSeedArgb,
                onSaveProvider = viewModel::saveProvider,
                onOpenImport = { navController.navigate(SettingsRoutes.IMPORT) },
                onThemeModeChange = uiPrefs::setThemeMode,
                onColorPresetChange = uiPrefs::setColorPreset,
                onCustomSeedArgbChange = uiPrefs::setCustomSeedArgb,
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
            val homeShortcuts by uiPrefs.homeShortcuts.collectAsStateWithLifecycle()
            val homeShortcutLayout by uiPrefs.homeShortcutLayout.collectAsStateWithLifecycle()
            val homeShortcutShapeMap by uiPrefs.homeShortcutShapeMap.collectAsStateWithLifecycle()
            val auxModelName = uiState.models.firstOrNull { it.id == auxModelId }?.displayName
            HomeScreen(
                assistants = uiState.assistants,
                activeAssistant = uiState.activeAssistant,
                providers = uiState.providers,
                models = uiState.models,
                recentSummaries = uiState.summaries,
                colorPreset = colorPreset,
                auxModelName = auxModelName,
                enabledShortcuts = homeShortcuts,
                shortcutLayout = homeShortcutLayout,
                shortcutShapeMap = homeShortcutShapeMap,
                onCycleShortcutShape = { id -> uiPrefs.cycleShortcutShape(id) },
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
                onOpenSettings = { navController.navigate(SettingsRoutes.HUB) },
                onOpenRemoteSync = { navController.navigate(SettingsRoutes.REMOTE_SYNC) },
                onOpenBackupData = { navController.navigate(SettingsRoutes.DATA_INDEX) },
                onOpenSearchSettings = { navController.navigate(SettingsRoutes.SEARCH_RESEARCH) },
                onOpenFontSettings = {
                    navController.navigate(SettingsRoutes.withFocus(SettingsRoutes.STYLE_TYPOGRAPHY, "fonts"))
                }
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
            val assistantDynamicColor by uiPrefs.assistantDynamicColor.collectAsStateWithLifecycle()
            val themeMode by uiPrefs.themeMode.collectAsStateWithLifecycle()
            val paletteStyle by uiPrefs.paletteStyle.collectAsStateWithLifecycle()
            val contrastLevel by uiPrefs.contrastLevel.collectAsStateWithLifecycle()
            val pureBlack by uiPrefs.pureBlack.collectAsStateWithLifecycle()
            val appWebSearchMode = remember(webSearchModeRaw) {
                runCatching { WebSearchMode.valueOf(webSearchModeRaw) }.getOrDefault(WebSearchMode.OFF)
            }
            val appWebSearchEngine = remember(webSearchEngineRaw) {
                runCatching { WebSearchEngine.valueOf(webSearchEngineRaw) }.getOrDefault(WebSearchEngine.GOOGLE_GROUNDING)
            }
            val activeAst = uiState.activeAssistant
            val roleSeedColor by produceState<Color?>(
                initialValue = null,
                assistantDynamicColor,
                activeAst?.id,
                activeAst?.avatarPath,
                activeAst?.name
            ) {
                value = if (assistantDynamicColor && activeAst != null) {
                    RoleAvatarStorage.extractOrGetSeedColor(activeAst.avatarPath, activeAst.name.ifBlank { activeAst.id })
                } else {
                    null
                }
            }
            val isDarkChat = resolveDarkTheme(themeMode)
            val baseChatScheme = MaterialTheme.colorScheme
            val roleColorScheme = remember(roleSeedColor, isDarkChat, paletteStyle, contrastLevel, pureBlack, baseChatScheme) {
                roleSeedColor?.let { seed ->
                    M3EColorEngine.buildColorScheme(
                        seedColor = seed,
                        isDark = isDarkChat,
                        style = paletteStyle,
                        contrast = contrastLevel,
                        pureBlack = pureBlack
                    )
                } ?: baseChatScheme
            }
            MaterialExpressiveTheme(
                colorScheme = roleColorScheme,
                motionScheme = MaterialTheme.motionScheme,
                typography = MaterialTheme.typography,
                shapes = MaterialTheme.shapes
            ) {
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
                    navController.navigate(SettingsRoutes.withFocus(SettingsRoutes.SEARCH_RESEARCH, "web_search_config"))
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
                avatarShapeOverride = null,
                onAvatarShapeChange = uiPrefs::setAssistantShapeOverride,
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
            val shapeOverrides by uiPrefs.assistantShapeOverrides.collectAsStateWithLifecycle()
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
                avatarShapeOverride = assistantId?.let { shapeOverrides[it] },
                onAvatarShapeChange = uiPrefs::setAssistantShapeOverride,
                onToggleModelFavorite = viewModel::toggleModelFavorite,
                onGenerateDescription = viewModel::generateAssistantDescription,
                onSaveAssistant = viewModel::saveAssistant,
                onDeleteAssistant = viewModel::deleteAssistant,
                onSaveNewModule = viewModel::savePromptModule,
                onBack = { navController.popBackStack() }
            )
        }

        // ---- Settings Hub ----
        composable(SettingsRoutes.HUB) {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val themeMode by uiPrefs.themeMode.collectAsStateWithLifecycle()
            val colorPreset by uiPrefs.colorPreset.collectAsStateWithLifecycle()
            val paletteStyle by uiPrefs.paletteStyle.collectAsStateWithLifecycle()
            val chatBackgroundStyle by uiPrefs.chatBackgroundStyle.collectAsStateWithLifecycle()
            val uiFontLabel by uiPrefs.uiFontLabel.collectAsStateWithLifecycle()
            val panguSpacingEnabled by uiPrefs.panguSpacingEnabled.collectAsStateWithLifecycle()
            val settingsIconStyle by uiPrefs.settingsIconStyle.collectAsStateWithLifecycle()
            val settingsUnifiedShape by uiPrefs.settingsUnifiedShape.collectAsStateWithLifecycle()
            val webSearchEngineRaw by uiPrefs.webSearchEngine.collectAsStateWithLifecycle()
            val webSearchEngine = remember(webSearchEngineRaw) {
                runCatching { WebSearchEngine.valueOf(webSearchEngineRaw) }.getOrDefault(WebSearchEngine.GOOGLE_GROUNDING)
            }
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
                paletteStyle = paletteStyle,
                chatBackgroundStyle = chatBackgroundStyle,
                uiFontLabel = uiFontLabel,
                panguSpacingEnabled = panguSpacingEnabled,
                settingsIconStyle = settingsIconStyle,
                settingsUnifiedShape = settingsUnifiedShape,
                webSearchEngine = webSearchEngine,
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

        // ---- 2. 联网与深度研究 ----
        composable(
            route = "${SettingsRoutes.SEARCH_RESEARCH}?focus={focus}",
            arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })
        ) { entry ->
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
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
            SearchResearchSettingsScreen(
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

        // ---- 3. 主题与色彩 ----
        composable(
            route = "${SettingsRoutes.APPEARANCE}?focus={focus}",
            arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })
        ) { entry ->
            val themeMode by uiPrefs.themeMode.collectAsStateWithLifecycle()
            val colorPreset by uiPrefs.colorPreset.collectAsStateWithLifecycle()
            val pureBlack by uiPrefs.pureBlack.collectAsStateWithLifecycle()
            val paletteStyle by uiPrefs.paletteStyle.collectAsStateWithLifecycle()
            val contrastLevel by uiPrefs.contrastLevel.collectAsStateWithLifecycle()
            val customSeedArgb by uiPrefs.customSeedArgb.collectAsStateWithLifecycle()
            val defaultAvatarShape by uiPrefs.defaultAvatarShape.collectAsStateWithLifecycle()
            val assistantDynamicColor by uiPrefs.assistantDynamicColor.collectAsStateWithLifecycle()
            val chatBackgroundStyle by uiPrefs.chatBackgroundStyle.collectAsStateWithLifecycle()
            val chatBackgroundImagePath by uiPrefs.chatBackgroundImagePath.collectAsStateWithLifecycle()
            val chatBackgroundDim by uiPrefs.chatBackgroundDim.collectAsStateWithLifecycle()
            val chatBackgroundBlur by uiPrefs.chatBackgroundBlur.collectAsStateWithLifecycle()
            AppearanceSettingsScreen(
                themeMode = themeMode,
                colorPreset = colorPreset,
                pureBlack = pureBlack,
                paletteStyle = paletteStyle,
                contrastLevel = contrastLevel,
                customSeedArgb = customSeedArgb,
                defaultAvatarShape = defaultAvatarShape,
                assistantDynamicColor = assistantDynamicColor,
                chatBackgroundStyle = chatBackgroundStyle,
                chatBackgroundImagePath = chatBackgroundImagePath,
                chatBackgroundDim = chatBackgroundDim,
                chatBackgroundBlur = chatBackgroundBlur,
                focusKey = entry.arguments?.getString("focus"),
                onThemeModeChange = uiPrefs::setThemeMode,
                onColorPresetChange = uiPrefs::setColorPreset,
                onPureBlackChange = uiPrefs::setPureBlack,
                onPaletteStyleChange = uiPrefs::setPaletteStyle,
                onContrastLevelChange = uiPrefs::setContrastLevel,
                onCustomSeedArgbChange = uiPrefs::setCustomSeedArgb,
                onAssistantDynamicColorChange = uiPrefs::setAssistantDynamicColor,
                onChatBackgroundStyleChange = uiPrefs::setChatBackgroundStyle,
                onChatBackgroundImageChange = uiPrefs::setChatBackgroundImagePath,
                onChatBackgroundDimChange = uiPrefs::setChatBackgroundDim,
                onChatBackgroundBlurChange = uiPrefs::setChatBackgroundBlur,
                onBack = { navController.popBackStack() }
            )
        }

        // ---- 3b. 形状、图标与排版 ----
        composable(
            route = "${SettingsRoutes.STYLE_TYPOGRAPHY}?focus={focus}",
            arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })
        ) { entry ->
            val settingsIconStyle by uiPrefs.settingsIconStyle.collectAsStateWithLifecycle()
            val settingsUnifiedShape by uiPrefs.settingsUnifiedShape.collectAsStateWithLifecycle()
            val homeShortcuts by uiPrefs.homeShortcuts.collectAsStateWithLifecycle()
            val homeShortcutLayout by uiPrefs.homeShortcutLayout.collectAsStateWithLifecycle()
            val homeShortcutShapeMap by uiPrefs.homeShortcutShapeMap.collectAsStateWithLifecycle()
            val defaultAvatarShape by uiPrefs.defaultAvatarShape.collectAsStateWithLifecycle()
            val uiShapeStyle by uiPrefs.uiShapeStyle.collectAsStateWithLifecycle()
            val expressiveMotion by uiPrefs.expressiveMotion.collectAsStateWithLifecycle()
            val hapticsEnabled by uiPrefs.haptics.collectAsStateWithLifecycle()
            val uiFontId by uiPrefs.uiFontId.collectAsStateWithLifecycle()
            val uiFontLabel by uiPrefs.uiFontLabel.collectAsStateWithLifecycle()
            val codeFontId by uiPrefs.codeFontId.collectAsStateWithLifecycle()
            val codeFontLabel by uiPrefs.codeFontLabel.collectAsStateWithLifecycle()
            val fontScale by uiPrefs.fontScale.collectAsStateWithLifecycle()
            val panguSpacingEnabled by uiPrefs.panguSpacingEnabled.collectAsStateWithLifecycle()
            val punctCompressionEnabled by uiPrefs.punctuationCompressionEnabled.collectAsStateWithLifecycle()
            val codeLigaturesEnabled by uiPrefs.codeLigaturesEnabled.collectAsStateWithLifecycle()
            StyleTypographySettingsScreen(
                settingsIconStyle = settingsIconStyle,
                settingsUnifiedShape = settingsUnifiedShape,
                homeShortcuts = homeShortcuts,
                homeShortcutLayout = homeShortcutLayout,
                homeShortcutShapeMap = homeShortcutShapeMap,
                defaultAvatarShape = defaultAvatarShape,
                uiShapeStyle = uiShapeStyle,
                expressiveMotion = expressiveMotion,
                hapticsEnabled = hapticsEnabled,
                uiFontId = uiFontId,
                uiFontLabel = uiFontLabel,
                codeFontId = codeFontId,
                codeFontLabel = codeFontLabel,
                fontScale = fontScale,
                panguSpacingEnabled = panguSpacingEnabled,
                punctuationCompressionEnabled = punctCompressionEnabled,
                codeLigaturesEnabled = codeLigaturesEnabled,
                focusKey = entry.arguments?.getString("focus"),
                onSettingsIconStyleChange = uiPrefs::setSettingsIconStyle,
                onSettingsUnifiedShapeChange = uiPrefs::setSettingsUnifiedShape,
                onHomeShortcutsChange = uiPrefs::setHomeShortcuts,
                onHomeShortcutLayoutChange = uiPrefs::setHomeShortcutLayout,
                onHomeShortcutShapeChange = uiPrefs::setShortcutShape,
                onDefaultAvatarShapeChange = uiPrefs::setDefaultAvatarShape,
                onUiShapeStyleChange = uiPrefs::setUiShapeStyle,
                onExpressiveMotionChange = uiPrefs::setExpressiveMotion,
                onHapticsChange = uiPrefs::setHaptics,
                onUiFontChange = uiPrefs::setUiFont,
                onCodeFontChange = uiPrefs::setCodeFont,
                onFontScaleChange = uiPrefs::setFontScale,
                onPanguSpacingChange = uiPrefs::setPanguSpacingEnabled,
                onPunctuationCompressionChange = uiPrefs::setPunctuationCompressionEnabled,
                onCodeLigaturesChange = uiPrefs::setCodeLigaturesEnabled,
                onOpenFontOnboarding = { navController.navigate(SettingsRoutes.FONT_ONBOARDING) },
                onBack = { navController.popBackStack() }
            )
        }

        // ---- 4. 对话、流式与显示 ----
        composable(
            route = "${SettingsRoutes.CHAT_CONTEXT}?focus={focus}",
            arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })
        ) { entry ->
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
            val showUsageBar by uiPrefs.showUsageBar.collectAsStateWithLifecycle()
            val showDetailedMetrics by uiPrefs.showDetailedMetrics.collectAsStateWithLifecycle()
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
                showUsageBar = showUsageBar,
                showDetailedMetrics = showDetailedMetrics,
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
                onShowUsageBarChange = uiPrefs::setShowUsageBar,
                onShowDetailedMetricsChange = uiPrefs::setShowDetailedMetrics,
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
