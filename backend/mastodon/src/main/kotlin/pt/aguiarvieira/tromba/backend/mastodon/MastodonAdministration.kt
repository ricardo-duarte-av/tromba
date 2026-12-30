package pt.aguiarvieira.tromba.backend.mastodon

import io.ktor.http.HttpMethod
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.serialization.json.JsonObject
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.backend.api.ServerAdministration
import pt.aguiarvieira.tromba.core.model.AccountAction
import pt.aguiarvieira.tromba.core.model.AccountOrigin
import pt.aguiarvieira.tromba.core.model.AccountStatus
import pt.aguiarvieira.tromba.core.model.AccountUndo
import pt.aguiarvieira.tromba.core.model.Cohort
import pt.aguiarvieira.tromba.core.model.Cursor
import pt.aguiarvieira.tromba.core.model.Dimension
import pt.aguiarvieira.tromba.core.model.DomainAllow
import pt.aguiarvieira.tromba.core.model.DomainBlock
import pt.aguiarvieira.tromba.core.model.EmailDomainBlock
import pt.aguiarvieira.tromba.core.model.IpBlock
import pt.aguiarvieira.tromba.core.model.ManagedAccount
import pt.aguiarvieira.tromba.core.model.ManagedHashtag
import pt.aguiarvieira.tromba.core.model.Measure
import pt.aguiarvieira.tromba.core.model.ModerationReport
import pt.aguiarvieira.tromba.core.model.Page
import pt.aguiarvieira.tromba.core.model.ServerCheck
import pt.aguiarvieira.tromba.core.model.TrendCandidate
import pt.aguiarvieira.tromba.core.model.TrendKind

internal class MastodonAdministration(private val api: MastodonApi, private val mapping: Mapping) :
    ServerAdministration {
    override suspend fun accounts(
        origin: AccountOrigin,
        status: AccountStatus?,
        query: String?,
        cursor: Cursor?
    ): Page<ManagedAccount> = api.page<AdminAccountDto, ManagedAccount>(
        "api/v2/admin/accounts",
        cursor,
        block = {
            url.parameters["origin"] = if (origin == AccountOrigin.Local) "local" else "remote"
            status?.let { url.parameters["status"] = it.name.lowercase() }
            query?.trim()?.removePrefix("@")?.takeIf { it.isNotEmpty() }?.let { text ->
                // A handle of another server searches its accounts there.
                val domain = text.substringAfter('@', "")
                url.parameters["username"] = text.substringBefore('@')
                if (domain.isNotEmpty()) url.parameters["by_domain"] = domain
            }
        },
        map = { mapping.managedAccount(it) }
    )

    override suspend fun account(id: String): ManagedAccount =
        mapping.managedAccount(api.get<AdminAccountDto>("api/v1/admin/accounts/$id"))

    override suspend fun act(account: String, action: AccountAction, text: String, report: String?, notify: Boolean) {
        val body = AccountActionDto(accountActionName(action), text.ifBlank { null }, report, notify)
        api.send(HttpMethod.Post, "api/v1/admin/accounts/$account/action") { jsonBody(body) }
    }

    override suspend fun undo(account: String, undo: AccountUndo) {
        val path = "api/v1/admin/accounts/$account"
        when (undo) {
            AccountUndo.Delete -> api.send(HttpMethod.Delete, path)
            else -> api.send(HttpMethod.Post, "$path/${undo.name.lowercase()}")
        }
    }

    override suspend fun reports(resolved: Boolean, cursor: Cursor?): Page<ModerationReport> =
        api.page<AdminReportDto, ModerationReport>(
            "api/v1/admin/reports",
            cursor,
            block = { if (resolved) url.parameters["resolved"] = "true" },
            map = { mapping.moderationReport(it) }
        )

    override suspend fun report(id: String): ModerationReport =
        mapping.moderationReport(api.get<AdminReportDto>("api/v1/admin/reports/$id"))

    override suspend fun assignReport(id: String, toSelf: Boolean): ModerationReport =
        reportAction(id, if (toSelf) "assign_to_self" else "unassign")

    override suspend fun resolveReport(id: String, resolved: Boolean): ModerationReport =
        reportAction(id, if (resolved) "resolve" else "reopen")

    private suspend fun reportAction(id: String, action: String) =
        mapping.moderationReport(api.call<AdminReportDto>(HttpMethod.Post, "api/v1/admin/reports/$id/$action").first)

    override suspend fun domainBlocks(cursor: Cursor?): Page<DomainBlock> =
        api.page<AdminDomainBlockDto, DomainBlock>("api/v1/admin/domain_blocks", cursor) { mapping.domainBlock(it) }

    override suspend fun saveDomainBlock(block: DomainBlock): DomainBlock {
        val id = block.id
        val (saved) = api.call<AdminDomainBlockDto>(
            if (id == null) HttpMethod.Post else HttpMethod.Put,
            if (id == null) "api/v1/admin/domain_blocks" else "api/v1/admin/domain_blocks/$id"
        ) { jsonBody(domainBlockRequest(block)) }
        return mapping.domainBlock(saved)
    }

    override suspend fun deleteDomainBlock(id: String) = api.send(HttpMethod.Delete, "api/v1/admin/domain_blocks/$id")

    override suspend fun domainAllows(cursor: Cursor?): Page<DomainAllow> =
        api.page<AdminDomainAllowDto, DomainAllow>("api/v1/admin/domain_allows", cursor) { mapping.domainAllow(it) }

    override suspend fun allowDomain(domain: String): DomainAllow = mapping.domainAllow(
        api.call<AdminDomainAllowDto>(HttpMethod.Post, "api/v1/admin/domain_allows") {
            jsonBody(DomainDto(domain.trim()))
        }.first
    )

    override suspend fun deleteDomainAllow(id: String) = api.send(HttpMethod.Delete, "api/v1/admin/domain_allows/$id")

    override suspend fun emailDomainBlocks(cursor: Cursor?): Page<EmailDomainBlock> =
        api.page<AdminEmailDomainBlockDto, EmailDomainBlock>("api/v1/admin/email_domain_blocks", cursor) {
            mapping.emailDomainBlock(it)
        }

    override suspend fun blockEmailDomain(domain: String, allowWithApproval: Boolean): EmailDomainBlock =
        mapping.emailDomainBlock(
            api.call<AdminEmailDomainBlockDto>(HttpMethod.Post, "api/v1/admin/email_domain_blocks") {
                jsonBody(EmailDomainBlockRequestDto(domain.trim(), allowWithApproval))
            }.first
        )

    override suspend fun deleteEmailDomainBlock(id: String) =
        api.send(HttpMethod.Delete, "api/v1/admin/email_domain_blocks/$id")

    override suspend fun ipBlocks(cursor: Cursor?): Page<IpBlock> =
        api.page<AdminIpBlockDto, IpBlock>("api/v1/admin/ip_blocks", cursor) { mapping.ipBlock(it) }

    override suspend fun saveIpBlock(block: IpBlock): IpBlock {
        val id = block.id
        val expiresIn = block.expiresAt?.let { (it - Clock.System.now()).inWholeSeconds.coerceAtLeast(1) }
        val body = IpBlockRequestDto(block.ip.trim(), ipSeverityName(block.severity), block.comment, expiresIn)
        val (saved) = api.call<AdminIpBlockDto>(
            if (id == null) HttpMethod.Post else HttpMethod.Put,
            if (id == null) "api/v1/admin/ip_blocks" else "api/v1/admin/ip_blocks/$id"
        ) { jsonBody(body) }
        return mapping.ipBlock(saved)
    }

    override suspend fun deleteIpBlock(id: String) = api.send(HttpMethod.Delete, "api/v1/admin/ip_blocks/$id")

    override suspend fun hashtags(cursor: Cursor?): Page<ManagedHashtag> =
        api.page<AdminTagDto, ManagedHashtag>("api/v1/admin/tags", cursor) { managedHashtag(it) }

    override suspend fun saveHashtag(hashtag: ManagedHashtag): ManagedHashtag = managedHashtag(
        api.call<AdminTagDto>(HttpMethod.Put, "api/v1/admin/tags/${hashtag.id}") {
            jsonBody(TagUpdateDto(hashtag.usable, hashtag.trendable, hashtag.listable))
        }.first
    )

    override suspend fun trends(kind: TrendKind, cursor: Cursor?): Page<TrendCandidate> =
        api.page<JsonObject, TrendCandidate>("api/v1/admin/trends/${kind.path}", cursor) { item ->
            val review = mastodonJson.decodeFromJsonElement(TrendRequiresReviewDto.serializer(), item)
            when (kind) {
                TrendKind.Posts -> TrendCandidate.OfPost(
                    mapping.post(mastodonJson.decodeFromJsonElement(StatusDto.serializer(), item)),
                    review.requiresReview
                )

                TrendKind.Hashtags -> TrendCandidate.OfHashtag(
                    managedHashtag(mastodonJson.decodeFromJsonElement(AdminTagDto.serializer(), item))
                )

                TrendKind.Links -> mapping.card(mastodonJson.decodeFromJsonElement(CardDto.serializer(), item))
                    ?.let { TrendCandidate.OfLink(review.id, it, review.requiresReview) }
            }
        }

    override suspend fun reviewTrend(kind: TrendKind, id: String, approve: Boolean) = api.send(
        HttpMethod.Post,
        "api/v1/admin/trends/${kind.path}/$id/${if (approve) "approve" else "reject"}"
    )

    private val TrendKind.path
        get() = when (this) {
            TrendKind.Posts -> "statuses"
            TrendKind.Hashtags -> "tags"
            TrendKind.Links -> "links"
        }

    override suspend fun measures(keys: List<String>, days: Int): List<Measure> {
        val (start, end) = range(days)
        return api.call<List<MeasureDto>>(HttpMethod.Post, "api/v1/admin/measures") {
            jsonBody(MetricsRequestDto(keys, start, end))
        }.first.map(::measure)
    }

    override suspend fun dimensions(keys: List<String>, days: Int, limit: Int): List<Dimension> {
        val (start, end) = range(days)
        return api.call<List<DimensionDto>>(HttpMethod.Post, "api/v1/admin/dimensions") {
            jsonBody(MetricsRequestDto(keys, start, end, limit))
        }.first.map(::dimension)
    }

    override suspend fun retention(months: Int): List<Cohort> {
        val (start, end) = range(months * DAYS_PER_MONTH)
        return api.call<List<CohortDto>>(HttpMethod.Post, "api/v1/admin/retention") {
            jsonBody(RetentionRequestDto(start, end, "month"))
        }.first.mapNotNull { mapping.cohort(it) }
    }

    /** From [days] ago until today, as the server's dates. */
    private fun range(days: Int): Pair<String, String> {
        val now = Clock.System.now()
        return date(now - (days - 1).days) to date(now)
    }

    /** ISO 8601 in UTC starts with the date. */
    private fun date(instant: Instant) = instant.toString().substringBefore('T')

    override suspend fun serverChecks(): List<ServerCheck> = try {
        api.get<List<ServerCheckDto>>("api/v2/admin/server_checks").map { mapping.serverCheck(it) }
    } catch (_: BackendException.NotFound) {
        // Before Mastodon 5, checks only show on the dashboard of the website.
        emptyList()
    }

    private companion object {
        const val DAYS_PER_MONTH = 31
    }
}
