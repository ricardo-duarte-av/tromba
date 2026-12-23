package pt.aguiarvieira.tromba.core.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier

/**
 * What a picture needs to fly between screens.
 *
 * @property screen sets the pictures of one screen apart. Two panes can show the same post, and two visible pictures with
 * the same key would never come to rest.
 */
class SharedMediaScope(
    val transition: SharedTransitionScope,
    val visibility: AnimatedVisibilityScope,
    val screen: String
)

/** Null where nothing is animated, such as in previews and tests. */
val LocalSharedMediaScope = compositionLocalOf<SharedMediaScope?> { null }

/** A key for [sharedMedia] that no other screen uses. @param name unique on this screen. */
@Composable
fun sharedMediaKey(name: String): String = "media:${LocalSharedMediaScope.current?.screen}:$name"

/** Moves a picture between two screens that use the same [key]. */
@Composable
fun Modifier.sharedMedia(key: String): Modifier {
    val scope = LocalSharedMediaScope.current ?: return this
    return with(scope.transition) {
        sharedElement(rememberSharedContentState(key), scope.visibility)
    }
}
