package pt.aguiarvieira.tromba

import android.graphics.Bitmap
import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.core.view.drawToBitmap
import androidx.test.core.app.ApplicationProvider
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import java.io.File
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import pt.aguiarvieira.tromba.core.ui.R as UiR
import pt.aguiarvieira.tromba.feature.about.R as AboutR
import pt.aguiarvieira.tromba.feature.composer.R as ComposerR
import pt.aguiarvieira.tromba.feature.explore.R as ExploreR
import pt.aguiarvieira.tromba.feature.moderation.R as ModerationR
import pt.aguiarvieira.tromba.feature.post.R as PostR
import pt.aguiarvieira.tromba.feature.profile.R as ProfileR
import pt.aguiarvieira.tromba.feature.settings.R as SettingsR
import pt.aguiarvieira.tromba.feature.timeline.R as TimelineR

/**
 * The app at 200% text, in Portuguese, where words are longer than in English. What people need has to stay reachable.
 * The pictures in `app/build/screenshots/checks` are for looking at.
 */
@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rPT-w405dp-h720dp-xhdpi", application = ShowcaseApplication::class)
class LargeTextTest {
    @get:Rule(order = 0)
    val largeText = object : ExternalResource() {
        override fun before() = RuntimeEnvironment.setFontScale(2f)

        override fun after() = RuntimeEnvironment.setFontScale(1f)
    }

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    @Before
    fun setUp() = SingletonImageLoader.setUnsafe(ApplicationProvider.getApplicationContext<ShowcaseApplication>())

    @After
    fun tearDown() {
        SingletonImageLoader.reset()
        stopKoin()
    }

    private fun text(@StringRes id: Int) = rule.activity.getString(id)

    private fun save(name: String) {
        rule.waitForIdle()
        write(name, rule.onRoot().captureToImage().asAndroidBitmap())
    }

    /** For a sheet, which has a window of its own. */
    private fun saveSheet(name: String) =
        write(name, rule.runOnIdle { ShadowDialog.getLatestDialog().window!!.decorView.drawToBitmap() })

    private fun write(name: String, picture: Bitmap) {
        val file = File("build/screenshots/checks/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun `reads and explores`() {
        rule.signIn(FIRST_POST)
        save("home")
        rule.onNodeWithText(text(R.string.destination_explore)).performClick()
        rule.waitForText(text(ExploreR.string.explore_posts))
        save("explore")
        rule.onNodeWithText(text(R.string.destination_notifications)).performClick()
        rule.waitForText("Are you still coming")
        save("notifications")
    }

    @Test
    fun `opens the menu of the profile and what it leads to`() {
        rule.signIn(FIRST_POST)
        rule.onNodeWithText(text(R.string.destination_profile)).performClick()
        rule.waitForText("Baker, slow runner")
        save("profile")
        val more = hasContentDescription(text(UiR.string.menu_more)) and !hasAnyAncestor(hasScrollAction())
        rule.onNode(more).performClick()
        rule.onNodeWithText(text(ProfileR.string.profile_settings)).performClick()
        rule.waitForText(text(SettingsR.string.settings_section_appearance))
        save("settings")
        rule.onNodeWithText(text(SettingsR.string.settings_about)).performScrollTo().performClick()
        rule.waitForText(text(AboutR.string.about_problem))
        save("about")
    }

    @Test
    fun `has several accounts`() {
        rule.signIn(FIRST_POST)
        rule.onNodeWithContentDescription(text(ProfileR.string.profile_accounts)).performClick()
        rule.waitForText(text(ProfileR.string.accounts_add))
        rule.onNodeWithText(text(ProfileR.string.accounts_add)).performScrollTo().performClick()
        rule.signInAs("@rui@$SECOND_SERVER")
        rule.waitForText("Local news")
        save("home-second-account")
        val news = hasContentDescription(text(ProfileR.string.accounts_news))
        rule.waitUntil(10_000) { rule.onAllNodes(news).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(news).performClick()
        rule.waitForText("Inês Moreira")
        saveSheet("accounts")
        rule.onNodeWithText("Inês Moreira").performScrollTo().performClick()
        rule.waitForText(FIRST_POST)
        rule.onNodeWithContentDescription(text(TimelineR.string.timeline_compose)).performClick()
        val author = hasContentDescription(rule.activity.getString(ComposerR.string.compose_author, INES))
        rule.waitUntil(10_000) { rule.onAllNodes(author).fetchSemanticsNodes().isNotEmpty() }
        save("composer-several-accounts")
        rule.onNode(author).assertIsDisplayed()
    }

    @Test
    fun `accepts the terms`() {
        rule.signIn(FIRST_POST, acceptTerms = false)
        rule.onNodeWithContentDescription(text(TimelineR.string.timeline_compose)).performClick()
        rule.waitForText(text(AboutR.string.terms_title))
        save("terms")
        rule.onNodeWithText(text(AboutR.string.terms_accept)).performScrollTo().assertIsDisplayed().performClick()
        rule.onNodeWithText(text(AboutR.string.terms_title)).assertDoesNotExist()
        save("composer")
    }

    @Test
    fun `reports with a rule`() {
        rule.signIn(FIRST_POST)
        rule.onNodeWithText(FIRST_POST, substring = true, useUnmergedTree = true)
            .performTouchInput { click(Offset(10f, 10f)) }
        rule.waitForText(text(PostR.string.thread_title))
        val more = hasContentDescription(text(UiR.string.menu_more))
        rule.waitUntil(10_000) { rule.onAllNodes(more).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodes(more).onFirst().performScrollTo().performClick()
        rule.onNodeWithText(text(UiR.string.menu_report)).performScrollTo().performClick()
        rule.waitForText(text(ModerationR.string.report_reason))
        rule.onNodeWithText(text(ModerationR.string.report_rules)).performScrollTo().performClick()
        rule.waitUntil(10_000) { rule.onAllNodes(hasText("Be kind")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Be kind").performScrollTo()
        save("report")
        rule.onNodeWithText(text(ModerationR.string.report_send)).performScrollTo().assertIsDisplayed()
    }

    private companion object {
        const val FIRST_POST = "First light over the harbour"
        const val INES = "ines@example.social"
    }
}
