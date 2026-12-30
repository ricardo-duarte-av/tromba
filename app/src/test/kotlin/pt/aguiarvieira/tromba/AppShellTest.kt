package pt.aguiarvieira.tromba

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isNotSelected
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.feature.notifications.NotificationTarget

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-420dpi", application = TestApplication::class)
class AppShellTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @After
    fun tearDown() = stopKoin()

    private fun waitForText(text: String) =
        rule.waitUntil(10_000) { rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    private fun waitForDescription(text: String) = rule.waitUntil(10_000) {
        rule.onAllNodes(hasContentDescription(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun signIn(acceptTerms: Boolean = true) = rule.signIn("Boosted by a friend", acceptTerms)

    @Test
    fun `rejects an address that cannot be a server`() {
        waitForText("Welcome to Tromba")
        rule.onNode(hasSetTextAction()).performTextInput("nonsense")
        rule.onNodeWithText("Continue").performClick()
        waitForText("Enter a server such as example.social, or a handle such as @you@example.social.")
    }

    @Test
    fun `signs in and reads`() {
        signIn()
        rule.onNodeWithText("Ana boosted").assertIsDisplayed()
        val reactions = "Reactions: 🎉 3, nya 1, including you"
        rule.onNodeWithContentDescription(reactions, useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithContentDescription("A red boat", useUnmergedTree = true).assertExists()

        rule.onNodeWithText("Boosted by a friend").performClick()
        waitForText("A reply")

        rule.onNodeWithText("Explore").performClick()
        waitForText("News")
        rule.onNodeWithText("Home", useUnmergedTree = true).performClick()
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Ana boosted").assertIsDisplayed()
    }

    @Test
    fun `opens a profile from the avatar and a picture from the grid`() {
        signIn()
        rule.onAllNodes(hasContentDescription("Profile of Rui")).onFirst().performClick()
        waitForText("About rui")
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithContentDescription("A red boat", useUnmergedTree = true).performClick()
        waitForDescription("Close")
        rule.onNodeWithText("A red boat").assertIsDisplayed()
    }

    @Test
    fun `a favourite given in a thread shows in the timeline`() {
        signIn()
        rule.onNodeWithText("Boosted by a friend").performClick()
        waitForText("A reply")
        rule.onAllNodes(hasContentDescription("Favourite, 7 so far")).onFirst().performClick()
        waitForDescription("Favourite, 8 so far")
        rule.onNodeWithContentDescription("Favourite, 8 so far").assertIsOn()
        rule.onNodeWithContentDescription("Back").performClick()
        waitForText("Ana boosted")
        waitForDescription("Favourite, 8 so far")
        rule.onNodeWithContentDescription("Favourite, 8 so far").assertIsOn()
    }

    @Test
    fun `muting someone takes their posts away`() {
        signIn()
        rule.onAllNodes(hasContentDescription("More actions")).onFirst().performClick()
        rule.onNodeWithText("Mute @rui@away.test").performClick()
        rule.onNodeWithText("Mute").performClick()
        rule.waitUntil(10_000) {
            rule.onAllNodes(hasText("Boosted by a friend")).fetchSemanticsNodes().isEmpty()
        }
        rule.onNodeWithText("With a picture").assertIsDisplayed()
    }

    @Test
    fun `answers a post in its thread`() {
        signIn()
        rule.onNodeWithText("Boosted by a friend").performClick()
        waitForText("A reply")
        rule.onAllNodes(hasContentDescription("Reply, 2 so far")).onFirst().performClick()
        waitForText("@rui@away.test ")
        rule.onNode(hasSetTextAction()).performTextInput("Well said")
        rule.onNodeWithText("Post").performClick()
        waitForText("Posted")
        waitForText("@rui@away.test Well said")
    }

    @Test
    fun `keeps a draft, goes on with it and throws it away`() {
        signIn()
        rule.onNodeWithContentDescription("New post").performClick()
        waitForText("What's going on?")
        rule.onNodeWithText("Post").assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextInput("Hello")
        rule.onNodeWithContentDescription("Close").performClick()
        rule.onNodeWithText("Save draft").performClick()
        waitForText("Ana boosted")

        rule.onNodeWithContentDescription("New post").performClick()
        waitForDescription("Drafts")
        rule.onNodeWithContentDescription("Drafts").performClick()
        waitForText("Hello")
        rule.onNodeWithText("Hello").performClick()
        rule.waitUntil(10_000) {
            rule.onAllNodes(hasSetTextAction() and hasText("Hello")).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNode(hasSetTextAction()).performTextInput("!")
        rule.onNodeWithContentDescription("Close").performClick()
        rule.onNodeWithText("Discard").performClick()
        waitForText("Ana boosted")

        rule.onNodeWithContentDescription("New post").performClick()
        waitForText("What's going on?")
        rule.onNodeWithContentDescription("Drafts").assertDoesNotExist()
    }

    @Test
    fun `edits an own post`() {
        signIn()
        // Near the edge, because the middle of the post is its picture.
        rule.onNodeWithText("With a picture").performTouchInput { click(Offset(centerX, 8f)) }
        waitForText("A reply")
        rule.onAllNodes(hasContentDescription("More actions")).onFirst().performClick()
        rule.onNodeWithText("Edit").performClick()
        waitForText("Edit post")
        rule.onNodeWithText("Save").assertIsNotEnabled()
        rule.onNode(hasSetTextAction() and hasText("With a picture")).performTextReplacement("With a boat")
        rule.onNodeWithText("Save").performClick()
        waitForText("Changes saved")
        waitForText("With a boat")
    }

    @Test
    fun `quotes a post`() {
        signIn()
        rule.onAllNodes(hasContentDescription("More actions")).onFirst().performClick()
        rule.onNodeWithText("Quote").performClick()
        waitForText("What's going on?")
        rule.onNodeWithText("Boosted by a friend").assertIsDisplayed()
        rule.onNode(hasSetTextAction()).performTextInput("Look at this")
        rule.onNodeWithText("Post").performClick()
        waitForText("Posted")
    }

    @Test
    fun `collapses or leaves out what a filter matches`() {
        signIn()
        rule.onNodeWithText("Federated").performClick()
        waitForText("Filtered: Sports")
        rule.onNodeWithText("Ball games").assertDoesNotExist()
        rule.onNodeWithText("Never shown").assertDoesNotExist()
        rule.onNodeWithText("Show anyway").performClick()
        rule.onNodeWithText("Ball games").assertIsDisplayed()
    }

    @Test
    fun `a poll needs two answers`() {
        signIn()
        rule.onNodeWithContentDescription("New post").performClick()
        waitForText("What's going on?")
        rule.onNode(hasSetTextAction()).performTextInput("Tea?")
        rule.onNodeWithContentDescription("Poll").performClick()
        rule.onNode(hasSetTextAction() and hasText("Option 1")).performTextInput("Yes")
        rule.onNodeWithText("Post").assertIsNotEnabled()
        rule.onNode(hasSetTextAction() and hasText("Option 2")).performTextInput("No")
        rule.onNodeWithText("Post").performClick()
        waitForText("Posted")
    }

    @Test
    fun `deletes an own post`() {
        signIn()
        // Near the edge, because the middle of the post is its picture.
        rule.onNodeWithText("With a picture").performTouchInput { click(Offset(centerX, 8f)) }
        waitForText("A reply")
        rule.onAllNodes(hasContentDescription("More actions")).onFirst().performClick()
        rule.onNodeWithText("Delete").performClick()
        waitForText("Delete this post?")
        rule.onNodeWithText("Delete").performClick()
        waitForText("Ana boosted")
        rule.onNodeWithText("With a picture").assertDoesNotExist()
    }

    @Test
    fun `reports a post`() {
        signIn()
        rule.onAllNodes(hasContentDescription("More actions")).onFirst().performClick()
        rule.onNodeWithText("Report…").performClick()
        waitForText("Report a post by @rui@away.test")
        rule.onNodeWithText("Send report").assertIsNotEnabled()
        rule.onNodeWithText("It breaks the server's rules").performClick()
        waitForText("Which rules?")
        rule.onNodeWithText("No spoilers").performScrollTo().performClick().assertIsOn()
        rule.onNodeWithText("Send report").performScrollTo().performClick()
        waitForText("Report sent. Thank you.")
        rule.onNodeWithText("Ana boosted").assertIsDisplayed()
    }

    @Test
    fun `follows someone from their profile`() {
        signIn()
        rule.onAllNodes(hasContentDescription("Profile of Rui")).onFirst().performClick()
        waitForText("Follows you")
        rule.onNodeWithText("Follow").performClick()
        waitForText("Following")
    }

    @Test
    fun `switches to the local timeline`() {
        signIn()
        rule.onNodeWithText("Local").performClick()
        waitForText("Local news")
    }

    @Test
    fun `searches, and follows a trending hashtag`() {
        signIn()
        rule.onNodeWithText("Explore").performClick()
        waitForText("News")
        rule.onNode(hasSetTextAction()).performTextInput("cats")
        waitForText("Found cats")
        rule.onNodeWithText("People").assertExists()
        rule.onNodeWithText("More posts").performScrollTo().performClick()
        waitForText("Found cats again after 1")
        rule.onNodeWithText("More posts").assertDoesNotExist()
        rule.onNodeWithContentDescription("Clear search").performClick()

        waitForText("Hashtags")
        rule.onNodeWithText("Hashtags").performClick()
        waitForText("12 people in the past 2 days")
        rule.onNodeWithText("#caturday").performClick()
        waitForText("Follow")
        rule.onNodeWithText("Follow").performClick()
        waitForText("Following")
    }

    @Test
    fun `boosts followers-only posts of the reader, but not of others`() {
        signIn()
        val boost = hasContentDescription("Boost, ", substring = true)
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Tea or coffee?"))
        rule.onNodeWithText("Tea or coffee?").performClick()
        waitForText("A reply")
        rule.onAllNodes(boost).onFirst().assertIsEnabled().performClick()
        rule.waitUntil(10_000) { rule.onAllNodes(boost and isOn()).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Back").performClick()

        waitForText("Tea or coffee?")
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Spoiler"))
        rule.onNodeWithText("Spoiler").performClick()
        waitForText("A reply")
        rule.onAllNodes(boost).onFirst().assertIsNotEnabled()
    }

    @Test
    fun `opens links to posts in the app and others in the browser`() {
        signIn()
        rule.onAllNodes(hasContentDescription("Profile of Rui")).onFirst().performClick()
        waitForText("home.test")
        rule.onNodeWithText("home.test").performScrollTo().performFirstLinkClick()
        rule.waitForIdle()
        assertEquals("https://home.test", shadowOf(rule.activity).nextStartedActivity.dataString)
        // Signing in opened the browser as well.
        shadowOf(rule.activity).clearNextStartedActivities()

        rule.onNodeWithText("my best").performScrollTo().performFirstLinkClick()
        waitForText("From another server")
        assertNull(shadowOf(rule.activity).nextStartedActivity)
    }

    @Test
    fun `gets notifications through Google until told otherwise`() {
        val playServices = PackageInfo().apply {
            packageName = "com.google.android.gms"
            applicationInfo = ApplicationInfo().also { it.packageName = packageName }
        }
        shadowOf(rule.activity.packageManager).installPackage(playServices)
        signIn()
        rule.onNodeWithText("Notifications").performClick()
        rule.onNodeWithContentDescription("Notification settings").performClick()
        waitForText("Through Google, without another app")
        rule.onNodeWithText("Through Google, without another app").assertIsSelected()
        // The invented server has no push key.
        val reason = hasText("Push notifications are turned off on", substring = true)
        rule.waitUntil(10_000) { rule.onAllNodes(reason).fetchSemanticsNodes().isNotEmpty() }

        rule.onNodeWithText("Check every 15 minutes or so").performClick().assertIsSelected()
        rule.onNodeWithText("Through Google, without another app").assertIsNotSelected()
    }

    @Test
    fun `offers no Google without Play Services`() {
        signIn()
        rule.onNodeWithText("Notifications").performClick()
        rule.onNodeWithContentDescription("Notification settings").performClick()
        waitForText("Check every 15 minutes or so")
        rule.onNodeWithText("Check every 15 minutes or so").assertIsSelected()
        rule.onNodeWithText("Through Google, without another app").assertDoesNotExist()
    }

    @Test
    fun `opens the picture and the banner of a profile`() {
        signIn()
        rule.onAllNodes(hasContentDescription("Profile of Rui")).onFirst().performClick()
        waitForText("About rui")
        listOf("Profile picture of @rui@away.test", "Banner of @rui@away.test").forEach { picture ->
            rule.onNodeWithContentDescription(picture).performClick()
            waitForDescription("Close")
            rule.onNodeWithContentDescription("Close").performClick()
            waitForText("About rui")
        }
    }

    @Test
    fun `asks to accept the terms before the first post`() {
        signIn(acceptTerms = false)
        rule.onNodeWithContentDescription("New post").performClick()
        waitForText("Before you post")
        rule.onNodeWithText("Not now").performScrollTo().performClick()
        waitForText("Boosted by a friend")

        rule.onNodeWithContentDescription("New post").performClick()
        waitForText("I agree")
        rule.onNodeWithText("I agree").performScrollTo().performClick()
        waitForText("Post")
        rule.onNodeWithText("Before you post").assertDoesNotExist()
    }

    @Test
    fun `lists the libraries with their licences`() {
        signIn()
        rule.onNodeWithText("Profile").performClick()
        waitForText("About ana")
        rule.onNode(hasContentDescription("More actions") and !hasAnyAncestor(hasScrollAction())).performClick()
        rule.onNodeWithText("Settings").performClick()
        waitForText("About Tromba")
        rule.onNodeWithText("About Tromba").performScrollTo().performClick()
        waitForText("Open-source licences")
        rule.onNodeWithText("Open-source licences").performScrollTo().performClick()
        rule.waitForText("Apache License")
        rule.onAllNodes(hasText("Apache License", substring = true)).onFirst().performClick()
        // From the text of the licence itself, which has to be in the app.
        rule.waitForText("TERMS AND CONDITIONS")
    }

    @Test
    fun `creates, renames and deletes a list`() {
        signIn()
        rule.onNodeWithText("Explore").performClick()
        waitForText("Lists")
        rule.onNodeWithText("Lists").performScrollTo().performClick()
        waitForText("New list")
        rule.onNodeWithText("New list").performClick()
        waitForText("Save")
        rule.onNode(hasSetTextAction() and hasText("Name")).performTextInput("Friends")
        rule.onNodeWithText("Save").performClick()
        waitForText("Friends")
        rule.onNodeWithText("Friends").performClick()

        waitForDescription("List options")
        rule.onNodeWithContentDescription("List options").performClick()
        rule.onNodeWithText("Change list").performClick()
        rule.onNode(hasSetTextAction() and hasText("Name")).performTextReplacement("Family")
        rule.onNodeWithText("Save").performClick()
        waitForText("Family")
        rule.onNodeWithContentDescription("List options").performClick()
        rule.onNodeWithText("Delete list").performClick()
        rule.onNodeWithText("Delete").performClick()
        waitForText("New list")
        rule.onNodeWithText("Family").assertDoesNotExist()
    }

    @Test
    fun `shows notifications and accepts a follower`() {
        signIn()
        waitForDescription("2 new notifications")
        rule.onNodeWithText("Notifications").performClick()
        waitForText("Rui wants to follow you")
        rule.onNodeWithText("Rui and 2 others favourited your post").assertExists()
        rule.waitUntil(10_000) {
            rule.onAllNodes(hasContentDescription("2 new notifications")).fetchSemanticsNodes().isEmpty()
        }
        rule.onNodeWithText("Accept").performClick()
        rule.waitUntil(10_000) {
            rule.onAllNodes(hasText("Rui wants to follow you")).fetchSemanticsNodes().isEmpty()
        }

        rule.onNodeWithText("Mentions").performClick()
        waitForText("Hello Ana")
        rule.onNodeWithText("Rui and 2 others favourited your post").assertDoesNotExist()
    }

    @Test
    fun `opens the post of a tapped notification`() {
        signIn()
        val target = NotificationTarget("ana@home.test", PostId("1"))
        rule.activityRule.scenario.onActivity { it.startActivityForNewIntent(target.intent(it)) }
        waitForText("A reply")
        rule.onNodeWithText("Notifications").assertIsSelected()
    }

    @Test
    fun `adds, changes and deletes a filter`() {
        signIn()
        rule.onNodeWithText("Profile").performClick()
        waitForText("About ana")
        // The one in the top bar. Every post has its own.
        rule.onNode(hasContentDescription("More actions") and !hasAnyAncestor(hasScrollAction())).performClick()
        rule.onNodeWithText("Account").performClick()
        // The test server keeps nothing else of the account that apps can change.
        waitForText("Words and phrases to hide or warn about")
        rule.onNodeWithText("Filters").performClick()
        waitForDescription("New filter")
        rule.onNodeWithContentDescription("New filter").performClick()
        waitForText("Name")
        rule.onNode(hasSetTextAction() and hasText("Name")).performTextInput("Sports")
        rule.onNodeWithText("Save filter").assertIsNotEnabled()
        rule.onNode(hasSetTextAction() and hasText("Word or phrase 1")).performTextInput("ball")
        rule.onNodeWithText("Save filter").performScrollTo().performClick()

        waitForText("Sports")
        rule.onNodeWithText("Sports").performClick()
        waitForText("Edit filter")
        waitForText("ball")
        rule.onNodeWithText("Leave them out completely").performScrollTo().performClick()
        rule.onNodeWithText("Save filter").performScrollTo().performClick()
        waitForText("Leave them out completely")

        rule.onNodeWithText("Sports").performClick()
        waitForDescription("Delete filter")
        rule.onNodeWithContentDescription("Delete filter").performClick()
        rule.onNodeWithText("Delete").performClick()
        waitForDescription("New filter")
        rule.waitUntil(10_000) { rule.onAllNodes(hasText("Sports")).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun `shows the own profile and signs out`() {
        signIn()
        rule.onNodeWithText("Profile").performClick()
        waitForText("About ana")
        rule.onNodeWithText("3.4K followers").assertIsDisplayed()

        rule.onNodeWithContentDescription("Accounts").performClick()
        waitForText("Add account")
        rule.onNodeWithContentDescription("Sign out of @ana@home.test").performClick()
        waitForText("Sign out of @ana@home.test?")
        rule.onNode(hasText("Sign out") and hasClickAction()).performClick()
        waitForText("Welcome to Tromba")
    }

    private fun addSecondAccount() {
        rule.onNodeWithContentDescription("Accounts").performClick()
        waitForText("Add account")
        rule.onNodeWithText("Add account").performClick()
        rule.signInAs("@rui@$SECOND_SERVER")
        waitForText("Local news")
    }

    @Test
    fun `switches between accounts and signs out of one`() {
        signIn()
        addSecondAccount()
        rule.onNodeWithText("Ana boosted").assertDoesNotExist()

        waitForDescription("Accounts, with new notifications in another one")
        rule.onNodeWithContentDescription("Accounts, with new notifications in another one").performClick()
        val ana = hasText("@ana@home.test") and isNotSelected()
        rule.waitUntil(10_000) { rule.onAllNodes(ana).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(ana).performClick()
        waitForText("Ana boosted")
        rule.onNodeWithText("Local news").assertDoesNotExist()
        rule.onNodeWithText("Add account").assertDoesNotExist()

        rule.onNodeWithContentDescription("Accounts, with new notifications in another one").performClick()
        waitForDescription("Sign out of @rui@away.test")
        rule.onNodeWithContentDescription("Sign out of @rui@away.test").performClick()
        rule.onNode(hasText("Sign out") and hasClickAction()).performClick()
        rule.waitUntil(10_000) {
            rule.onAllNodes(hasContentDescription("Sign out of @rui@away.test")).fetchSemanticsNodes().isEmpty()
        }
        rule.onNodeWithContentDescription("Sign out of @ana@home.test").assertExists()
    }

    @Test
    fun `writes a post as another account`() {
        signIn()
        addSecondAccount()
        rule.onNodeWithContentDescription("New post").performClick()
        waitForDescription("Posting as @rui@away.test")
        rule.onNode(hasSetTextAction()).performTextInput("Hello from home")
        rule.onNodeWithContentDescription("Posting as @rui@away.test").performClick()
        rule.onNode(hasText("@ana@home.test") and isNotSelected()).performClick()
        waitForDescription("Posting as @ana@home.test")
        // What was written comes along.
        val written = hasSetTextAction() and hasText("Hello from home")
        rule.waitUntil(10_000) { rule.onAllNodes(written).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Post").performClick()
        waitForText("Posted")

        val app = rule.activity.application as TestApplication
        assertEquals(listOf("Hello from home"), app.home.published)
        assertEquals(emptyList<String>(), app.second.published)
        // Still where the reader was.
        waitForText("Local news")
    }

    @Test
    fun `keeps the open post when the activity is recreated`() {
        signIn()
        rule.onNodeWithText("Boosted by a friend").performClick()
        waitForText("A reply")
        rule.activityRule.scenario.recreate()
        waitForText("A reply")
        rule.onNodeWithContentDescription("Back").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun `shows list and detail side by side on large windows`() {
        signIn()
        rule.onNodeWithText("Select a post").assertIsDisplayed()
        rule.onNodeWithText("Boosted by a friend").performClick()
        waitForText("A reply")
        rule.onNodeWithText("Ana boosted").assertIsDisplayed()
    }
}
