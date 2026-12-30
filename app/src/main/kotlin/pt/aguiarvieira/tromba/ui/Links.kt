package pt.aguiarvieira.tromba.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.core.net.toUri
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import pt.aguiarvieira.tromba.R
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.model.LinkTarget
import pt.aguiarvieira.tromba.core.model.looksLikeFediverseLink
import pt.aguiarvieira.tromba.core.ui.hashtagFromLink
import pt.aguiarvieira.tromba.core.ui.pageFromBrowserLink
import pt.aguiarvieira.tromba.core.ui.profileIdFromLink
import pt.aguiarvieira.tromba.navigation.Destination
import pt.aguiarvieira.tromba.navigation.Navigator

/**
 * Opens a page in the reader's browser, on top of the app or as an app of its own. Always a browser: some addresses
 * would otherwise come back to the app itself.
 */
internal fun Context.openWebPage(url: String, target: LinkTarget = LinkTarget.InApp) {
    val tab = CustomTabsIntent.Builder().setShowTitle(true).build()
    val intent = when (target) {
        LinkTarget.InApp -> tab.intent
        LinkTarget.Browser -> Intent(Intent.ACTION_VIEW).addCategory(Intent.CATEGORY_BROWSABLE)
    }
    val browser = CustomTabsClient.getPackageName(this, emptyList())
    if (browser != null) {
        intent.setPackage(browser)
    } else {
        intent.selector = Intent(Intent.ACTION_VIEW, "https://".toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
    }
    try {
        when (target) {
            LinkTarget.InApp -> tab.launchUrl(this, url.toUri())
            LinkTarget.Browser -> startActivity(intent.setData(url.toUri()))
        }
    } catch (_: ActivityNotFoundException) {
        // No browser is installed, so there is nothing that could show it.
    }
}

/**
 * Opens people, hashtags and posts inside the app, and everything else in the browser. The reader's own server looks up
 * links to other servers, so the app never contacts those itself.
 */
@Stable
internal class PostUriHandler(
    private val context: Context,
    private val scope: CoroutineScope,
    private val session: Session,
    private val navigator: Navigator,
    private val links: LinkTarget
) : UriHandler {
    /** The link that the server is looking up right now. */
    var lookingUp by mutableStateOf<String?>(null)
        private set

    private var lookup: Job? = null

    override fun openUri(uri: String) {
        if (uri == lookingUp) return
        lookup?.cancel()
        lookingUp = null
        val profile = profileIdFromLink(uri)
        val hashtag = hashtagFromLink(uri)
        val page = pageFromBrowserLink(uri)
        when {
            profile != null -> navigator.open(Destination.Person(profile))
            hashtag != null -> navigator.open(Destination.Hashtag(hashtag))
            page != null -> context.openWebPage(page, links)
            looksLikeFediverseLink(uri) -> lookUp(uri)
            else -> context.openWebPage(uri, links)
        }
    }

    private fun lookUp(uri: String) {
        val from = navigator.top
        lookingUp = uri
        lookup = scope.launch {
            val found = withTimeoutOrNull(PATIENCE) { find(uri) }
            lookingUp = null
            when {
                // The reader has moved on.
                navigator.top != from -> Unit

                found != null -> navigator.open(found)

                else -> context.openWebPage(uri, links)
            }
        }
    }

    private suspend fun find(uri: String): Destination? = try {
        val results = session.backend.search(uri, resolve = true)
        results.posts.singleOrNull()?.let { Destination.Post(it.id) }
            ?: results.people.singleOrNull()?.let { Destination.Person(it.id) }
    } catch (_: BackendException) {
        null
    }

    private companion object {
        /** Other servers can be slow to answer. The browser is better than a long wait. */
        val PATIENCE = 6.seconds
    }
}

/** Shows that a tapped link is being looked up, unless that takes no time at all. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LinkProgress(link: String?, modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(link) {
        visible = false
        if (link != null) {
            delay(300.milliseconds)
            visible = true
        }
    }
    if (!visible) return
    val description = stringResource(R.string.link_opening)
    ContainedLoadingIndicator(
        modifier.semantics {
            contentDescription = description
            liveRegion = LiveRegionMode.Polite
        }
    )
}
