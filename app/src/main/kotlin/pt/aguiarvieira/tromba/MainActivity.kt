package pt.aguiarvieira.tromba

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import org.koin.androidx.viewmodel.ext.android.viewModel
import pt.aguiarvieira.tromba.core.designsystem.theme.TrombaTheme
import pt.aguiarvieira.tromba.feature.auth.LoginViewModel
import pt.aguiarvieira.tromba.ui.TrombaApp

class MainActivity : ComponentActivity() {
    private val login by viewModel<LoginViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // A recreated activity gets its old intent again, which has been handled by then.
        if (savedInstanceState == null) handleLink(intent)
        setContent {
            TrombaTheme {
                TrombaApp(login)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLink(intent)
    }

    private fun handleLink(intent: Intent) {
        if (intent.action == Intent.ACTION_VIEW) intent.dataString?.let(login::onLink)
    }
}
