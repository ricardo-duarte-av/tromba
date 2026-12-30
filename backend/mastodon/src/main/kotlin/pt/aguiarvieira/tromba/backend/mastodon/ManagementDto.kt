package pt.aguiarvieira.tromba.backend.mastodon

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Mastodon sends many counts as strings, and other servers as numbers. */
internal object LenientLongSerializer : KSerializer<Long> {
    override val descriptor = PrimitiveSerialDescriptor("LenientLong", PrimitiveKind.LONG)

    override fun deserialize(decoder: Decoder): Long {
        val element = (decoder as? JsonDecoder)?.decodeJsonElement() ?: return decoder.decodeLong()
        val primitive = element as? JsonPrimitive ?: return 0
        return primitive.longOrNull ?: primitive.content.toDoubleOrNull()?.toLong() ?: 0
    }

    override fun serialize(encoder: Encoder, value: Long) = encoder.encodeLong(value)
}

/**
 * The reader's own account, from `verify_credentials` or, on newer servers, the profile API. Only the latter has the
 * plain text of [note] and [fields] at the top: the former keeps them in [source].
 */
@Serializable
internal data class OwnAccountDto(
    val id: String,
    @SerialName("display_name") val displayName: String? = null,
    val note: String? = null,
    val fields: List<FieldDto> = emptyList(),
    val avatar: String? = null,
    val header: String? = null,
    @SerialName("avatar_description") val avatarDescription: String? = null,
    @SerialName("header_description") val headerDescription: String? = null,
    val locked: Boolean = false,
    val bot: Boolean = false,
    val discoverable: Boolean? = null,
    val indexable: Boolean? = null,
    @SerialName("hide_collections") val hideCollections: Boolean? = null,
    @SerialName("show_media") val showMedia: Boolean? = null,
    @SerialName("show_media_replies") val showMediaReplies: Boolean? = null,
    @SerialName("show_featured") val showFeatured: Boolean? = null,
    val source: SourceDto? = null,
    val role: RoleDto? = null
) {
    @Serializable
    data class SourceDto(
        val privacy: String? = null,
        val sensitive: Boolean = false,
        val language: String? = null,
        val note: String? = null,
        val fields: List<FieldDto> = emptyList(),
        val discoverable: Boolean? = null,
        val indexable: Boolean? = null,
        @SerialName("hide_collections") val hideCollections: Boolean? = null,
        @SerialName("quote_policy") val quotePolicy: String? = null
    )
}

/** Only what decides about staff, from `verify_credentials`. */
@Serializable
internal data class RoleOnlyDto(val role: RoleDto? = null)

/** @property permissions a bit field, as a string on Mastodon. */
@Serializable
internal data class RoleDto(@Serializable(LenientLongSerializer::class) val permissions: Long = 0)

/** Null leaves a value as it is. */
@Serializable
internal data class ProfileUpdateDto(
    @SerialName("display_name") val displayName: String? = null,
    val note: String? = null,
    @SerialName("fields_attributes") val fields: List<ProfileFieldDto>? = null,
    @SerialName("avatar_description") val avatarDescription: String? = null,
    @SerialName("header_description") val headerDescription: String? = null,
    val locked: Boolean? = null,
    val bot: Boolean? = null,
    val discoverable: Boolean? = null,
    val indexable: Boolean? = null,
    @SerialName("hide_collections") val hideCollections: Boolean? = null,
    @SerialName("show_media") val showMedia: Boolean? = null,
    @SerialName("show_media_replies") val showMediaReplies: Boolean? = null,
    @SerialName("show_featured") val showFeatured: Boolean? = null
)

@Serializable
internal data class ProfileFieldDto(val name: String, val value: String)

@Serializable
internal data class PostingDefaultsDto(val source: SourceDto) {
    @Serializable
    data class SourceDto(
        val privacy: String,
        val sensitive: Boolean,
        val language: String? = null,
        @SerialName("quote_policy") val quotePolicy: String? = null
    )
}

@Serializable
internal data class FeaturedTagDto(
    val id: String,
    val name: String,
    @SerialName("statuses_count") @Serializable(LenientLongSerializer::class) val statusesCount: Long = 0
)

@Serializable
internal data class NameDto(val name: String)

@Serializable
internal data class DomainDto(val domain: String)

@Serializable
internal data class AppScopesDto(val scopes: List<String>? = null)

@Serializable
internal data class AdminAccountDto(
    val id: String,
    val username: String = "",
    val domain: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    val email: String? = null,
    val ip: String? = null,
    val confirmed: Boolean? = null,
    val approved: Boolean? = null,
    val disabled: Boolean? = null,
    val silenced: Boolean = false,
    val suspended: Boolean = false,
    val sensitized: Boolean = false,
    val locale: String? = null,
    @SerialName("invite_request") val inviteRequest: String? = null,
    val role: NamedRoleDto? = null,
    val account: AccountDto? = null
)

@Serializable
internal data class NamedRoleDto(val name: String? = null)

@Serializable
internal data class AdminReportDto(
    val id: String,
    @SerialName("action_taken") val actionTaken: Boolean = false,
    val category: String? = null,
    val comment: String = "",
    val forwarded: Boolean = false,
    @SerialName("created_at") val createdAt: String? = null,
    val account: AdminAccountDto,
    @SerialName("target_account") val targetAccount: AdminAccountDto,
    @SerialName("assigned_account") val assignedAccount: AdminAccountDto? = null,
    @SerialName("action_taken_by_account") val actionTakenBy: AdminAccountDto? = null,
    val statuses: List<StatusDto> = emptyList(),
    val rules: List<RuleDto> = emptyList()
)

/** Null leaves out what the server should keep or default. */
@Serializable
internal data class AccountActionDto(
    val type: String,
    val text: String? = null,
    @SerialName("report_id") val reportId: String? = null,
    @SerialName("send_email_notification") val notify: Boolean
)

@Serializable
internal data class AdminDomainBlockDto(
    val id: String? = null,
    val domain: String,
    @SerialName("created_at") val createdAt: String? = null,
    val severity: String = "silence",
    @SerialName("reject_media") val rejectMedia: Boolean = false,
    @SerialName("reject_reports") val rejectReports: Boolean = false,
    @SerialName("private_comment") val privateComment: String? = null,
    @SerialName("public_comment") val publicComment: String? = null,
    val obfuscate: Boolean = false
)

/** Has every value, because the server keeps whatever a change leaves out. */
@Serializable
internal data class DomainBlockRequestDto(
    val domain: String,
    val severity: String,
    @SerialName("reject_media") val rejectMedia: Boolean,
    @SerialName("reject_reports") val rejectReports: Boolean,
    @SerialName("private_comment") val privateComment: String,
    @SerialName("public_comment") val publicComment: String,
    val obfuscate: Boolean
)

@Serializable
internal data class AdminDomainAllowDto(
    val id: String,
    val domain: String,
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
internal data class AdminEmailDomainBlockDto(
    val id: String,
    val domain: String,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("allow_with_approval") val allowWithApproval: Boolean = false
)

@Serializable
internal data class EmailDomainBlockRequestDto(
    val domain: String,
    @SerialName("allow_with_approval") val allowWithApproval: Boolean
)

@Serializable
internal data class AdminIpBlockDto(
    val id: String,
    val ip: String,
    val severity: String = "sign_up_block",
    val comment: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null
)

/** @property expiresIn seconds from now, or null to never end. */
@Serializable
internal data class IpBlockRequestDto(
    val ip: String,
    val severity: String,
    val comment: String,
    @SerialName("expires_in") val expiresIn: Long? = null
)

@Serializable
internal data class AdminTagDto(
    val id: String,
    val name: String,
    val usable: Boolean = true,
    val trendable: Boolean = false,
    val listable: Boolean = true,
    @SerialName("requires_review") val requiresReview: Boolean = false,
    val history: List<AdminTagDayDto> = emptyList()
)

@Serializable
internal data class AdminTagDayDto(
    @Serializable(LenientLongSerializer::class) val uses: Long = 0,
    @Serializable(LenientLongSerializer::class) val accounts: Long = 0
)

@Serializable
internal data class TagUpdateDto(val usable: Boolean, val trendable: Boolean, val listable: Boolean)

/** A status that wants to trend. Has every field of [StatusDto] besides. */
@Serializable
internal data class TrendRequiresReviewDto(
    val id: String,
    @SerialName("requires_review") val requiresReview: Boolean = false
)

/** @property keys the metrics, with dates as `yyyy-mm-dd`. */
@Serializable
internal data class MetricsRequestDto(
    val keys: List<String>,
    @SerialName("start_at") val startAt: String,
    @SerialName("end_at") val endAt: String,
    val limit: Int? = null
)

@Serializable
internal data class RetentionRequestDto(
    @SerialName("start_at") val startAt: String,
    @SerialName("end_at") val endAt: String,
    val frequency: String
)

@Serializable
internal data class MeasureDto(
    val key: String,
    @Serializable(LenientLongSerializer::class) val total: Long = 0,
    @SerialName("previous_total") val previousTotal: String? = null,
    val data: List<DayValueDto> = emptyList()
)

@Serializable
internal data class DayValueDto(
    val date: String? = null,
    @Serializable(LenientLongSerializer::class) val value: Long = 0
)

@Serializable
internal data class DimensionDto(val key: String, val data: List<DimensionDataDto> = emptyList())

@Serializable
internal data class DimensionDataDto(
    val key: String,
    @SerialName("human_key") val humanKey: String? = null,
    @Serializable(LenientLongSerializer::class) val value: Long = 0,
    @SerialName("human_value") val humanValue: String? = null
)

@Serializable
internal data class CohortDto(val period: String, val data: List<CohortDataDto> = emptyList())

@Serializable
internal data class CohortDataDto(val rate: Float = 0f, @Serializable(LenientLongSerializer::class) val value: Long = 0)

@Serializable
internal data class ServerCheckDto(
    val key: String,
    val status: String? = null,
    val severity: String? = null,
    val title: String? = null,
    val explanation: String? = null,
    @SerialName("setup_url") val setupUrl: String? = null,
    val ignored: Boolean = false
)
