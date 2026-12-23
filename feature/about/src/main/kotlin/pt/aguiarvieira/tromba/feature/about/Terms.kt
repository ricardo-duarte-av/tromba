package pt.aguiarvieira.tromba.feature.about

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

/** Whether the reader has agreed to the terms of use. Google Play requires that before anyone posts. */
class Terms internal constructor(context: Context) {
    private val preferences = context.getSharedPreferences("terms", Context.MODE_PRIVATE)
    private val mutableAccepted = MutableStateFlow(preferences.getInt(ACCEPTED, 0) >= VERSION)
    val accepted: StateFlow<Boolean> = mutableAccepted.asStateFlow()

    fun accept() {
        preferences.edit { putInt(ACCEPTED, VERSION) }
        mutableAccepted.value = true
    }

    private companion object {
        const val ACCEPTED = "accepted"

        /** Raise it when `docs/terms.md` changes in a way people have to agree to again. */
        const val VERSION = 1
    }
}

val aboutModule = module {
    single { Terms(androidContext()) }
}

private const val REPOSITORY = "https://github.com/ricardo-duarte-av/tromba"

/** Built by GitHub Pages from `docs/`. */
private const val SITE = "https://ricardo-duarte-av.github.io/tromba"

internal object Links {
    const val PRIVACY = "$SITE/privacy.html"
    const val TERMS = "$SITE/terms.html"
    const val CHILD_SAFETY = "$SITE/child-safety.html"
    const val SOURCE = REPOSITORY
    const val PROBLEM = "$REPOSITORY/issues"
}
