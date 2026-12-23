package pt.aguiarvieira.tromba

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-420dpi")
class AppShellTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `opens a post, goes back, and keeps the post when switching tabs`() {
        rule.onNodeWithText("Sample author 1").performClick()
        rule.onNodeWithContentDescription("Back").assertIsDisplayed()

        rule.onNodeWithText("Explore").performClick()
        rule.onNodeWithText("Not built yet").assertIsDisplayed()

        rule.onNodeWithText("Home").performClick()
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Sample author 1").assertIsDisplayed()
    }

    @Test
    fun `restores the open post after the activity is recreated`() {
        rule.onNodeWithText("Sample author 1").performClick()
        rule.activityRule.scenario.recreate()
        rule.onNodeWithContentDescription("Back").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w1280dp-h800dp-xhdpi")
    fun `shows list and detail side by side on large windows`() {
        rule.onNodeWithText("Select a post").assertIsDisplayed()
        rule.onNodeWithText("Sample author 1").performClick()
        rule.onNodeWithText("Post").assertIsDisplayed()
        rule.onNodeWithText("Sample author 2").assertIsDisplayed()
    }
}
