package pt.aguiarvieira.tromba.backend.api

import pt.aguiarvieira.tromba.core.model.AccountAction
import pt.aguiarvieira.tromba.core.model.AccountOrigin
import pt.aguiarvieira.tromba.core.model.AccountStatus
import pt.aguiarvieira.tromba.core.model.AccountUndo
import pt.aguiarvieira.tromba.core.model.Author
import pt.aguiarvieira.tromba.core.model.Cohort
import pt.aguiarvieira.tromba.core.model.Cursor
import pt.aguiarvieira.tromba.core.model.Dimension
import pt.aguiarvieira.tromba.core.model.DomainAllow
import pt.aguiarvieira.tromba.core.model.DomainBlock
import pt.aguiarvieira.tromba.core.model.EditableProfile
import pt.aguiarvieira.tromba.core.model.EmailDomainBlock
import pt.aguiarvieira.tromba.core.model.FeaturedHashtag
import pt.aguiarvieira.tromba.core.model.IpBlock
import pt.aguiarvieira.tromba.core.model.ManagedAccount
import pt.aguiarvieira.tromba.core.model.ManagedHashtag
import pt.aguiarvieira.tromba.core.model.Measure
import pt.aguiarvieira.tromba.core.model.ModerationReport
import pt.aguiarvieira.tromba.core.model.Page
import pt.aguiarvieira.tromba.core.model.PostingDefaults
import pt.aguiarvieira.tromba.core.model.ProfileChange
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.model.ProfilePicture
import pt.aguiarvieira.tromba.core.model.RelationshipGroup
import pt.aguiarvieira.tromba.core.model.ServerCheck
import pt.aguiarvieira.tromba.core.model.TrendCandidate
import pt.aguiarvieira.tromba.core.model.TrendKind

/** The reader's own account, as the server's settings pages show it. Every call throws only [BackendException]. */
public interface AccountManagement {
    public suspend fun profile(): EditableProfile

    public suspend fun saveProfile(change: ProfileChange): EditableProfile

    /** @param upload null to remove the picture. */
    public suspend fun setPicture(picture: ProfilePicture, upload: Upload?): EditableProfile

    public suspend fun postingDefaults(): PostingDefaults

    public suspend fun savePostingDefaults(defaults: PostingDefaults)

    public suspend fun featuredHashtags(): List<FeaturedHashtag>

    /** Hashtags the reader used recently and has not featured yet. */
    public suspend fun suggestedHashtags(): List<String>

    /** @param name without the `#`. */
    public suspend fun featureHashtag(name: String): FeaturedHashtag

    public suspend fun unfeatureHashtag(id: String)

    /** People the reader recommends on their profile. */
    public suspend fun endorsements(): List<Author>

    public suspend fun unendorse(person: ProfileId)

    public suspend fun people(group: RelationshipGroup, cursor: Cursor? = null): Page<Author>

    /** Makes someone stop following the reader. */
    public suspend fun removeFollower(person: ProfileId)

    /** Servers the reader blocked as a whole. */
    public suspend fun blockedDomains(cursor: Cursor? = null): Page<String>

    public suspend fun unblockDomain(domain: String)
}

/**
 * Moderation and administration. The server refuses with [BackendException.Rejected] what the reader's role does not
 * allow, or everything when this sign-in was not given the permission: see [Capabilities.administration].
 */
public interface ServerAdministration {
    /** @param query part of a username, or null for all. */
    public suspend fun accounts(
        origin: AccountOrigin,
        status: AccountStatus?,
        query: String?,
        cursor: Cursor? = null
    ): Page<ManagedAccount>

    public suspend fun account(id: String): ManagedAccount

    /**
     * @param report the report this answers, which it then resolves.
     * @param notify whether to tell the person by email.
     */
    public suspend fun act(account: String, action: AccountAction, text: String, report: String?, notify: Boolean)

    public suspend fun undo(account: String, undo: AccountUndo)

    public suspend fun reports(resolved: Boolean, cursor: Cursor? = null): Page<ModerationReport>

    public suspend fun report(id: String): ModerationReport

    public suspend fun assignReport(id: String, toSelf: Boolean): ModerationReport

    public suspend fun resolveReport(id: String, resolved: Boolean): ModerationReport

    public suspend fun domainBlocks(cursor: Cursor? = null): Page<DomainBlock>

    /** Adds [block], or changes it when it has an ID. Only the severity, options and comments can change. */
    public suspend fun saveDomainBlock(block: DomainBlock): DomainBlock

    public suspend fun deleteDomainBlock(id: String)

    public suspend fun domainAllows(cursor: Cursor? = null): Page<DomainAllow>

    public suspend fun allowDomain(domain: String): DomainAllow

    public suspend fun deleteDomainAllow(id: String)

    public suspend fun emailDomainBlocks(cursor: Cursor? = null): Page<EmailDomainBlock>

    public suspend fun blockEmailDomain(domain: String, allowWithApproval: Boolean): EmailDomainBlock

    public suspend fun deleteEmailDomainBlock(id: String)

    public suspend fun ipBlocks(cursor: Cursor? = null): Page<IpBlock>

    /** Adds [block], or changes it when it has an ID. */
    public suspend fun saveIpBlock(block: IpBlock): IpBlock

    public suspend fun deleteIpBlock(id: String)

    public suspend fun hashtags(cursor: Cursor? = null): Page<ManagedHashtag>

    public suspend fun saveHashtag(hashtag: ManagedHashtag): ManagedHashtag

    public suspend fun trends(kind: TrendKind, cursor: Cursor? = null): Page<TrendCandidate>

    public suspend fun reviewTrend(kind: TrendKind, id: String, approve: Boolean)

    /** Day by day, over the last [days] days. */
    public suspend fun measures(keys: List<String>, days: Int): List<Measure>

    public suspend fun dimensions(keys: List<String>, days: Int, limit: Int): List<Dimension>

    /** Month by month, over the last [months] months. */
    public suspend fun retention(months: Int): List<Cohort>

    public suspend fun serverChecks(): List<ServerCheck>
}

/** Pages of the server's website, for what apps cannot change through its API. */
public enum class WebPage {
    Verification,
    Appearance,
    EmailNotifications,
    OtherPreferences,
    SeveredRelationships,
    StatusesCleanup,
    AccountSettings,
    TwoFactor,
    AuthorizedApps,
    Import,
    Export,
    Invites,
    Development,
    FollowRecommendations,
    Appeals,
    AdminInvites,
    UsernameRules,
    WarningPresets,
    AuditLog,
    Instances,
    ServerSettings,
    TermsOfService,
    Rules,
    Roles,
    Announcements,
    EmailSubscriptions,
    CustomEmojis,
    Webhooks,
    Relays,
    Sidekiq,
    PgHero
}
