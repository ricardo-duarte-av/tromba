package pt.aguiarvieira.tromba.backend.mastodon

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonTransformingSerializer

// Mastodon-compatible servers omit or null many fields that Mastodon always sends. Only fields without which an object
// is meaningless are required; everything else has a default.

@Serializable
internal data class StatusDto(
    val id: String,
    val account: AccountDto,
    @SerialName("created_at") val createdAt: String,
    @SerialName("edited_at") val editedAt: String? = null,
    val url: String? = null,
    val uri: String? = null,
    val content: String? = null,
    @SerialName("spoiler_text") val spoilerText: String? = null,
    val sensitive: Boolean = false,
    val visibility: String? = null,
    @SerialName("in_reply_to_id") val inReplyToId: String? = null,
    @SerialName("in_reply_to_account_id") val inReplyToAccountId: String? = null,
    val reblog: StatusDto? = null,
    val emojis: List<EmojiDto> = emptyList(),
    val mentions: List<MentionDto> = emptyList(),
    @SerialName("media_attachments") val mediaAttachments: List<AttachmentDto> = emptyList(),
    val poll: PollDto? = null,
    val card: CardDto? = null,
    @Serializable(QuoteSerializer::class) val quote: QuoteDto? = null,
    @SerialName("replies_count") val repliesCount: Int = 0,
    @SerialName("reblogs_count") val reblogsCount: Int = 0,
    @SerialName("favourites_count") val favouritesCount: Int = 0,
    val reblogged: Boolean = false,
    val favourited: Boolean = false,
    val bookmarked: Boolean = false,
    @SerialName("quote_approval") val quoteApproval: QuoteApprovalDto? = null,
    val filtered: List<FilterResultDto> = emptyList(),
    val reactions: List<ReactionDto> = emptyList()
)

/**
 * @property name an emoji, or the name of a custom one, with `@` and its server if it is from elsewhere.
 * @property url missing for the custom emojis of the server itself, at least on Sharkey.
 */
@Serializable
internal data class ReactionDto(
    val name: String,
    val count: Int = 0,
    val me: Boolean = false,
    val url: String? = null,
    @SerialName("static_url") val staticUrl: String? = null
)

@Serializable
internal data class QuoteApprovalDto(@SerialName("current_user") val currentUser: String? = null)

@Serializable
internal data class FilterResultDto(val filter: FilterDto = FilterDto())

@Serializable
internal data class FilterDto(
    val id: String = "",
    val title: String = "",
    val context: List<String> = emptyList(),
    @SerialName("filter_action") val action: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
    val keywords: List<KeywordDto> = emptyList()
) {
    @Serializable
    data class KeywordDto(
        val id: String,
        val keyword: String = "",
        @SerialName("whole_word") val wholeWord: Boolean = false
    )
}

@Serializable
internal data class StatusSourceDto(val text: String = "", @SerialName("spoiler_text") val spoilerText: String = "")

@Serializable
internal data class AccountDto(
    val id: String,
    val acct: String,
    val username: String = "",
    @SerialName("display_name") val displayName: String? = null,
    val url: String? = null,
    val avatar: String? = null,
    @SerialName("avatar_static") val avatarStatic: String? = null,
    val header: String? = null,
    val note: String? = null,
    val emojis: List<EmojiDto> = emptyList(),
    val fields: List<FieldDto> = emptyList(),
    val bot: Boolean = false,
    val locked: Boolean = false,
    @SerialName("statuses_count") val statusesCount: Int = 0,
    @SerialName("followers_count") val followersCount: Int = 0,
    @SerialName("following_count") val followingCount: Int = 0
)

@Serializable
internal data class FieldDto(
    val name: String = "",
    val value: String = "",
    @SerialName("verified_at") val verifiedAt: String? = null
)

@Serializable
internal data class EmojiDto(
    val shortcode: String,
    val url: String,
    @SerialName("static_url") val staticUrl: String? = null
)

@Serializable
internal data class MentionDto(val id: String, val acct: String = "", val url: String = "")

@Serializable
internal data class AttachmentDto(
    val id: String,
    val type: String = "unknown",
    val url: String? = null,
    @SerialName("remote_url") val remoteUrl: String? = null,
    @SerialName("preview_url") val previewUrl: String? = null,
    val description: String? = null,
    val blurhash: String? = null,
    val meta: MetaDto? = null
) {
    @Serializable
    data class MetaDto(val original: SizeDto? = null, val small: SizeDto? = null)

    @Serializable
    data class SizeDto(val width: Double? = null, val height: Double? = null)
}

@Serializable
internal data class PollDto(
    val id: String,
    val options: List<OptionDto> = emptyList(),
    @SerialName("votes_count") val votesCount: Int = 0,
    @SerialName("voters_count") val votersCount: Int? = null,
    val multiple: Boolean = false,
    val expired: Boolean = false,
    @SerialName("expires_at") val expiresAt: String? = null,
    val voted: Boolean = false,
    @SerialName("own_votes") val ownVotes: List<Int> = emptyList()
) {
    @Serializable
    data class OptionDto(val title: String, @SerialName("votes_count") val votesCount: Int? = null)
}

/** @property url null while the server is still processing the file. */
@Serializable
internal data class MediaDto(val id: String, val url: String? = null)

@Serializable
internal data class DescriptionDto(val description: String)

@Serializable
internal data class NewStatusDto(
    val status: String,
    @SerialName("in_reply_to_id") val inReplyToId: String?,
    @SerialName("quoted_status_id") val quotedStatusId: String?,
    @SerialName("spoiler_text") val spoilerText: String?,
    val visibility: String,
    val sensitive: Boolean,
    @SerialName("media_ids") val mediaIds: List<String>,
    val poll: NewPollDto?
)

@Serializable
internal data class NewPollDto(
    val options: List<String>,
    @SerialName("expires_in") val expiresIn: Long,
    val multiple: Boolean,
    @SerialName("hide_totals") val hideTotals: Boolean
)

/** No defaults: Mastodon removes whatever an edit leaves out. */
@Serializable
internal data class EditStatusDto(
    val status: String,
    @SerialName("spoiler_text") val spoilerText: String,
    val sensitive: Boolean,
    @SerialName("media_ids") val mediaIds: List<String>,
    @SerialName("media_attributes") val mediaAttributes: List<MediaAttributesDto>,
    val poll: NewPollDto?
) {
    @Serializable
    data class MediaAttributesDto(val id: String, val description: String)
}

@Serializable
internal data class PreferencesDto(
    @SerialName("posting:default:visibility") val visibility: String? = null,
    @SerialName("posting:default:language") val language: String? = null,
    @SerialName("reading:expand:media") val expandMedia: String? = null,
    @SerialName("reading:expand:spoilers") val expandSpoilers: Boolean = false
)

/** Leaves out what is null, so that the server keeps it. */
@Serializable
internal data class CredentialsUpdateDto(val source: SourceDto) {
    @Serializable
    data class SourceDto(val privacy: String, val language: String? = null)
}

@Serializable
internal data class VoteDto(val choices: List<Int>)

@Serializable
internal data class RelationshipDto(
    val following: Boolean = false,
    val requested: Boolean = false,
    @SerialName("followed_by") val followedBy: Boolean = false,
    val muting: Boolean = false,
    val blocking: Boolean = false
)

@Serializable
internal data class ReportDto(
    @SerialName("account_id") val accountId: String,
    @SerialName("status_ids") val statusIds: List<String>,
    val comment: String,
    val forward: Boolean,
    val category: String,
    @SerialName("rule_ids") val ruleIds: List<String> = emptyList()
)

@Serializable
internal data class RuleDto(val id: String, val text: String)

@Serializable
internal data class CardDto(
    val url: String,
    val title: String = "",
    val description: String = "",
    @SerialName("provider_name") val providerName: String = "",
    val image: String? = null,
    val width: Int = 0,
    val height: Int = 0
)

@Serializable
internal data class QuoteDto(
    val state: String? = null,
    @SerialName("quoted_status") val quotedStatus: StatusDto? = null,
    @SerialName("quoted_status_id") val quotedStatusId: String? = null
)

/** Sharkey and others send the quoted post itself, without the quote around it. */
internal object QuoteSerializer : JsonTransformingSerializer<QuoteDto>(QuoteDto.serializer()) {
    override fun transformDeserialize(element: JsonElement): JsonElement =
        if (element is JsonObject && "account" in element) JsonObject(mapOf("quoted_status" to element)) else element
}

@Serializable
internal data class NotificationGroupsDto(
    val accounts: List<AccountDto> = emptyList(),
    val statuses: List<StatusDto> = emptyList(),
    @SerialName("notification_groups") val groups: List<GroupDto> = emptyList()
) {
    /** @property newestId unlike every other ID a number, at least on Mastodon. */
    @Serializable
    data class GroupDto(
        @SerialName("group_key") val key: String,
        val type: String = "",
        @SerialName("notifications_count") val count: Int = 1,
        @SerialName("most_recent_notification_id") val newestId: JsonPrimitive,
        @SerialName("latest_page_notification_at") val at: String? = null,
        @SerialName("sample_account_ids") val accountIds: List<String> = emptyList(),
        @SerialName("status_id") val statusId: String? = null
    )
}

/** From servers that do not group. */
@Serializable
internal data class NotificationDto(
    val id: String,
    val type: String = "",
    @SerialName("created_at") val createdAt: String? = null,
    val account: AccountDto? = null,
    val status: StatusDto? = null
)

@Serializable
internal data class PushDto(val subscription: SubscriptionDto, val data: DataDto) {
    /** @property standard asks for today's encryption instead of a draft of it. Older servers ignore it. */
    @Serializable
    data class SubscriptionDto(val endpoint: String, val keys: KeysDto, val standard: Boolean)

    @Serializable
    data class KeysDto(val p256dh: String, val auth: String)

    @Serializable
    data class DataDto(val policy: String, val alerts: Map<String, Boolean>)
}

@Serializable
internal data class PushAcceptedDto(@SerialName("server_key") val serverKey: String? = null)

@Serializable
internal data class HashtagDto(
    val name: String,
    val history: List<DayDto> = emptyList(),
    val following: Boolean = false
) {
    @Serializable
    data class DayDto(val accounts: String = "0")
}

@Serializable
internal data class ListDto(val id: String, val title: String = "", val exclusive: Boolean = false)

@Serializable
internal data class SaveListDto(val title: String, val exclusive: Boolean)

@Serializable
internal data class ListMembersDto(@SerialName("account_ids") val accountIds: List<String>)

@Serializable
internal data class SuggestionDto(val account: AccountDto)

@Serializable
internal data class SearchDto(
    val accounts: List<AccountDto> = emptyList(),
    val statuses: List<StatusDto> = emptyList(),
    val hashtags: List<HashtagDto> = emptyList()
)

@Serializable
internal data class UnreadCountDto(val count: Int = 0)

@Serializable
internal data class MarkersDto(val notifications: MarkerDto) {
    @Serializable
    data class MarkerDto(@SerialName("last_read_id") val lastReadId: String)
}

@Serializable
internal data class ContextDto(
    val ancestors: List<StatusDto> = emptyList(),
    val descendants: List<StatusDto> = emptyList()
)

@Serializable
internal data class InstanceDto(
    val domain: String? = null,
    val configuration: ConfigurationDto = ConfigurationDto(),
    @SerialName("api_versions") val apiVersions: ApiVersionsDto = ApiVersionsDto()
) {
    @Serializable
    data class ApiVersionsDto(val mastodon: Int = 0)

    @Serializable
    data class ConfigurationDto(
        @SerialName("timelines_access") val timelinesAccess: TimelinesAccessDto = TimelinesAccessDto(),
        val statuses: StatusesDto = StatusesDto(),
        @SerialName("media_attachments") val media: MediaRulesDto = MediaRulesDto(),
        val polls: PollRulesDto = PollRulesDto(),
        val vapid: VapidDto = VapidDto()
    )

    @Serializable
    data class VapidDto(@SerialName("public_key") val publicKey: String? = null)

    @Serializable
    data class StatusesDto(
        @SerialName("max_characters") val maxCharacters: Int? = null,
        @SerialName("max_media_attachments") val maxMedia: Int? = null,
        @SerialName("characters_reserved_per_url") val charactersPerUrl: Int? = null
    )

    @Serializable
    data class MediaRulesDto(@SerialName("description_limit") val maxDescription: Int? = null)

    @Serializable
    data class PollRulesDto(
        @SerialName("max_options") val maxOptions: Int? = null,
        @SerialName("max_characters_per_option") val maxOptionLength: Int? = null
    )

    @Serializable
    data class TimelinesAccessDto(@SerialName("live_feeds") val liveFeeds: FeedAccessDto = FeedAccessDto())

    @Serializable
    data class FeedAccessDto(val local: String = "public", val remote: String = "public")
}

@Serializable
internal data class WebFingerDto(val links: List<LinkDto> = emptyList()) {
    @Serializable
    data class LinkDto(val rel: String = "", val type: String = "", val href: String = "")
}

@Serializable
internal data class NodeInfoIndexDto(val links: List<LinkDto> = emptyList()) {
    @Serializable
    data class LinkDto(val rel: String = "", val href: String = "")
}

@Serializable
internal data class NodeInfoDto(val software: SoftwareDto) {
    @Serializable
    data class SoftwareDto(val name: String)
}

@Serializable
internal data class AppDto(
    @SerialName("client_id") val clientId: String,
    @SerialName("client_secret") val clientSecret: String
)

@Serializable
internal data class TokenDto(@SerialName("access_token") val accessToken: String)

@Serializable
internal data class OAuthMetadataDto(
    @SerialName("code_challenge_methods_supported") val codeChallengeMethods: List<String> = emptyList()
)

@Serializable
internal data class ApplicationDto(@SerialName("vapid_key") val vapidKey: String? = null)
