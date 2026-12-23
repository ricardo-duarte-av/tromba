package pt.aguiarvieira.tromba.core.ui

import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.delay

private val LocalNow = compositionLocalOf<Instant> { Clock.System.now() }

/** Keeps every relative time below it current, with a single timer. */
@Composable
fun ProvideNow(content: @Composable () -> Unit) {
    val now by produceState(Clock.System.now()) {
        while (true) {
            delay(1.minutes)
            value = Clock.System.now()
        }
    }
    CompositionLocalProvider(LocalNow provides now, content = content)
}

/** For example "5 min. ago" or "in 2 days", in the reader's language. */
@Composable
@ReadOnlyComposable
internal fun Instant.relative(): String = DateUtils.getRelativeTimeSpanString(
    toEpochMilliseconds(),
    LocalNow.current.toEpochMilliseconds(),
    DateUtils.MINUTE_IN_MILLIS,
    DateUtils.FORMAT_ABBREV_RELATIVE
).toString()
