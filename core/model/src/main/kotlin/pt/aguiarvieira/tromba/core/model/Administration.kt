package pt.aguiarvieira.tromba.core.model

import kotlin.time.Instant
import kotlinx.serialization.Serializable

/** What the reader's role on their server lets them do. Their server may grant several at once. */
@Serializable
public enum class StaffPermission {
    Administrator,
    ViewDevops,
    ViewAuditLog,
    ViewDashboard,
    ManageReports,
    ManageFederation,
    ManageSettings,
    ManageBlocks,
    ManageTaxonomies,
    ManageAppeals,
    ManageUsers,
    ManageInvites,
    ManageRules,
    ManageAnnouncements,
    ManageCustomEmojis,
    ManageWebhooks,
    InviteUsers,
    ManageRoles,
    ManageUserAccess,
    DeleteUserData,
    ViewFeeds,
    InviteBypassApproval,
    ManageEmailSubscriptions
}

/** Whether these permissions include [permission], which administrators always have. */
public fun Set<StaffPermission>.allows(permission: StaffPermission): Boolean =
    StaffPermission.Administrator in this || permission in this

/**
 * An account as moderators see it.
 *
 * @property domain null for the server's own accounts.
 * @property email, [ip], [inviteRequest] and the like only for local accounts, and only when the role may see them.
 */
public data class ManagedAccount(
    val id: String,
    val author: Author,
    val domain: String?,
    val createdAt: Instant,
    val email: String? = null,
    val ip: String? = null,
    val confirmed: Boolean = true,
    val approved: Boolean = true,
    val disabled: Boolean = false,
    val silenced: Boolean = false,
    val suspended: Boolean = false,
    val sensitized: Boolean = false,
    val role: String? = null,
    val locale: String? = null,
    val inviteRequest: String? = null,
    val noteHtml: String = "",
    val posts: Int = 0,
    val followers: Int = 0,
    val following: Int = 0
) {
    val local: Boolean get() = domain == null
    val pending: Boolean get() = local && !approved
}

/** Which accounts to list. */
public enum class AccountOrigin { Local, Remote }

public enum class AccountStatus { Active, Pending, Disabled, Silenced, Suspended }

/** What moderators can do to an account. [Warn] only sends a warning. */
public enum class AccountAction { Warn, Sensitive, Disable, Silence, Suspend }

/** Takes back what an [AccountAction] or a sign-up did. */
public enum class AccountUndo { Approve, Reject, Enable, Unsensitive, Unsilence, Unsuspend, Delete }

/**
 * A report, as moderators see it.
 *
 * @property resolved whether it was dealt with.
 */
public data class ModerationReport(
    val id: String,
    val resolved: Boolean,
    val reason: Report.Reason,
    val comment: String,
    val forwarded: Boolean,
    val createdAt: Instant,
    val reporter: ManagedAccount,
    val target: ManagedAccount,
    val assignedTo: ManagedAccount?,
    val resolvedBy: ManagedAccount?,
    val posts: List<Post>,
    val rules: List<ServerRule>
)

public enum class DomainSeverity {
    /** Only what [DomainBlock.rejectMedia] and [DomainBlock.rejectReports] say. */
    None,

    /** Limits its accounts. */
    Silence,
    Suspend
}

/** @property id null for a new one. */
public data class DomainBlock(
    val domain: String,
    val severity: DomainSeverity = DomainSeverity.Silence,
    val rejectMedia: Boolean = false,
    val rejectReports: Boolean = false,
    val privateComment: String = "",
    val publicComment: String = "",
    val obfuscate: Boolean = false,
    val id: String? = null,
    val createdAt: Instant? = null
)

/** A server that may federate in limited federation mode. */
public data class DomainAllow(val id: String, val domain: String, val createdAt: Instant)

/** @property allowWithApproval lets people sign up, but only once a moderator approves them. */
public data class EmailDomainBlock(
    val id: String,
    val domain: String,
    val createdAt: Instant,
    val allowWithApproval: Boolean = false
)

public enum class IpSeverity { SignUpRequiresApproval, SignUpBlock, NoAccess }

/** @property ip an address or a range, as `192.0.2.0/24`. @property id null for a new one. */
public data class IpBlock(
    val ip: String,
    val severity: IpSeverity = IpSeverity.SignUpBlock,
    val comment: String = "",
    val expiresAt: Instant? = null,
    val id: String? = null,
    val createdAt: Instant? = null
)

/** A hashtag as moderators see it. @property uses in the last week. */
public data class ManagedHashtag(
    val id: String,
    val name: String,
    val usable: Boolean,
    val trendable: Boolean,
    val listable: Boolean,
    val requiresReview: Boolean,
    val uses: Int = 0,
    val people: Int = 0
)

/** Something that wants to trend. Only what moderators approve shows to others, on most servers. */
public sealed interface TrendCandidate {
    public val id: String
    public val requiresReview: Boolean

    public data class OfPost(val post: Post, override val requiresReview: Boolean) : TrendCandidate {
        override val id: String get() = post.id.value
    }

    public data class OfHashtag(val hashtag: ManagedHashtag) : TrendCandidate {
        override val id: String get() = hashtag.id
        override val requiresReview: Boolean get() = hashtag.requiresReview
    }

    public data class OfLink(override val id: String, val card: LinkCard, override val requiresReview: Boolean) :
        TrendCandidate
}

public enum class TrendKind { Posts, Hashtags, Links }

/** A number over a time range, day by day. @property previous over the range before, when the server knows. */
public data class Measure(val key: String, val total: Long, val previous: Long?, val days: List<Long>)

/** A share of something, such as one language among all posts. */
public data class DimensionShare(val key: String, val label: String, val value: Long, val shownValue: String? = null)

public data class Dimension(val key: String, val shares: List<DimensionShare>)

/** People who signed up in one period, and how many of them are still active in each period after. */
public data class Cohort(val period: Instant, val signUps: Long, val rates: List<Float>)

public enum class CheckStatus { Ok, Pending, Failed, Unknown }

public enum class CheckSeverity { Critical, Warning, Suggestion }

/** One of the server's checks on its own health. @property explanation plain text. */
public data class ServerCheck(
    val key: String,
    val status: CheckStatus,
    val severity: CheckSeverity,
    val title: String,
    val explanation: String?,
    val setupUrl: String?,
    val ignored: Boolean
)
