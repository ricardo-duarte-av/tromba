package pt.aguiarvieira.tromba.backend.mastodon

import kotlin.time.Instant
import pt.aguiarvieira.tromba.core.model.AccountAction
import pt.aguiarvieira.tromba.core.model.Author
import pt.aguiarvieira.tromba.core.model.CheckSeverity
import pt.aguiarvieira.tromba.core.model.CheckStatus
import pt.aguiarvieira.tromba.core.model.Cohort
import pt.aguiarvieira.tromba.core.model.Dimension
import pt.aguiarvieira.tromba.core.model.DimensionShare
import pt.aguiarvieira.tromba.core.model.DomainAllow
import pt.aguiarvieira.tromba.core.model.DomainBlock
import pt.aguiarvieira.tromba.core.model.DomainSeverity
import pt.aguiarvieira.tromba.core.model.EditableProfile
import pt.aguiarvieira.tromba.core.model.EmailDomainBlock
import pt.aguiarvieira.tromba.core.model.FeaturedHashtag
import pt.aguiarvieira.tromba.core.model.IpBlock
import pt.aguiarvieira.tromba.core.model.IpSeverity
import pt.aguiarvieira.tromba.core.model.ManagedAccount
import pt.aguiarvieira.tromba.core.model.ManagedHashtag
import pt.aguiarvieira.tromba.core.model.Measure
import pt.aguiarvieira.tromba.core.model.ModerationReport
import pt.aguiarvieira.tromba.core.model.PostingDefaults
import pt.aguiarvieira.tromba.core.model.ProfileChange
import pt.aguiarvieira.tromba.core.model.ProfileField
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.model.QuotePolicy
import pt.aguiarvieira.tromba.core.model.Report
import pt.aguiarvieira.tromba.core.model.ServerCheck
import pt.aguiarvieira.tromba.core.model.ServerRule
import pt.aguiarvieira.tromba.core.model.StaffPermission

/** @param plain whether [OwnAccountDto.note] and its fields are plain text, as from the profile API. */
internal fun Mapping.editableProfile(dto: OwnAccountDto, plain: Boolean): EditableProfile {
    val source = dto.source
    val fields = if (plain || source == null) dto.fields else source.fields
    return EditableProfile(
        displayName = dto.displayName.orEmpty(),
        note = (if (plain || source == null) dto.note else source.note).orEmpty(),
        fields = fields.map { ProfileField(it.name, it.value) },
        avatarUrl = webUrl(dto.avatar)?.takeUnless(::isPlaceholder),
        headerUrl = webUrl(dto.header)?.takeUnless(::isPlaceholder),
        avatarDescription = dto.avatarDescription,
        headerDescription = dto.headerDescription,
        locked = dto.locked,
        bot = dto.bot,
        // Unset means the server's default, which is off.
        discoverable = dto.discoverable ?: source?.discoverable ?: false,
        indexable = dto.indexable ?: source?.indexable ?: false,
        hideCollections = dto.hideCollections ?: source?.hideCollections ?: false,
        showMedia = dto.showMedia,
        showMediaReplies = dto.showMediaReplies,
        showFeatured = dto.showFeatured
    )
}

/** Servers send a stand-in picture when there is none. */
private fun isPlaceholder(url: String) = url.endsWith("/missing.png")

/** @param maxFields as many as the server keeps, so that blank ones remove what was there. */
internal fun profileUpdate(change: ProfileChange, maxFields: Int) = ProfileUpdateDto(
    displayName = change.displayName,
    note = change.note,
    fields = change.fields?.let { fields ->
        val kept = fields.filter { it.name.isNotBlank() || it.value.isNotBlank() }
            .map { ProfileFieldDto(it.name.trim(), it.value.trim()) }
        kept + List((maxFields - kept.size).coerceAtLeast(0)) { ProfileFieldDto("", "") }
    },
    avatarDescription = change.avatarDescription,
    headerDescription = change.headerDescription,
    locked = change.locked,
    bot = change.bot,
    discoverable = change.discoverable,
    indexable = change.indexable,
    hideCollections = change.hideCollections,
    showMedia = change.showMedia,
    showMediaReplies = change.showMediaReplies,
    showFeatured = change.showFeatured
)

internal fun Mapping.postingDefaults(dto: OwnAccountDto): PostingDefaults {
    val source = dto.source
    return PostingDefaults(
        visibility = visibility(source?.privacy ?: "public"),
        sensitive = source?.sensitive ?: false,
        language = source?.language?.takeIf { it.isNotBlank() },
        quotePolicy = source?.quotePolicy?.let(::quotePolicy)
    )
}

private fun quotePolicy(value: String) = when (value) {
    "public" -> QuotePolicy.Public
    "followers" -> QuotePolicy.Followers
    else -> QuotePolicy.Nobody
}

internal fun quotePolicyName(policy: QuotePolicy) = when (policy) {
    QuotePolicy.Public -> "public"
    QuotePolicy.Followers -> "followers"
    QuotePolicy.Nobody -> "nobody"
}

internal fun featuredHashtag(dto: FeaturedTagDto) = FeaturedHashtag(dto.id, dto.name, dto.statusesCount.toInt())

/** Bit `n` of Mastodon's role permissions is the `n`th [StaffPermission]. */
internal fun permissions(role: RoleDto?): Set<StaffPermission> {
    val bits = role?.permissions ?: return emptySet()
    return StaffPermission.entries.filterTo(mutableSetOf()) { bits and (1L shl it.ordinal) != 0L }
}

internal fun Mapping.managedAccount(dto: AdminAccountDto): ManagedAccount {
    val account = dto.account
    val local = dto.domain.isNullOrBlank()
    val author = account?.let(this::author) ?: Author(
        id = ProfileId(dto.id),
        handle = if (local) "${dto.username}@$handleDomain" else "${dto.username}@${dto.domain}",
        displayName = dto.username,
        avatarUrl = null
    )
    return ManagedAccount(
        id = dto.id,
        author = author,
        domain = dto.domain?.takeIf { it.isNotBlank() },
        createdAt = instant(dto.createdAt) ?: Instant.DISTANT_PAST,
        email = dto.email,
        ip = dto.ip,
        // Remote accounts have none of these.
        confirmed = dto.confirmed ?: true,
        approved = dto.approved ?: true,
        disabled = dto.disabled ?: false,
        silenced = dto.silenced,
        suspended = dto.suspended,
        sensitized = dto.sensitized,
        role = dto.role?.name?.takeIf { it.isNotBlank() },
        locale = dto.locale,
        inviteRequest = dto.inviteRequest?.takeIf { it.isNotBlank() },
        noteHtml = account?.note.orEmpty(),
        posts = account?.statusesCount ?: 0,
        followers = account?.followersCount ?: 0,
        following = account?.followingCount ?: 0
    )
}

internal fun accountActionName(action: AccountAction) = when (action) {
    AccountAction.Warn -> "none"
    AccountAction.Sensitive -> "sensitive"
    AccountAction.Disable -> "disable"
    AccountAction.Silence -> "silence"
    AccountAction.Suspend -> "suspend"
}

internal fun Mapping.moderationReport(dto: AdminReportDto) = ModerationReport(
    id = dto.id,
    resolved = dto.actionTaken,
    reason = when (dto.category) {
        "spam" -> Report.Reason.Spam
        "legal" -> Report.Reason.Illegal
        "violation" -> Report.Reason.Rules
        else -> Report.Reason.Other
    },
    comment = dto.comment,
    forwarded = dto.forwarded,
    createdAt = instant(dto.createdAt) ?: Instant.DISTANT_PAST,
    reporter = managedAccount(dto.account),
    target = managedAccount(dto.targetAccount),
    assignedTo = dto.assignedAccount?.let { managedAccount(it) },
    resolvedBy = dto.actionTakenBy?.let { managedAccount(it) },
    posts = dto.statuses.map(this::post),
    rules = dto.rules.map { ServerRule(it.id, it.text) }
)

internal fun Mapping.domainBlock(dto: AdminDomainBlockDto) = DomainBlock(
    domain = dto.domain,
    severity = when (dto.severity) {
        "suspend" -> DomainSeverity.Suspend
        "noop" -> DomainSeverity.None
        else -> DomainSeverity.Silence
    },
    rejectMedia = dto.rejectMedia,
    rejectReports = dto.rejectReports,
    privateComment = dto.privateComment.orEmpty(),
    publicComment = dto.publicComment.orEmpty(),
    obfuscate = dto.obfuscate,
    id = dto.id,
    createdAt = instant(dto.createdAt)
)

internal fun domainBlockRequest(block: DomainBlock) = DomainBlockRequestDto(
    domain = block.domain.trim(),
    severity = when (block.severity) {
        DomainSeverity.None -> "noop"
        DomainSeverity.Silence -> "silence"
        DomainSeverity.Suspend -> "suspend"
    },
    rejectMedia = block.rejectMedia,
    rejectReports = block.rejectReports,
    privateComment = block.privateComment,
    publicComment = block.publicComment,
    obfuscate = block.obfuscate
)

internal fun Mapping.domainAllow(dto: AdminDomainAllowDto) =
    DomainAllow(dto.id, dto.domain, instant(dto.createdAt) ?: Instant.DISTANT_PAST)

internal fun Mapping.emailDomainBlock(dto: AdminEmailDomainBlockDto) =
    EmailDomainBlock(dto.id, dto.domain, instant(dto.createdAt) ?: Instant.DISTANT_PAST, dto.allowWithApproval)

internal fun Mapping.ipBlock(dto: AdminIpBlockDto) = IpBlock(
    ip = dto.ip,
    severity = when (dto.severity) {
        "sign_up_requires_approval" -> IpSeverity.SignUpRequiresApproval
        "no_access" -> IpSeverity.NoAccess
        else -> IpSeverity.SignUpBlock
    },
    comment = dto.comment.orEmpty(),
    expiresAt = instant(dto.expiresAt),
    id = dto.id,
    createdAt = instant(dto.createdAt)
)

internal fun ipSeverityName(severity: IpSeverity) = when (severity) {
    IpSeverity.SignUpRequiresApproval -> "sign_up_requires_approval"
    IpSeverity.SignUpBlock -> "sign_up_block"
    IpSeverity.NoAccess -> "no_access"
}

internal fun managedHashtag(dto: AdminTagDto) = ManagedHashtag(
    id = dto.id,
    name = dto.name,
    usable = dto.usable,
    trendable = dto.trendable,
    listable = dto.listable,
    requiresReview = dto.requiresReview,
    uses = dto.history.sumOf { it.uses }.toInt(),
    people = dto.history.sumOf { it.accounts }.toInt()
)

internal fun measure(dto: MeasureDto) = Measure(
    key = dto.key,
    total = dto.total,
    previous = dto.previousTotal?.toLongOrNull(),
    days = dto.data.map { it.value }
)

internal fun dimension(dto: DimensionDto) = Dimension(
    key = dto.key,
    shares = dto.data.map { DimensionShare(it.key, it.humanKey ?: it.key, it.value, it.humanValue) }
)

internal fun Mapping.cohort(dto: CohortDto): Cohort? {
    val period = instant(dto.period) ?: return null
    val first = dto.data.firstOrNull() ?: return null
    return Cohort(period, signUps = first.value, rates = dto.data.map { it.rate })
}

internal fun Mapping.serverCheck(dto: ServerCheckDto) = ServerCheck(
    key = dto.key,
    status = when (dto.status) {
        "ok" -> CheckStatus.Ok
        "pending", "running", "unprocessed" -> CheckStatus.Pending
        "error" -> CheckStatus.Failed
        else -> CheckStatus.Unknown
    },
    severity = when (dto.severity) {
        "warning" -> CheckSeverity.Warning
        "suggestion" -> CheckSeverity.Suggestion
        else -> CheckSeverity.Critical
    },
    title = dto.title ?: dto.key,
    explanation = dto.explanation?.let(::plainText)?.takeIf { it.isNotBlank() },
    setupUrl = webUrl(dto.setupUrl),
    ignored = dto.ignored
)

/** Explanations may hold a little HTML. */
private fun plainText(html: String) = html.replace(TAG, "").replace("&amp;", "&").replace("&lt;", "<")
    .replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").trim()

private val TAG = Regex("<[^>]*>")
