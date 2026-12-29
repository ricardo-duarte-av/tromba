package pt.aguiarvieira.tromba

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koin.androidx.viewmodel.ext.android.viewModel
import pt.aguiarvieira.tromba.core.designsystem.theme.TrombaTheme
import pt.aguiarvieira.tromba.core.model.sharedLink
import pt.aguiarvieira.tromba.feature.auth.LoginViewModel
import pt.aguiarvieira.tromba.feature.notifications.NotificationTarget
import pt.aguiarvieira.tromba.ui.TrombaApp

class MainActivity : ComponentActivity() {
    private val login by viewModel<LoginViewModel>()
    private var tapped by mutableStateOf<NotificationTarget?>(null)
    private var opened by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // A recreated activity gets its old intent again, which has been handled by then.
        if (savedInstanceState == null) handle(intent)
        setContent {
            TrombaTheme {
                TrombaApp(
                    login,
                    tapped,
                    onNotificationOpened = { tapped = null },
                    opened = opened,
                    onLinkOpened = { opened = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        NotificationTarget.from(intent)?.let { tapped = it }
        when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString?.let { link ->
                if (!login.onLink(link) && link.startsWith("https://")) opened = link
            }

            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)?.let(::sharedLink)?.let { opened = it }
        }
    }
}
