package pt.aguiarvieira.tromba

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.Uri
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.Dispatchers
import pt.aguiarvieira.tromba.core.model.Attachment
import pt.aguiarvieira.tromba.core.model.Author
import pt.aguiarvieira.tromba.core.model.Cursor
import pt.aguiarvieira.tromba.core.model.NotificationGroup
import pt.aguiarvieira.tromba.core.model.NotificationKind
import pt.aguiarvieira.tromba.core.model.Page
import pt.aguiarvieira.tromba.core.model.Poll
import pt.aguiarvieira.tromba.core.model.Post
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.core.model.PostThread
import pt.aguiarvieira.tromba.core.model.Profile
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.model.TimelineItem
import pt.aguiarvieira.tromba.core.model.TimelineSource

/** The app as the store shows it. Every person, post and picture is invented. */
class ShowcaseApplication : TrombaApplication() {
    override val overrides = fakes(Showcase())

    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components {
            add(Fetcher.Factory<Uri> { uri, _, _ -> drawingFetcher(uri.toString().substringAfterLast('/')) })
        }
        // On the main thread, so that pictures are there once the screen is idle.
        .coroutineContext(Dispatchers.Main.immediate)
        .build()

    private fun drawingFetcher(name: String) =
        Fetcher { ImageFetchResult(draw(name).asImage(), isSampled = false, DataSource.MEMORY) }
}

private class Showcase : FakeBackend() {
    private fun person(id: String, name: String, user: String = id) =
        Author(ProfileId(id), "$user@example.social", name, "https://home.test/$id")

    private val ines = person("ana", "Inês Moreira", user = "ines")
    private val tomas = person("tomas", "Tomás")
    private val kira = person("kira", "Kira Holm")
    private val lighthouse = person("lighthouse", "Lighthouse Letters")

    private fun post(id: String, author: Author, ago: Duration, text: String, vararg counts: Int) = Post(
        id = PostId(id),
        url = "https://home.test/$id",
        author = author,
        createdAt = Clock.System.now() - ago,
        contentHtml = "<p>$text</p>",
        replies = counts[0],
        boosts = counts[1],
        favourites = counts[2]
    )

    private fun tag(name: String) = "<a href=\"https://home.test/tags/$name\" class=\"mention hashtag\">#$name</a>"

    private val harbour = post(
        "harbour",
        kira,
        12.minutes,
        "First light over the harbour. Worth the five o’clock alarm. ${tag("photography")}",
        8,
        41,
        127
    ).copy(
        attachments = listOf(
            Attachment(
                "sea",
                Attachment.Kind.Image,
                "https://home.test/sea.png",
                null,
                "A small red boat on calm water at sunrise",
                1.6f,
                null
            )
        ),
        favourited = true
    )

    private val home = listOf(
        TimelineItem(PostId("1"), harbour, null),
        TimelineItem(
            PostId("2"),
            post("poll", tomas, 34.minutes, "Settling this once and for all: how do you take your weekend?", 23, 6, 18)
                .copy(
                    poll = Poll(
                        "p",
                        listOf(Poll.Option("Up a mountain", 148), Poll.Option("On the sofa with a book", 231)),
                        votes = 379,
                        voters = 379,
                        multiple = false,
                        expired = false,
                        expiresAt = Clock.System.now() + 5.hours,
                        ownVotes = listOf(1)
                    )
                ),
            null
        ),
        TimelineItem(
            PostId("3"),
            post(
                "letter",
                lighthouse,
                2.hours,
                "New issue: how a village kept its night ferry running for sixty years, told by the people who rowed it.",
                4,
                52,
                96
            ),
            tomas
        ),
        TimelineItem(
            PostId("4"),
            post("bread", ines, 3.hours, "The sourdough survived my holiday. I am not sure who is prouder.", 5, 3, 44),
            null
        )
    )

    override suspend fun ownProfile() = profile(ines.id)

    override suspend fun profile(id: ProfileId) = Profile(
        author = listOf(tomas, kira, lighthouse).find { it.id == id } ?: ines,
        url = null,
        headerUrl = "https://home.test/header",
        noteHtml = "<p>Baker, slow runner, collector of ferry timetables. Lisbon and wherever the train goes.</p>",
        fields = listOf(
            Profile.Field("Blog", "<a href=\"https://example.com\">example.com</a>", verified = true),
            Profile.Field("Pronouns", "she/her", verified = false)
        ),
        posts = 842,
        followers = 1_260,
        following = 318
    )

    override suspend fun timeline(source: TimelineSource, cursor: Cursor?) =
        Page(if (source == TimelineSource.Home) home else listOf(home.last(), home.first()), next = null)

    override suspend fun thread(id: PostId) = PostThread(
        ancestors = emptyList(),
        post = harbour,
        descendants = listOf(
            post("r1", tomas, 9.minutes, "That little boat makes the whole picture.", 1, 0, 14),
            post("r2", ines, 7.minutes, "Printing this for the kitchen wall, if you’ll let me?", 1, 0, 9),
            post("r3", kira, 4.minutes, "Please do! I’ll send you the full size.", 0, 0, 6)
        ).map { it.copy(replyToId = harbour.id) }
    )

    override suspend fun notifications(mentionsOnly: Boolean, cursor: Cursor?): Page<NotificationGroup> {
        val bread = home.last().post
        val ferry = post("n", tomas, 6.minutes, "Are you still coming to the market on Saturday?", 0, 0, 1)
        return Page(
            listOf(
                NotificationGroup("1", "1", NotificationKind.Mention, ferry.createdAt, listOf(tomas), 1, ferry),
                group(NotificationKind.Favourite, 20.minutes, listOf(kira, tomas, lighthouse), 41, bread),
                group(NotificationKind.Follow, 1.hours, listOf(lighthouse), 1, null),
                group(NotificationKind.Boost, 2.hours, listOf(tomas, kira), 3, bread)
            ),
            next = null
        )
    }

    private fun group(kind: NotificationKind, ago: Duration, people: List<Author>, count: Int, post: Post?) =
        NotificationGroup("$kind", "$kind", kind, Clock.System.now() - ago, people, count, post)
}

private fun draw(name: String): Bitmap = when (name) {
    "sea.png", "header" -> sunrise()
    else -> portrait(name)
}

private fun bitmap(width: Int, height: Int, draw: Canvas.() -> Unit) =
    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { Canvas(it).draw() }

private fun fill(color: String) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.parseColor(color) }

private fun gradient(top: String, bottom: String, from: Float, to: Float) = Paint().apply {
    shader = LinearGradient(0f, from, 0f, to, Color.parseColor(top), Color.parseColor(bottom), Shader.TileMode.CLAMP)
}

private fun sunrise() = bitmap(1600, 1000) {
    drawRect(0f, 0f, 1600f, 620f, gradient("#3E4A7A", "#FFB27A", 0f, 620f))
    drawCircle(1090f, 560f, 120f, fill("#FFE3A8"))
    val hills = Path().apply {
        moveTo(0f, 620f)
        lineTo(0f, 470f)
        cubicTo(200f, 380f, 380f, 520f, 620f, 560f)
        cubicTo(720f, 580f, 800f, 600f, 900f, 620f)
        close()
    }
    drawPath(hills, fill("#4A4569"))
    drawRect(0f, 620f, 1600f, 1000f, gradient("#E79A7B", "#2F3B63", 620f, 1000f))
    listOf(660f to 300f, 705f to 220f, 760f to 150f, 820f to 90f).forEach { (y, width) ->
        drawRoundRect(1090f - width / 2, y, 1090f + width / 2, y + 12f, 6f, 6f, fill("#FFD9A0"))
    }
    val hull = Path().apply {
        moveTo(430f, 770f)
        lineTo(760f, 770f)
        cubicTo(740f, 850f, 700f, 860f, 660f, 860f)
        lineTo(520f, 860f)
        cubicTo(470f, 860f, 445f, 820f, 430f, 770f)
        close()
    }
    drawPath(hull, fill("#B8322A"))
    drawRect(588f, 560f, 600f, 770f, fill("#3A2A2A"))
    val sail = Path().apply {
        moveTo(612f, 570f)
        lineTo(612f, 745f)
        lineTo(725f, 745f)
        close()
    }
    drawPath(sail, fill("#FFF4E2"))
}

private fun portrait(name: String) = bitmap(240, 240) {
    val (back, front, hair) = when (name) {
        "ana" -> Triple("#F2B8A0", "#7A3B2E", "#3B1D18")
        "tomas" -> Triple("#A9D3C2", "#C98F6B", "#2A4A40")
        "kira" -> Triple("#B9C4F0", "#E9BFA0", "#D9A441")
        else -> Triple("#2F4B6E", "#F5E6C8", "#D8553F")
    }
    drawColor(Color.parseColor(back))
    if (name == "lighthouse") {
        drawRect(98f, 80f, 142f, 240f, fill(front))
        drawRect(98f, 110f, 142f, 135f, fill(hair))
        drawRect(98f, 165f, 142f, 190f, fill(hair))
        drawCircle(120f, 66f, 22f, fill("#FFD56B"))
    } else {
        drawCircle(120f, 92f, 58f, fill(hair))
        drawCircle(120f, 108f, 46f, fill(front))
        drawOval(40f, 170f, 200f, 320f, fill(hair))
    }
}
