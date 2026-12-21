package dev.onlychat.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.onlychat.app.data.prefs.FontManager
import dev.onlychat.app.data.prefs.FontTrack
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
                    OnlyChatApp(
                        viewModel = vm,
                        uiPrefs = app.uiPrefs
                    )
                }
            }
        }
    }
}
