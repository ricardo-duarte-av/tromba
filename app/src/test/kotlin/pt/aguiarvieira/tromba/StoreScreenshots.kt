package pt.aguiarvieira.tromba

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import java.io.File
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Draws the pictures of the store listing into `app/build/screenshots`. Google Play wants 9:16 or 16:9. */
@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = PHONE, application = ShowcaseApplication::class)
class StoreScreenshots {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    /** Coil keeps one loader per process, which could be that of an earlier test. */
    @Before
    fun setUp() = SingletonImageLoader.setUnsafe(ApplicationProvider.getApplicationContext<ShowcaseApplication>())

    @After
    fun tearDown() {
        SingletonImageLoader.reset()
        stopKoin()
    }

    /** By the start of its text, because the middle of the post is a picture and the text has a link. */
    private fun openFirstPost() = rule.onNodeWithText(FIRST_POST, substring = true, useUnmergedTree = true)
        .performTouchInput { click(Offset(10f, 10f)) }

    private fun save(name: String) {
        rule.waitForIdle()
        val file = File("build/screenshots/$name.png").apply { parentFile!!.mkdirs() }
        val picture = rule.onRoot().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, true)
        // Google Play refuses transparency.
        picture.setHasAlpha(false)
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun home() {
        rule.signIn(FIRST_POST)
        save("phone-1-home")
    }

    @Test
    @Config(qualifiers = "w405dp-h720dp-night-480dpi")
    fun thread() {
        rule.signIn(FIRST_POST)
        openFirstPost()
        rule.waitForText("That little boat")
        save("phone-2-thread")
    }

    @Test
    fun notifications() {
        rule.signIn(FIRST_POST)
        rule.onNodeWithText("Notifications").performClick()
        rule.waitForText("Are you still coming")
        save("phone-3-notifications")
    }

    @Test
    fun composer() {
        rule.signIn(FIRST_POST)
        rule.onNodeWithContentDescription("New post").performClick()
        rule.waitForText("Post")
        rule.onNode(hasSetTextAction()).performTextInput("Packing for the night train. Which book comes along?")
        save("phone-4-composer")
    }

    @Test
    fun profile() {
        rule.signIn(FIRST_POST)
        rule.onNodeWithText("Profile").performClick()
        rule.waitForText("Baker, slow runner")
        save("phone-5-profile")
    }

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() {
        rule.signIn(FIRST_POST)
        openFirstPost()
        rule.waitForText("That little boat")
        save("tablet-1-thread")
    }

    @Test
    @Config(qualifiers = TABLET)
    fun tabletNotifications() {
        rule.signIn(FIRST_POST)
        rule.onNodeWithText("Notifications").performClick()
        rule.waitForText("Are you still coming")
        save("tablet-2-notifications")
    }

    @Test
    @Config(qualifiers = TABLET)
    fun tabletProfile() {
        rule.signIn(FIRST_POST)
        rule.onNodeWithText("Profile").performClick()
        rule.waitForText("Baker, slow runner")
        save("tablet-3-profile")
    }

    @Test
    @Config(qualifiers = SMALL_TABLET)
    fun smallTablet() {
        rule.signIn(FIRST_POST)
        openFirstPost()
        // The replies are below the edge, so wait for the post itself to be in both panes.
        val post = hasText(FIRST_POST, substring = true)
        rule.waitUntil(10_000) { rule.onAllNodes(post).fetchSemanticsNodes().size == 2 }
        save("small-tablet-1-thread")
    }

    @Test
    @Config(qualifiers = SMALL_TABLET)
    fun smallTabletNotifications() {
        rule.signIn(FIRST_POST)
        rule.onNodeWithText("Notifications").performClick()
        rule.waitForText("Are you still coming")
        save("small-tablet-2-notifications")
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `settles when both panes show the same picture`() {
        rule.signIn(FIRST_POST)
        rule.onNodeWithText(FIRST_POST, substring = true, useUnmergedTree = true).performFirstLinkClick()
        val picture = hasContentDescription("A small red boat", substring = true)
        rule.waitUntil(10_000) { rule.onAllNodes(picture, useUnmergedTree = true).fetchSemanticsNodes().size == 2 }
    }

    private companion object {
        const val FIRST_POST = "First light over the harbour"
    }
}

private const val TABLET = "w1280dp-h720dp-xhdpi"
private const val SMALL_TABLET = "w960dp-h540dp-xhdpi"
private const val PHONE = "w405dp-h720dp-480dpi"
