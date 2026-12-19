package dev.onlychat.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.onlychat.app.ui.OnlyChatApp
import dev.onlychat.app.ui.chat.ChatViewModel
import dev.onlychat.app.ui.theme.OnlyChatTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as OnlyChatApplication
        setContent {
            OnlyChatTheme {
                val vm: ChatViewModel = viewModel(
                    factory = ChatViewModel.Factory(app.repository, app.llmClient)
                )
                OnlyChatApp(viewModel = vm)
            }
        }
    }
}
