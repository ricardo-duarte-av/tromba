package pt.aguiarvieira.tromba.feature.composer

import java.text.BreakIterator
import pt.aguiarvieira.tromba.core.model.Post

private val LINK = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)
private val REMOTE_MENTION = Regex("""(?<![\w/])(@\w+)@[\w.-]+\w""")

/** Length the way servers count it: every link the same, no domains in mentions, and an emoji as one. */
internal fun countCharacters(text: String, perLink: Int): Int {
    val links = LINK.findAll(text).count()
    val rest = LINK.replace(text, "").replace(REMOTE_MENTION, "$1")
    val characters = BreakIterator.getCharacterInstance().apply { setText(rest) }
    var count = 0
    while (characters.next() != BreakIterator.DONE) count++
    return count + links * perLink
}

/** Addresses everyone in the conversation except the reader: first the author, then the people they mentioned. */
internal fun replyMentions(post: Post, reader: String): String {
    val domain = "@" + reader.substringAfter('@')
    return (listOf(post.author.handle) + post.mentions.map { it.handle })
        .distinct()
        .filter { it != reader }
        // On the reader's own server the short form is enough, and is what people are used to seeing.
        .joinToString("") { "@${it.removeSuffix(domain)} " }
}
