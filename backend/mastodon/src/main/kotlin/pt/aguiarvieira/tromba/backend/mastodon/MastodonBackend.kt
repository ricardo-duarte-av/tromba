package pt.aguiarvieira.tromba.backend.mastodon

import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.forms.ChannelProvider
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.appendPathSegments
import io.ktor.http.contentType
import io.ktor.http.formUrlEncode
import io.ktor.http.parseQueryString
import io.ktor.http.quote
import io.ktor.utils.io.jvm.javaio.toByteReadChannel
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import pt.aguiarvieira.tromba.backend.api.AccountManagement
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.backend.api.BackendFactory
import pt.aguiarvieira.tromba.backend.api.Capabilities
import pt.aguiarvieira.tromba.backend.api.Credentials
import pt.aguiarvieira.tromba.backend.api.FediverseBackend
import pt.aguiarvieira.tromba.backend.api.PushSubscription
import pt.aguiarvieira.tromba.backend.api.ServerAdministration
import pt.aguiarvieira.tromba.backend.api.Upload
import pt.aguiarvieira.tromba.backend.api.WebPage
import pt.aguiarvieira.tromba.core.model.Author
import pt.aguiarvieira.tromba.core.model.Cursor
import pt.aguiarvieira.tromba.core.model.Filter
import pt.aguiarvieira.tromba.core.model.Hashtag
import pt.aguiarvieira.tromba.core.model.LinkCard
import pt.aguiarvieira.tromba.core.model.NewPost
import pt.aguiarvieira.tromba.core.model.NotificationGroup
import pt.aguiarvieira.tromba.core.model.Page
import pt.aguiarvieira.tromba.core.model.PersonList
import pt.aguiarvieira.tromba.core.model.Poll
import pt.aguiarvieira.tromba.core.model.Post
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.core.model.PostMark
import pt.aguiarvieira.tromba.core.model.PostSource
import pt.aguiarvieira.tromba.core.model.PostThread
import pt.aguiarvieira.tromba.core.model.Profile
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.model.Relationship
import pt.aguiarvieira.tromba.core.model.RelationshipChange
import pt.aguiarvieira.tromba.core.model.Report
import pt.aguiarvieira.tromba.core.model.SearchKind
import pt.aguiarvieira.tromba.core.model.SearchResults
import pt.aguiarvieira.tromba.core.model.ServerHost
import pt.aguiarvieira.tromba.core.model.ServerRule
import pt.aguiarvieira.tromba.core.model.StaffPermission
import pt.aguiarvieira.tromba.core.model.TimelineItem
import pt.aguiarvieira.tromba.core.model.TimelineSource
import pt.aguiarvieira.tromba.core.model.TimelineSource.ProfilePosts.Filter as PostFilter
import pt.aguiarvieira.tromba.core.model.Visibility
import pt.aguiarvieira.tromba.core.model.allows

/** Creates backends that share one HTTP engine. */
public class MastodonBackendFactory(httpClient: HttpClient) : BackendFactory {
    private val client = mastodonClient(httpClient)

    override fun create(credentials: Credentials): FediverseBackend = MastodonBackend(client, credentials)
}

internal class MastodonBackend(private val client: HttpClient, private val credentials: Credentials) :
    FediverseBackend {
    private val mapping = Mapping(credentials.handleDomain)

    override suspend fun capabilities(): Capabilities {
        val instance = try {
            get<InstanceDto>("api/v2/instance")
        } catch (_: BackendException.NotFound) {
            olderInstance()
        }
        val feeds = instance.configuration.timelinesAccess.liveFeeds
        val preferences = preferences()
        val granted = permissions(role())
        // Mastodon lets everyone invite people by default. That alone makes nobody staff.
        val staff = granted - setOf(StaffPermission.InviteUsers, StaffPermission.InviteBypassApproval)
        return Capabilities(
            localTimeline = feeds.local != DISABLED,
            federatedTimeline = feeds.remote != DISABLED,
            filters = hasFilters(),
            blurFilters = instance.apiVersions.mastodon >= BLUR_FILTERS_VERSION,
            pushKey = pushKey(instance),
            posting = mapping.postingRules(instance.configuration, preferences),
            reading = mapping.readingDefaults(preferences),
            staff = staff,
            administration = staff.isNotEmpty() && mayAdminister(),
            invites = granted.allows(StaffPermission.InviteUsers)
        )
    }

    private suspend fun role(): RoleDto? = try {
        get<RoleOnlyDto>("api/v1/accounts/verify_credentials").role
    } catch (_: BackendException.NotFound) {
        null
    }

    /** Whether this sign-in was given the permission. Servers before Mastodon 4.3 do not say, so it has to be tried. */
    private suspend fun mayAdminister(): Boolean {
        val scopes = try {
            get<AppScopesDto>("api/v1/apps/verify_credentials").scopes
        } catch (_: BackendException) {
            null
        }
        if (scopes != null) return scopes.any { it == "admin:read" || it.startsWith("admin:read:") }
        return try {
            getWithResponse<String>("api/v1/admin/accounts") { url.parameters["limit"] = "1" }
            true
        } catch (_: BackendException) {
            false
        }
    }

    private val api = MastodonApi(client, credentials)

    override val accountManagement: AccountManagement = MastodonAccountManagement(api, mapping)

    override val administration: ServerAdministration = MastodonAdministration(api, mapping)

    override fun webPage(page: WebPage): String {
        val path = when (page) {
            WebPage.Verification -> "settings/verification"
            WebPage.Appearance -> "settings/preferences/appearance"
            WebPage.EmailNotifications -> "settings/preferences/notifications"
            WebPage.OtherPreferences -> "settings/preferences/other"
            WebPage.SeveredRelationships -> "severed_relationships"
            WebPage.StatusesCleanup -> "statuses_cleanup"
            WebPage.AccountSettings -> "auth/edit"
            WebPage.TwoFactor -> "settings/two_factor_authentication_methods"
            WebPage.AuthorizedApps -> "oauth/authorized_applications"
            WebPage.Import -> "settings/imports"
            WebPage.Export -> "settings/export"
            WebPage.Invites -> "invites"
            WebPage.Development -> "settings/applications"
            WebPage.FollowRecommendations -> "admin/follow_recommendations"
            WebPage.Appeals -> "admin/disputes/appeals"
            WebPage.AdminInvites -> "admin/invites"
            WebPage.UsernameRules -> "admin/username_blocks"
            WebPage.WarningPresets -> "admin/warning_presets"
            WebPage.AuditLog -> "admin/action_logs"
            WebPage.Instances -> "admin/instances"
            WebPage.ServerSettings -> "admin/settings/branding"
            WebPage.TermsOfService -> "admin/terms_of_service"
            WebPage.Rules -> "admin/rules"
            WebPage.Roles -> "admin/roles"
            WebPage.Announcements -> "admin/announcements"
            WebPage.EmailSubscriptions -> "admin/email_subscriptions"
            WebPage.CustomEmojis -> "admin/custom_emojis"
            WebPage.Webhooks -> "admin/webhooks"
            WebPage.Relays -> "admin/relays"
            WebPage.Sidekiq -> "sidekiq"
            WebPage.PgHero -> "pghero"
        }
        return "https://${credentials.host.value}/$path"
    }

    /** Has the same limits, but no way to say that feeds are turned off. */
    private suspend fun olderInstance(): InstanceDto = try {
        get("api/v1/instance")
    } catch (_: BackendException.NotFound) {
        InstanceDto()
    }

    private suspend fun hasFilters(): Boolean = try {
        get<String>("api/v2/filters")
        true
    } catch (_: BackendException.NotFound) {
        false
    } catch (_: BackendException) {
        // It exists, or this is only a hiccup. The screen has its own way to show errors.
        true
    }

    /** Servers before Mastodon 4.3, and some others, only tell the app itself. */
    private suspend fun pushKey(instance: InstanceDto): String? {
        fun valid(key: String?) = key?.trimEnd('=')?.takeIf(VAPID_KEY::matches)
        return valid(instance.configuration.vapid.publicKey) ?: try {
            valid(get<ApplicationDto>("api/v1/apps/verify_credentials").vapidKey)
        } catch (_: BackendException) {
            null
        }
    }

    private suspend fun preferences(): PreferencesDto = try {
        get<PreferencesDto>("api/v1/preferences")
    } catch (_: BackendException) {
        // Not every server has preferences, and posting works without them.
        PreferencesDto()
    }

    override suspend fun ownProfile(): Profile = mapping.profile(get("api/v1/accounts/verify_credentials"))

    override suspend fun profile(id: ProfileId): Profile = mapping.profile(get("api/v1/accounts/${id.value}"))

    override suspend fun timeline(source: TimelineSource, cursor: Cursor?): Page<TimelineItem> = try {
        load(source, cursor)
    } catch (e: BackendException.Offline) {
        // GoToSocial breaks the connection when asked for the posts of a list with nobody in it.
        if (source !is TimelineSource.Listed || listMembers(source.list).isNotEmpty()) throw e
        Page(emptyList(), next = null)
    }

    private suspend fun load(source: TimelineSource, cursor: Cursor?): Page<TimelineItem> {
        val path = when (source) {
            TimelineSource.Home -> "api/v1/timelines/home"
            TimelineSource.Local, TimelineSource.Federated -> "api/v1/timelines/public"
            TimelineSource.Trending -> "api/v1/trends/statuses"
            is TimelineSource.Listed -> "api/v1/timelines/list/${source.list}"
            is TimelineSource.Tagged -> "api/v1/timelines/tag/${source.hashtag}"
            is TimelineSource.ProfilePosts -> "api/v1/accounts/${source.id.value}/statuses"
        }
        val (statuses, response) = getWithResponse<List<StatusDto>>(path) {
            url.parameters["limit"] = PAGE_SIZE
            when (source) {
                TimelineSource.Local -> url.parameters["local"] = "true"

                is TimelineSource.ProfilePosts -> when (source.filter) {
                    PostFilter.Posts -> url.parameters["exclude_replies"] = "true"
                    PostFilter.PostsAndReplies -> Unit
                    PostFilter.Media -> url.parameters["only_media"] = "true"
                }

                else -> Unit
            }
            startAt(cursor)
        }
        prepare(statuses)
        return Page(statuses.map(mapping::timelineItem), response.nextCursor())
    }

    override suspend fun thread(id: PostId): PostThread = coroutineScope {
        val post = async { get<StatusDto>("api/v1/statuses/${id.value}") }
        val context = async { get<ContextDto>("api/v1/statuses/${id.value}/context") }
        prepare(context.await().run { ancestors + descendants } + post.await())
        PostThread(
            ancestors = context.await().ancestors.map(mapping::post),
            post = mapping.post(post.await()),
            descendants = context.await().descendants.map(mapping::post)
        )
    }

    /** Asks for the server's emojis, once, if a reaction to these posts needs one. Without them it shows the name. */
    private suspend fun prepare(statuses: List<StatusDto>) {
        if (mapping.serverEmojis != null || statuses.none(mapping::needsServerEmojis)) return
        try {
            mapping.serverEmojis = mapping.serverEmojis(get("api/v1/custom_emojis"))
        } catch (_: BackendException) {
            // Asked again with the next posts.
        }
    }

    override suspend fun upload(file: Upload): String {
        var media = post<MediaDto>("api/v2/media") {
            timeout { requestTimeoutMillis = UPLOAD_TIMEOUT }
            val headers = Headers.build {
                append(HttpHeaders.ContentType, file.mimeType)
                append(HttpHeaders.ContentDisposition, "filename=${file.name.quote()}")
            }
            val content = ChannelProvider(file.size) { file.open().toByteReadChannel() }
            setBody(MultiPartFormDataContent(formData { append("file", content, headers) }))
        }
        // Video and audio are processed in the background. Until that is done they have no URL and cannot be posted.
        repeat(PROCESSING_ATTEMPTS) {
            if (media.url != null) return media.id
            delay(PROCESSING_INTERVAL)
            media = get<MediaDto>("api/v1/media/${media.id}")
        }
        throw BackendException.Unexpected("The server did not finish processing the file")
    }

    override suspend fun publish(post: NewPost, attemptKey: String): Post {
        post.media.filter { it.description.isNotEmpty() }.forEach { media ->
            client.fetch<String> {
                method = HttpMethod.Put
                serverUrl(credentials.host, "api/v1/media/${media.id}")
                bearerAuth(credentials.accessToken)
                jsonBody(DescriptionDto(media.description))
            }
        }
        val body = mapping.newPost(post)
        return mapping.post(
            post<StatusDto>("api/v1/statuses") {
                header("Idempotency-Key", attemptKey)
                jsonBody(body)
            }
        )
    }

    override suspend fun source(id: PostId): PostSource =
        get<StatusSourceDto>("api/v1/statuses/${id.value}/source").run { PostSource(text, spoilerText) }

    override suspend fun edit(id: PostId, post: NewPost): Post {
        val body = mapping.edit(post)
        return mapping.post(
            client.fetch<StatusDto> {
                method = HttpMethod.Put
                serverUrl(credentials.host, "api/v1/statuses/${id.value}")
                bearerAuth(credentials.accessToken)
                jsonBody(body)
            }.first
        )
    }

    override suspend fun delete(id: PostId) {
        client.fetch<String> {
            method = HttpMethod.Delete
            serverUrl(credentials.host, "api/v1/statuses/${id.value}")
            bearerAuth(credentials.accessToken)
        }
    }

    override suspend fun mark(id: PostId, mark: PostMark, on: Boolean) {
        val action = when (mark) {
            PostMark.Favourite -> if (on) "favourite" else "unfavourite"
            PostMark.Boost -> if (on) "reblog" else "unreblog"
            PostMark.Bookmark -> if (on) "bookmark" else "unbookmark"
        }
        // The answer is ignored: Mastodon undoes marks in the background, so it can still hold the old counts.
        post<String>("api/v1/statuses/${id.value}/$action")
    }

    override suspend fun vote(pollId: String, choices: List<Int>): Poll =
        mapping.poll(post("api/v1/polls/$pollId/votes") { jsonBody(VoteDto(choices)) })

    override suspend fun relationship(id: ProfileId): Relationship {
        val (relationships, _) = getWithResponse<List<RelationshipDto>>("api/v1/accounts/relationships") {
            url.parameters["id[]"] = id.value
        }
        return mapping.relationship(relationships.firstOrNull() ?: throw BackendException.NotFound())
    }

    override suspend fun change(id: ProfileId, change: RelationshipChange, on: Boolean): Relationship {
        val action = when (change) {
            RelationshipChange.Follow -> if (on) "follow" else "unfollow"
            RelationshipChange.Mute -> if (on) "mute" else "unmute"
            RelationshipChange.Block -> if (on) "block" else "unblock"
        }
        return mapping.relationship(post("api/v1/accounts/${id.value}/$action"))
    }

    override suspend fun report(report: Report) {
        val body = ReportDto(
            accountId = report.person.value,
            statusIds = report.posts.map { it.value },
            comment = report.comment,
            forward = report.forward,
            category = when (report.reason) {
                Report.Reason.Spam -> "spam"
                Report.Reason.Illegal -> "legal"
                Report.Reason.Rules -> "violation"
                Report.Reason.Other -> "other"
            },
            ruleIds = report.rules
        )
        post<String>("api/v1/reports") { jsonBody(body) }
    }

    override suspend fun rules(): List<ServerRule> =
        orEmpty { get<List<RuleDto>>("api/v1/instance/rules").map { ServerRule(it.id, it.text) } }

    override suspend fun notifications(mentionsOnly: Boolean, cursor: Cursor?): Page<NotificationGroup> {
        val query: HttpRequestBuilder.() -> Unit = {
            url.parameters["limit"] = PAGE_SIZE
            if (mentionsOnly) url.parameters["types[]"] = "mention"
            startAt(cursor)
        }
        return try {
            val (groups, response) = getWithResponse<NotificationGroupsDto>("api/v2/notifications", query)
            prepare(groups.statuses)
            Page(mapping.notifications(groups), response.nextCursor())
        } catch (_: BackendException.NotFound) {
            // Before Mastodon 4.3, and on most other servers.
            val (single, response) = getWithResponse<List<NotificationDto>>("api/v1/notifications", query)
            prepare(single.mapNotNull { it.status })
            Page(single.mapNotNull(mapping::notification), response.nextCursor())
        }
    }

    override suspend fun unreadNotifications(mentionsOnly: Boolean): Int? = try {
        getWithResponse<UnreadCountDto>("api/v2/notifications/unread_count") {
            if (mentionsOnly) url.parameters["types[]"] = "mention"
        }.first.count
    } catch (_: BackendException.NotFound) {
        null
    }

    override suspend fun markNotificationsRead(newestId: String) {
        post<String>("api/v1/markers") { jsonBody(MarkersDto(MarkersDto.MarkerDto(newestId))) }
    }

    override suspend fun pushTo(subscription: PushSubscription?): Boolean {
        if (subscription != null) {
            val body = PushDto(
                PushDto.SubscriptionDto(
                    subscription.endpoint,
                    PushDto.KeysDto(subscription.publicKey, subscription.auth),
                    standard = true
                ),
                PushDto.DataDto(policy = "all", alerts = Mapping.NOTIFICATIONS.keys.associateWith { true })
            )
            val accepted = post<PushAcceptedDto>("api/v1/push/subscription") { jsonBody(body) }
            // Without a key to sign with, Mastodon takes the subscription but every push fails.
            if (!accepted.serverKey.isNullOrBlank()) return true
        }
        client.fetch<String> {
            method = HttpMethod.Delete
            serverUrl(credentials.host, "api/v1/push/subscription")
            bearerAuth(credentials.accessToken)
        }
        return false
    }

    override suspend fun answerFollowRequest(from: ProfileId, accept: Boolean): Relationship {
        val answer = if (accept) "authorize" else "reject"
        return mapping.relationship(post("api/v1/follow_requests/${from.value}/$answer"))
    }

    override suspend fun search(query: String, resolve: Boolean): SearchResults {
        val (found) = getWithResponse<SearchDto>("api/v2/search") {
            url.parameters["q"] = query
            url.parameters["resolve"] = resolve.toString()
            url.parameters["limit"] = SEARCH_PAGE.toString()
        }
        return found.toResults()
    }

    override suspend fun searchMore(query: String, kind: SearchKind, skip: Int): SearchResults {
        val (found) = getWithResponse<SearchDto>("api/v2/search") {
            url.parameters["q"] = query
            url.parameters["type"] = when (kind) {
                SearchKind.People -> "accounts"
                SearchKind.Posts -> "statuses"
            }
            url.parameters["offset"] = skip.toString()
            url.parameters["limit"] = SEARCH_PAGE.toString()
        }
        return found.toResults()
    }

    private suspend fun SearchDto.toResults(): SearchResults {
        prepare(statuses)
        return SearchResults(
            people = accounts.map(mapping::author),
            hashtags = hashtags.map(mapping::hashtag),
            posts = statuses.map(mapping::post),
            morePeople = accounts.size >= SEARCH_PAGE,
            morePosts = statuses.size >= SEARCH_PAGE
        )
    }

    override suspend fun suggestedPeople(): List<Author> {
        val suggested = orEmpty { get<List<SuggestionDto>>("api/v2/suggestions").map { it.account } }
        // Small servers often have none, but do have a directory.
        val people = suggested.ifEmpty { orEmpty { get<List<AccountDto>>("api/v1/directory") } }
        return people.map(mapping::author)
    }

    override suspend fun trendingHashtags(): List<Hashtag> =
        orEmpty { get<List<HashtagDto>>("api/v1/trends/tags").map(mapping::hashtag) }

    override suspend fun trendingLinks(): List<LinkCard> =
        orEmpty { get<List<CardDto>>("api/v1/trends/links").mapNotNull(mapping::card) }

    override suspend fun followedHashtags(): List<Hashtag> =
        orEmpty { get<List<HashtagDto>>("api/v1/followed_tags").map(mapping::hashtag) }

    /** For things that not every server has. */
    private inline fun <T> orEmpty(load: () -> List<T>): List<T> = try {
        load()
    } catch (_: BackendException.NotFound) {
        emptyList()
    }

    override suspend fun hashtag(name: String): Hashtag = mapping.hashtag(get("api/v1/tags/$name"))

    override suspend fun followHashtag(name: String, on: Boolean) {
        post<String>("api/v1/tags/$name/${if (on) "follow" else "unfollow"}")
    }

    override suspend fun lists(): List<PersonList> = get<List<ListDto>>("api/v1/lists").map(mapping::list)

    override suspend fun listsWith(person: ProfileId): List<PersonList> =
        get<List<ListDto>>("api/v1/accounts/${person.value}/lists").map(mapping::list)

    override suspend fun saveList(id: String?, title: String, exclusive: Boolean): PersonList {
        val (list) = client.fetch<ListDto> {
            method = if (id == null) HttpMethod.Post else HttpMethod.Put
            serverUrl(credentials.host, if (id == null) "api/v1/lists" else "api/v1/lists/$id")
            bearerAuth(credentials.accessToken)
            jsonBody(SaveListDto(title, exclusive))
        }
        return mapping.list(list)
    }

    override suspend fun deleteList(id: String) {
        client.fetch<String> {
            method = HttpMethod.Delete
            serverUrl(credentials.host, "api/v1/lists/$id")
            bearerAuth(credentials.accessToken)
        }
    }

    override suspend fun listMembers(id: String): List<Author> {
        val (members) = getWithResponse<List<AccountDto>>("api/v1/lists/$id/accounts") {
            // Everyone at once.
            url.parameters["limit"] = "0"
        }
        return members.map(mapping::author)
    }

    override suspend fun setListed(id: String, person: ProfileId, on: Boolean) {
        client.fetch<String> {
            method = if (on) HttpMethod.Post else HttpMethod.Delete
            serverUrl(credentials.host, "api/v1/lists/$id/accounts")
            bearerAuth(credentials.accessToken)
            jsonBody(ListMembersDto(listOf(person.value)))
        }
    }

    override suspend fun filters(): List<Filter> = get<List<FilterDto>>("api/v2/filters").map(mapping::filter)

    override suspend fun saveFilter(filter: Filter, previous: Filter?) {
        val body = mapping.filter(filter, previous)
        client.fetch<String> {
            method = if (previous == null) HttpMethod.Post else HttpMethod.Put
            serverUrl(credentials.host, "api/v2/filters" + previous?.id?.let { "/$it" }.orEmpty())
            bearerAuth(credentials.accessToken)
            jsonBody(body)
        }
    }

    override suspend fun deleteFilter(id: String) {
        client.fetch<String> {
            method = HttpMethod.Delete
            serverUrl(credentials.host, "api/v2/filters/$id")
            bearerAuth(credentials.accessToken)
        }
    }

    override suspend fun savePostingDefaults(visibility: Visibility, language: String?) {
        val body = CredentialsUpdateDto(CredentialsUpdateDto.SourceDto(mapping.visibilityName(visibility), language))
        client.fetch<String> {
            method = HttpMethod.Patch
            serverUrl(credentials.host, "api/v1/accounts/update_credentials")
            bearerAuth(credentials.accessToken)
            jsonBody(body)
        }
    }

    private suspend inline fun <reified T> post(
        path: String,
        crossinline block: HttpRequestBuilder.() -> Unit = {}
    ): T = client.fetch<T> {
        method = HttpMethod.Post
        serverUrl(credentials.host, path)
        bearerAuth(credentials.accessToken)
        block()
    }.first

    private inline fun <reified T> HttpRequestBuilder.jsonBody(body: T) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }

    private suspend inline fun <reified T> get(path: String): T = getWithResponse<T>(path).first

    private suspend inline fun <reified T> getWithResponse(
        path: String,
        crossinline block: HttpRequestBuilder.() -> Unit = {}
    ): Pair<T, HttpResponse> = client.fetch {
        serverUrl(credentials.host, path)
        bearerAuth(credentials.accessToken)
        block()
    }

    private companion object {
        const val PAGE_SIZE = "40"
        const val DISABLED = "disabled"

        /** A P-256 key. Some servers add padding, which UnifiedPush rejects. */
        val VAPID_KEY = Regex("[A-Za-z0-9_-]{87}")
        const val BLUR_FILTERS_VERSION = 5
        const val UPLOAD_TIMEOUT = 600_000L
        const val PROCESSING_ATTEMPTS = 300
        val PROCESSING_INTERVAL = 1.seconds
    }
}

internal fun HttpRequestBuilder.startAt(cursor: Cursor?) {
    cursor?.let { parseQueryString(it.value) }?.forEach { name, values -> url.parameters[name] = values.last() }
}

internal fun HttpRequestBuilder.serverUrl(host: ServerHost, path: String) {
    url.protocol = URLProtocol.HTTPS
    url.host = host.value.substringBefore(':')
    host.value.substringAfter(':', "").toIntOrNull()?.let { url.port = it }
    url.appendPathSegments(path.split('/'))
}

/**
 * Keeps only the query of the `next` link. Following the whole URL would let a misconfigured or hostile server send the
 * access token to another host.
 */
internal fun HttpResponse.nextCursor(): Cursor? {
    val next = headers.getAll(HttpHeaders.Link).orEmpty()
        .flatMap { LINK.findAll(it) }
        .firstOrNull { "next" in it.groupValues[2].split(' ') }
        ?: return null
    val query = Url(next.groupValues[1]).parameters
    val paging = PAGING_PARAMETERS.mapNotNull { name -> query[name]?.let { name to it } }
    return if (paging.isEmpty()) null else Cursor(paging.formUrlEncode())
}

private val LINK = Regex("""<([^>]+)>\s*;[^,<]*?rel="?([^",;]+)"?""")
private val PAGING_PARAMETERS = listOf("max_id", "min_id", "since_id", "offset")

private const val SEARCH_PAGE = 20
