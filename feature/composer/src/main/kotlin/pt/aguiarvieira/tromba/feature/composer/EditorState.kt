package pt.aguiarvieira.tromba.feature.composer

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import pt.aguiarvieira.tromba.core.data.Draft
import pt.aguiarvieira.tromba.core.model.Post
import pt.aguiarvieira.tromba.core.model.PostSource
import pt.aguiarvieira.tromba.core.model.PostingRules
import pt.aguiarvieira.tromba.core.model.Visibility
import pt.aguiarvieira.tromba.core.model.WritingTask

/** What is being written, apart from media. @property keptPoll set when editing a post that has one. */
@Stable
internal class EditorState(content: Draft, val keptPoll: KeptPoll? = null) {
    val text = TextFieldState(content.text)
    val warning = TextFieldState(content.contentWarning.orEmpty())
    var warned by mutableStateOf(content.contentWarning != null)
    var sensitive by mutableStateOf(content.sensitive)
    var poll by mutableStateOf(content.poll?.let(::PollDraft))
    var visibility by mutableStateOf(content.visibility)

    val warningText: String get() = if (warned) warning.text.toString() else ""

    fun toDraft(task: WritingTask, media: List<AttachedMedia>) = Draft(
        task = task,
        text = text.text.toString(),
        visibility = visibility,
        contentWarning = if (warned) warning.text.toString() else null,
        sensitive = sensitive,
        poll = poll?.toDraft(),
        media = media.map {
            Draft.Media(
                it.uri.toString(),
                it.description.text.toString(),
                attachedId = it.id.takeIf { _ ->
                    it.attached
                }
            )
        }
    )
}

/** A reply never reaches more people than what it answers. */
internal fun replyDraft(task: WritingTask.Reply, target: Post, reader: String, rules: PostingRules) = Draft(
    task = task,
    text = replyMentions(target, reader),
    visibility = maxOf(rules.defaultVisibility, target.visibility),
    contentWarning = target.contentWarning.ifBlank { null }
)

internal fun quoteDraft(task: WritingTask.Quote, target: Post, rules: PostingRules): Draft {
    val allowed = allowedVisibilities(task, target.visibility)
    return Draft(
        task = task,
        text = "",
        visibility = rules.defaultVisibility.takeIf { it in allowed } ?: allowed.last()
    )
}

internal fun editDraft(task: WritingTask.Edit, original: Post, source: PostSource) = Draft(
    task = task,
    text = source.text,
    visibility = original.visibility,
    contentWarning = source.contentWarning.ifEmpty { null },
    // With a warning the server hides the media anyway, so the switch would only confuse.
    sensitive = original.sensitive && source.contentWarning.isEmpty(),
    media = original.attachments.map { Draft.Media(it.previewUrl ?: it.url, it.description.orEmpty(), it.id) }
)

/** Servers refuse quotes to mentioned people only, and keep quotes of a followers-only post among followers. */
internal fun allowedVisibilities(task: WritingTask, target: Visibility?): List<Visibility> = when (task) {
    WritingTask.New, is WritingTask.Reply -> Visibility.entries

    is WritingTask.Quote ->
        if (target == Visibility.Followers || target == Visibility.Direct) {
            listOf(Visibility.Followers)
        } else {
            Visibility.entries - Visibility.Direct
        }

    // The server cannot call back copies that others already have.
    is WritingTask.Edit -> emptyList()
}
