package dev.onlychat.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.onlychat.app.data.db.MaintenanceState
import dev.onlychat.app.data.prefs.FontManager
import dev.onlychat.app.data.prefs.FontTrack
import dev.onlychat.app.service.SyncAutoScheduler
import dev.onlychat.app.ui.OnlyChatApp
import dev.onlychat.app.ui.chat.ChatViewModel
import dev.onlychat.app.ui.common.LocalHapticsEnabled
import dev.onlychat.app.ui.theme.OnlyChatTheme
import dev.onlychat.app.ui.theme.TypographyOptions
import dev.onlychat.app.ui.theme.resolveDarkTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as OnlyChatApplication
        setContent {
            val themeMode by app.uiPrefs.themeMode.collectAsStateWithLifecycle()
            val colorPreset by app.uiPrefs.colorPreset.collectAsStateWithLifecycle()
            val pureBlack by app.uiPrefs.pureBlack.collectAsStateWithLifecycle()
            val paletteStyle by app.uiPrefs.paletteStyle.collectAsStateWithLifecycle()
            val contrastLevel by app.uiPrefs.contrastLevel.collectAsStateWithLifecycle()
            val customSeedArgb by app.uiPrefs.customSeedArgb.collectAsStateWithLifecycle()
            val defaultAvatarShape by app.uiPrefs.defaultAvatarShape.collectAsStateWithLifecycle()
            val assistantShapeOverrides by app.uiPrefs.assistantShapeOverrides.collectAsStateWithLifecycle()
            val uiShapeStyle by app.uiPrefs.uiShapeStyle.collectAsStateWithLifecycle()
            val expressiveMotion by app.uiPrefs.expressiveMotion.collectAsStateWithLifecycle()
            val hapticsEnabled by app.uiPrefs.haptics.collectAsStateWithLifecycle()
            val fontScale by app.uiPrefs.fontScale.collectAsStateWithLifecycle()
            val uiFontId by app.uiPrefs.uiFontId.collectAsStateWithLifecycle()
            val codeFontId by app.uiPrefs.codeFontId.collectAsStateWithLifecycle()
            val panguSpacing by app.uiPrefs.panguSpacingEnabled.collectAsStateWithLifecycle()
            val punctCompression by app.uiPrefs.punctuationCompressionEnabled.collectAsStateWithLifecycle()
            val codeLigatures by app.uiPrefs.codeLigaturesEnabled.collectAsStateWithLifecycle()

            val context = LocalContext.current
            val uiFontFamily = remember(uiFontId) {
                FontManager.loadFontFamilyForId(context, uiFontId, FontTrack.UI)
            }
            val codeFontFamily = remember(codeFontId) {
                FontManager.loadFontFamilyForId(context, codeFontId, FontTrack.CODE)
            }
            val typographyOptions = remember(panguSpacing, punctCompression, codeLigatures) {
                TypographyOptions(
                    panguSpacing = panguSpacing,
                    punctuationCompression = punctCompression,
                    codeLigatures = codeLigatures
                )
            }
            val darkTheme = resolveDarkTheme(themeMode)
            val baseDensity = LocalDensity.current

            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        Color.TRANSPARENT,
                        Color.TRANSPARENT,
                        detectDarkMode = { darkTheme }
                    ),
                    navigationBarStyle = SystemBarStyle.auto(
                        Color.TRANSPARENT,
                        Color.TRANSPARENT,
                        detectDarkMode = { darkTheme }
                    )
                )
                onDispose {}
            }

            CompositionLocalProvider(
                LocalHapticsEnabled provides hapticsEnabled,
                LocalDensity provides Density(
                    density = baseDensity.density,
                    fontScale = baseDensity.fontScale * fontScale
                )
            ) {
                OnlyChatTheme(
                    themeMode = themeMode,
                    colorPreset = colorPreset,
                    pureBlack = pureBlack,
                    paletteStyle = paletteStyle,
                    contrastLevel = contrastLevel,
                    customSeedArgb = customSeedArgb,
                    defaultAvatarShape = defaultAvatarShape,
                    assistantShapeOverrides = assistantShapeOverrides,
                    uiShapeStyle = uiShapeStyle,
                    expressiveMotion = expressiveMotion,
                    fontFamily = uiFontFamily,
                    codeFontFamily = codeFontFamily,
                    typographyOptions = typographyOptions
                ) {
                    val vm: ChatViewModel = viewModel(
                        factory = ChatViewModel.Factory(
                            repository = app.repository,
                            llmClient = app.llmClient,
                            uiPrefs = app.uiPrefs,
                            appContext = app,
                            appScope = app.appScope
                        )
                    )
                    val maintenanceState by app.maintenanceCoordinator.state.collectAsStateWithLifecycle()
                    LaunchedEffect(Unit) {
                        app.maintenanceCoordinator.runPendingMaintenanceIfNeeded()
                    }
                    Box(modifier = Modifier.fillMaxSize()) {
                        OnlyChatApp(
                            viewModel = vm,
                            uiPrefs = app.uiPrefs,
                            maintenanceCoordinator = app.maintenanceCoordinator
                        )
                        val activeMaintenance = maintenanceState
                        if (activeMaintenance is MaintenanceState.Running) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(ComposeColor.Black.copy(alpha = 0.36f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    tonalElevation = 6.dp,
                                    shadowElevation = 8.dp,
                                    modifier = Modifier
                                        .padding(horizontal = 32.dp)
                                        .widthIn(max = 320.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(32.dp))
                                        Text(
                                            text = activeMaintenance.message,
                                            style = MaterialTheme.typography.bodyMedium,
                                            textAlign = TextAlign.Center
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

    override fun onStop() {
        super.onStop()
        SyncAutoScheduler.scheduleDebouncedSync(this)
    }
}
