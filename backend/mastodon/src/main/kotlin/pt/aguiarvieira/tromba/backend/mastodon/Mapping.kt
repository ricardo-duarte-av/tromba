package pt.aguiarvieira.tromba.backend.mastodon

import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import pt.aguiarvieira.tromba.core.model.Attachment
import pt.aguiarvieira.tromba.core.model.Author
import pt.aguiarvieira.tromba.core.model.CustomEmoji
import pt.aguiarvieira.tromba.core.model.Filter
import pt.aguiarvieira.tromba.core.model.FilterAction
import pt.aguiarvieira.tromba.core.model.FilterContext
import pt.aguiarvieira.tromba.core.model.FilterMatch
import pt.aguiarvieira.tromba.core.model.Hashtag
import pt.aguiarvieira.tromba.core.model.LinkCard
import pt.aguiarvieira.tromba.core.model.Mention
import pt.aguiarvieira.tromba.core.model.NewPoll
import pt.aguiarvieira.tromba.core.model.NewPost
import pt.aguiarvieira.tromba.core.model.NotificationGroup
import pt.aguiarvieira.tromba.core.model.NotificationKind
import pt.aguiarvieira.tromba.core.model.PersonList
import pt.aguiarvieira.tromba.core.model.Poll
import pt.aguiarvieira.tromba.core.model.Post
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.core.model.PostingRules
import pt.aguiarvieira.tromba.core.model.Profile
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.model.Quote
import pt.aguiarvieira.tromba.core.model.QuotePermission
import pt.aguiarvieira.tromba.core.model.Reaction
import pt.aguiarvieira.tromba.core.model.ReadingDefaults
import pt.aguiarvieira.tromba.core.model.Relationship
import pt.aguiarvieira.tromba.core.model.SensitiveMedia
import pt.aguiarvieira.tromba.core.model.TimelineItem
import pt.aguiarvieira.tromba.core.model.Visibility

/** Turns Mastodon entities into domain types. Local handles arrive without a domain, so it has to be supplied. */
internal class Mapping(private val handleDomain: String) {
    /** Images of the server's own emojis by shortcode, once a reaction needed one. */
    @Volatile
    var serverEmojis: Map<String, String>? = null

    fun timelineItem(dto: StatusDto): TimelineItem = TimelineItem(
        id = PostId(dto.id),
        post = post(dto.reblog ?: dto),
        boostedBy = dto.reblog?.let { author(dto.account) }
    )

    fun post(dto: StatusDto): Post = Post(
        id = PostId(dto.id),
        url = webUrl(dto.url) ?: webUrl(dto.uri),
        author = author(dto.account),
        createdAt = instant(dto.createdAt) ?: Instant.DISTANT_PAST,
        editedAt = instant(dto.editedAt),
        contentHtml = dto.content.orEmpty(),
        contentWarning = dto.spoilerText.orEmpty(),
        sensitive = dto.sensitive,
        visibility = visibility(dto.visibility),
        replyToId = dto.inReplyToId?.let(::PostId),
        replyToAuthorId = dto.inReplyToAccountId?.let(::ProfileId),
        emojis = dto.emojis.map(::emoji),
        mentions = dto.mentions.map { Mention(ProfileId(it.id), handle(it.acct), it.url) },
        attachments = dto.mediaAttachments.mapNotNull(::attachment),
        poll = dto.poll?.let(::poll),
        card = dto.card?.let(::card),
        quote = dto.quote?.let(::quote),
        replies = dto.repliesCount,
        boosts = dto.reblogsCount,
        favourites = dto.favouritesCount,
        boosted = dto.reblogged,
        favourited = dto.favourited,
        bookmarked = dto.bookmarked,
        quoting = when (dto.quoteApproval?.currentUser) {
            "automatic" -> QuotePermission.Yes
            "manual" -> QuotePermission.AfterApproval
            else -> QuotePermission.No
        },
        filters = dto.filtered.map { filterMatch(it.filter) },
        reactions = reactions(dto)
    )

    private fun reactions(dto: StatusDto): List<Reaction> {
        // Sharkey counts every reaction as a favourite too, and sends plain favourites as hearts.
        val only = dto.reactions.singleOrNull()
        if (only != null && only.name.startsWith(HEART) && only.count == dto.favouritesCount) return emptyList()
        return dto.reactions.filter { it.count > 0 }.sortedByDescending { it.count }.map {
            val name = it.name.trim(':').substringBefore('@')
            Reaction(name, webUrl(it.staticUrl) ?: webUrl(it.url) ?: serverEmojis?.get(name), it.count, it.me)
        }
    }

    /** Whether [dto] has reactions with images that only [serverEmojis] can tell. */
    fun needsServerEmojis(dto: StatusDto): Boolean =
        (dto.reblog ?: dto).let { it.reactions + it.quote?.quotedStatus?.reactions.orEmpty() }
            .any { it.url == null && CUSTOM_EMOJI.matches(it.name) }

    /** Keeps those that can be shown. */
    fun serverEmojis(emojis: List<EmojiDto>): Map<String, String> = buildMap {
        emojis.forEach { emoji -> webUrl(emoji.staticUrl ?: emoji.url)?.let { put(emoji.shortcode, it) } }
    }

    private fun filterMatch(dto: FilterDto) = FilterMatch(
        title = dto.title,
        action = filterAction(dto),
        contexts = filterContexts(dto)
    )

    private fun filterAction(dto: FilterDto) = when (dto.action) {
        "hide" -> FilterAction.Hide
        "blur" -> FilterAction.Blur
        else -> FilterAction.Warn
    }

    private fun filterContexts(dto: FilterDto) = dto.context.mapNotNullTo(mutableSetOf()) { CONTEXTS[it] }

    fun filter(dto: FilterDto) = Filter(
        title = dto.title,
        keywords = dto.keywords.map { Filter.Keyword(it.keyword, it.wholeWord, it.id) },
        contexts = filterContexts(dto),
        action = filterAction(dto),
        expiresAt = instant(dto.expiresAt),
        id = dto.id
    )

    /** Built by hand, because leaving out the expiry keeps the old one while null removes it. */
    fun filter(filter: Filter, previous: Filter?): JsonObject = buildJsonObject {
        put("title", filter.title)
        putJsonArray("context") { CONTEXTS.filterValues { it in filter.contexts }.keys.forEach { add(it) } }
        put(
            "filter_action",
            when (filter.action) {
                FilterAction.Warn -> "warn"
                FilterAction.Blur -> "blur"
                FilterAction.Hide -> "hide"
            }
        )
        val end = filter.expiresAt
        when {
            end == previous?.expiresAt -> Unit
            end == null -> put("expires_in", JsonNull)
            else -> put("expires_in", (end - Clock.System.now()).inWholeSeconds)
        }
        putJsonArray("keywords_attributes") {
            filter.keywords.forEach { keyword ->
                addJsonObject {
                    keyword.id?.let { put("id", it) }
                    put("keyword", keyword.text)
                    put("whole_word", keyword.wholeWord)
                }
            }
            val kept = filter.keywords.mapNotNull { it.id }
            previous?.keywords.orEmpty().filter { it.id !in kept }.forEach { removed ->
                addJsonObject {
                    put("id", removed.id)
                    put("_destroy", true)
                }
            }
        }
    }

    /** Leaves out kinds this app does not know. */
    fun notifications(dto: NotificationGroupsDto): List<NotificationGroup> {
        val accounts = dto.accounts.associateBy { it.id }
        val statuses = dto.statuses.associateBy { it.id }
        return dto.groups.mapNotNull { group ->
            NotificationGroup(
                key = group.key,
                newestId = group.newestId.content,
                kind = NOTIFICATIONS[group.type] ?: return@mapNotNull null,
                at = instant(group.at) ?: Instant.DISTANT_PAST,
                people = group.accountIds.mapNotNull { accounts[it] }.map(::author),
                count = group.count,
                post = group.statusId?.let { statuses[it] }?.let(::post)
            )
        }
    }

    fun notification(dto: NotificationDto): NotificationGroup? = NotificationGroup(
        key = dto.id,
        newestId = dto.id,
        kind = NOTIFICATIONS[dto.type] ?: return null,
        at = instant(dto.createdAt) ?: Instant.DISTANT_PAST,
        people = listOfNotNull(dto.account).map(::author),
        count = 1,
        post = dto.status?.let(::post)
    )

    fun author(dto: AccountDto): Author = Author(
        id = ProfileId(dto.id),
        handle = handle(dto.acct),
        displayName = dto.displayName?.takeIf { it.isNotBlank() } ?: dto.username.ifEmpty { dto.acct },
        avatarUrl = webUrl(dto.avatar),
        emojis = dto.emojis.map(::emoji),
        avatarStaticUrl = webUrl(dto.avatarStatic)?.takeIf { it != webUrl(dto.avatar) },
        bot = dto.bot,
        locked = dto.locked
    )

    fun profile(dto: AccountDto): Profile = Profile(
        author = author(dto),
        url = webUrl(dto.url),
        // Servers send a placeholder image when there is no header; showing nothing looks better.
        headerUrl = webUrl(dto.header)?.takeUnless { it.endsWith("/missing.png") },
        noteHtml = dto.note.orEmpty(),
        fields = dto.fields.map { Profile.Field(it.name, it.value, verified = it.verifiedAt != null) },
        posts = dto.statusesCount,
        followers = dto.followersCount,
        following = dto.followingCount
    )

    fun readingDefaults(preferences: PreferencesDto) = ReadingDefaults(
        media = when (preferences.expandMedia) {
            "show_all" -> SensitiveMedia.ShowAll
            "hide_all" -> SensitiveMedia.HideAll
            else -> SensitiveMedia.HideSensitive
        },
        expandSpoilers = preferences.expandSpoilers
    )

    fun postingRules(configuration: InstanceDto.ConfigurationDto, preferences: PreferencesDto): PostingRules {
        val defaults = PostingRules()
        return PostingRules(
            maxCharacters = configuration.statuses.maxCharacters ?: defaults.maxCharacters,
            charactersPerLink = configuration.statuses.charactersPerUrl ?: defaults.charactersPerLink,
            maxMedia = configuration.statuses.maxMedia ?: defaults.maxMedia,
            maxDescription = configuration.media.maxDescription ?: defaults.maxDescription,
            maxPollOptions = configuration.polls.maxOptions ?: defaults.maxPollOptions,
            maxPollOptionLength = configuration.polls.maxOptionLength ?: defaults.maxPollOptionLength,
            defaultVisibility = preferences.visibility?.let(::visibility) ?: defaults.defaultVisibility,
            defaultLanguage = preferences.language?.takeIf { it.isNotBlank() }
        )
    }

    fun visibilityName(visibility: Visibility) = when (visibility) {
        Visibility.Public -> "public"
        Visibility.Unlisted -> "unlisted"
        Visibility.Followers -> "private"
        Visibility.Direct -> "direct"
    }

    fun newPost(post: NewPost) = NewStatusDto(
        status = post.text,
        inReplyToId = post.replyTo?.value,
        quotedStatusId = post.quote?.value,
        spoilerText = post.contentWarning.ifEmpty { null },
        visibility = visibilityName(post.visibility),
        sensitive = post.sensitive || post.contentWarning.isNotEmpty(),
        mediaIds = post.media.map { it.id },
        poll = post.poll?.let(::newPoll)
    )

    fun edit(post: NewPost) = EditStatusDto(
        status = post.text,
        spoilerText = post.contentWarning,
        sensitive = post.sensitive || post.contentWarning.isNotEmpty(),
        mediaIds = post.media.map { it.id },
        mediaAttributes = post.media.map { EditStatusDto.MediaAttributesDto(it.id, it.description) },
        poll = post.poll?.let(::newPoll)
    )

    private fun newPoll(poll: NewPoll) =
        NewPollDto(poll.options, poll.duration.inWholeSeconds, poll.multiple, poll.hideTotals)

    fun relationship(dto: RelationshipDto): Relationship =
        Relationship(dto.following, dto.requested, dto.followedBy, dto.muting, dto.blocking)

    private fun handle(acct: String): String = if ('@' in acct) acct else "$acct@$handleDomain"

    private fun emoji(dto: EmojiDto) = CustomEmoji(dto.shortcode, dto.url, dto.staticUrl ?: dto.url)

    private fun attachment(dto: AttachmentDto): Attachment? {
        val url = webUrl(dto.url) ?: webUrl(dto.remoteUrl) ?: return null
        val size = dto.meta?.original?.takeIf { it.isKnown } ?: dto.meta?.small?.takeIf { it.isKnown }
        return Attachment(
            id = dto.id,
            kind = when (dto.type) {
                "image" -> Attachment.Kind.Image
                "gifv" -> Attachment.Kind.Gif
                "video" -> Attachment.Kind.Video
                "audio" -> Attachment.Kind.Audio
                else -> Attachment.Kind.Unknown
            },
            url = url,
            previewUrl = webUrl(dto.previewUrl),
            description = dto.description?.takeIf { it.isNotBlank() },
            aspectRatio = size?.let { (it.width!! / it.height!!).toFloat() },
            blurhash = dto.blurhash
        )
    }

    private val AttachmentDto.SizeDto.isKnown get() = (width ?: 0.0) > 0 && (height ?: 0.0) > 0

    fun poll(dto: PollDto) = Poll(
        id = dto.id,
        options = dto.options.map { Poll.Option(it.title, it.votesCount) },
        votes = dto.votesCount,
        voters = dto.votersCount,
        multiple = dto.multiple,
        expired = dto.expired,
        expiresAt = instant(dto.expiresAt),
        voted = dto.voted || dto.ownVotes.isNotEmpty(),
        ownVotes = dto.ownVotes
    )

    fun hashtag(dto: HashtagDto) = Hashtag(
        name = dto.name,
        // Today has often only just begun.
        recentPeople = dto.history.take(2).sumOf { it.accounts.toIntOrNull() ?: 0 },
        following = dto.following
    )

    fun list(dto: ListDto) = PersonList(dto.id, dto.title, dto.exclusive)

    fun card(dto: CardDto): LinkCard? {
        val url = webUrl(dto.url) ?: return null
        return LinkCard(
            url = url,
            title = dto.title,
            description = dto.description,
            provider = dto.providerName,
            imageUrl = webUrl(dto.image),
            aspectRatio = if (dto.width > 0 && dto.height > 0) dto.width.toFloat() / dto.height else null
        )
    }

    private fun quote(dto: QuoteDto): Quote = when {
        dto.state == "pending" -> Quote.Pending

        // Servers without quote approval send no state at all.
        dto.state != null && dto.state != "accepted" -> Quote.Unavailable

        dto.quotedStatus != null -> Quote.Shown(post(dto.quotedStatus))

        dto.quotedStatusId != null -> Quote.Reference(PostId(dto.quotedStatusId))

        else -> Quote.Unavailable
    }

    private fun visibility(value: String?) = when (value) {
        "public" -> Visibility.Public

        "unlisted" -> Visibility.Unlisted

        "direct" -> Visibility.Direct

        // Includes values other servers invent, such as "local" and "mutuals_only". Assume the narrower audience.
        else -> Visibility.Followers
    }

    private fun instant(value: String?): Instant? = value?.let(Instant::parseOrNull)

    /** Drops anything but web links, so remote data can never make the app open another kind of URI. */
    private fun webUrl(value: String?): String? =
        value?.takeIf { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) }

    companion object {
        private const val HEART = "❤"

        /** Leaves out emojis from other servers, whose names say where they are from. */
        private val CUSTOM_EMOJI = Regex(":?[A-Za-z0-9_+-]+(@\\.)?:?")
        private val CONTEXTS = mapOf(
            "home" to FilterContext.Home,
            "notifications" to FilterContext.Notifications,
            "public" to FilterContext.Public,
            "thread" to FilterContext.Thread,
            "account" to FilterContext.Profile
        )
        val NOTIFICATIONS = mapOf(
            "mention" to NotificationKind.Mention,
            "quote" to NotificationKind.Quote,
            "favourite" to NotificationKind.Favourite,
            "reblog" to NotificationKind.Boost,
            "follow" to NotificationKind.Follow,
            "follow_request" to NotificationKind.FollowRequest,
            "status" to NotificationKind.NewPost,
            "poll" to NotificationKind.PollEnded,
            "update" to NotificationKind.BoostedPostEdited,
            "quoted_update" to NotificationKind.QuotedPostEdited,
            "severed_relationships" to NotificationKind.LostRelationships,
            "moderation_warning" to NotificationKind.ModerationWarning,
            "admin.sign_up" to NotificationKind.SignUp,
            "admin.report" to NotificationKind.Report
        )
    }
}
