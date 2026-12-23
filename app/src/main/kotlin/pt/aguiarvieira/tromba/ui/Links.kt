package pt.aguiarvieira.tromba.ui

import android.content.ActivityNotFoundException
import android.content.Context
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.ui.platform.UriHandler
import androidx.core.net.toUri
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.ui.hashtagFromLink
import pt.aguiarvieira.tromba.core.ui.profileIdFromLink

/** Opens a page in the reader's browser, on top of the app. */
internal fun Context.openWebPage(url: String) {
    try {
        CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(this, url.toUri())
    } catch (_: ActivityNotFoundException) {
        // No browser is installed, so there is nothing that could show it.
    }
}

/** Opens people and hashtags inside the app and everything else in the browser. */
internal class PostUriHandler(
    private val context: Context,
    private val openProfile: (ProfileId) -> Unit,
    private val openHashtag: (String) -> Unit
) : UriHandler {
    override fun openUri(uri: String) {
        val profile = profileIdFromLink(uri)
        val hashtag = hashtagFromLink(uri)
        when {
            profile != null -> openProfile(profile)
            hashtag != null -> openHashtag(hashtag)
            else -> context.openWebPage(uri)
        }
    }
}
