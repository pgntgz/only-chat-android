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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.onlychat.app.ui.OnlyChatApp
import dev.onlychat.app.ui.chat.ChatViewModel
import dev.onlychat.app.ui.common.LocalHapticsEnabled
import dev.onlychat.app.ui.theme.OnlyChatTheme
import dev.onlychat.app.ui.theme.resolveDarkTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as OnlyChatApplication
        setContent {
            val themeMode by app.uiPrefs.themeMode.collectAsStateWithLifecycle()
            val dynamicColor by app.uiPrefs.dynamicColor.collectAsStateWithLifecycle()
            val pureBlack by app.uiPrefs.pureBlack.collectAsStateWithLifecycle()
            val hapticsEnabled by app.uiPrefs.haptics.collectAsStateWithLifecycle()
            val fontScale by app.uiPrefs.fontScale.collectAsStateWithLifecycle()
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
                    dynamicColor = dynamicColor,
                    pureBlack = pureBlack
                ) {
                    val vm: ChatViewModel = viewModel(
                        factory = ChatViewModel.Factory(app.repository, app.llmClient, app.uiPrefs)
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
