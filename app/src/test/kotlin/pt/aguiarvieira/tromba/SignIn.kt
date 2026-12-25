package pt.aguiarvieira.tromba

import android.content.Intent
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.net.toUri
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import org.koin.core.context.GlobalContext
import org.robolectric.Shadows.shadowOf
import pt.aguiarvieira.tromba.feature.about.Terms
import pt.aguiarvieira.tromba.feature.auth.R as AuthR

internal typealias AppRule = AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>

internal fun AppRule.waitForText(text: String) =
    waitUntil(10_000) { onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }

internal fun MainActivity.startActivityForNewIntent(intent: Intent) =
    InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(this, intent)

/** Signs in through the browser as far as the app can tell, and waits for [firstPost] of the home timeline. */
internal fun AppRule.signIn(firstPost: String, acceptTerms: Boolean = true) {
    if (acceptTerms) GlobalContext.get().get<Terms>().accept()
    waitForText(activity.getString(AuthR.string.login_title))
    signInAs("@ana@home.test")
    waitForText(firstPost)
}

/** From the open sign-in screen to the callback of the browser. */
internal fun AppRule.signInAs(handle: String) {
    val shadow = shadowOf(activity)
    shadow.clearNextStartedActivities()
    onNode(hasSetTextAction()).performTextInput(handle)
    onNodeWithText(activity.getString(AuthR.string.login_continue)).performScrollTo().performClick()
    waitUntil(10_000) {
        // Unlike looking for a node, reading the shadow does not let the main thread run.
        waitForIdle()
        shadow.peekNextStartedActivity()?.dataString == "https://${handle.substringAfterLast('@')}/authorize"
    }
    val callback = Intent(Intent.ACTION_VIEW, "${activity.packageName}://oauth?code=1".toUri())
    activityRule.scenario.onActivity {
        it.startActivityForNewIntent(callback)
    }
}
