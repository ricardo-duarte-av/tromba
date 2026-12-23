package pt.aguiarvieira.tromba.core.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier

/** What a picture needs to fly between screens. */
class SharedMediaScope(val transition: SharedTransitionScope, val visibility: AnimatedVisibilityScope)

/** Null where nothing is animated, such as in previews and tests. */
val LocalSharedMediaScope = compositionLocalOf<SharedMediaScope?> { null }

/** Moves a picture between two screens that use the same [key]. */
@Composable
fun Modifier.sharedMedia(key: String): Modifier {
    val scope = LocalSharedMediaScope.current ?: return this
    return with(scope.transition) {
        sharedElement(rememberSharedContentState(key), scope.visibility)
    }
}
