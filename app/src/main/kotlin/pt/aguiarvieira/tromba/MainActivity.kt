package pt.aguiarvieira.tromba

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import pt.aguiarvieira.tromba.core.designsystem.theme.TrombaTheme
import pt.aguiarvieira.tromba.ui.TrombaApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            TrombaTheme {
                TrombaApp()
            }
        }
    }
}
