package pt.aguiarvieira.tromba.backend.mastodon

import io.ktor.client.plugins.timeout
import io.ktor.client.request.forms.ChannelProvider
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.setBody
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.quote
import io.ktor.utils.io.jvm.javaio.toByteReadChannel
import pt.aguiarvieira.tromba.backend.api.AccountManagement
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.backend.api.Upload
import pt.aguiarvieira.tromba.core.model.Author
import pt.aguiarvieira.tromba.core.model.Cursor
import pt.aguiarvieira.tromba.core.model.EditableProfile
import pt.aguiarvieira.tromba.core.model.FeaturedHashtag
import pt.aguiarvieira.tromba.core.model.Page
import pt.aguiarvieira.tromba.core.model.PostingDefaults
import pt.aguiarvieira.tromba.core.model.ProfileChange
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.model.ProfilePicture
import pt.aguiarvieira.tromba.core.model.RelationshipGroup

internal class MastodonAccountManagement(private val api: MastodonApi, private val mapping: Mapping) :
    AccountManagement {
    /** Mastodon 5 has its own API for the profile, which knows more of it. Null until tried. */
    @Volatile
    private var profileApi: Boolean? = null

    @Volatile
    private var ownId: String? = null

    override suspend fun profile(): EditableProfile {
        if (profileApi != false) {
            try {
                val profile = api.get<OwnAccountDto>("api/v1/profile")
                profileApi = true
                return mapping.editableProfile(profile, plain = true)
            } catch (_: BackendException.NotFound) {
                profileApi = false
            }
        }
        return mapping.editableProfile(credentials(), plain = false)
    }

    private suspend fun credentials(): OwnAccountDto =
        api.get<OwnAccountDto>("api/v1/accounts/verify_credentials").also { ownId = it.id }

    private suspend fun profilePath(): String {
        if (profileApi == null) profile()
        return if (profileApi == true) "api/v1/profile" else "api/v1/accounts/update_credentials"
    }

    override suspend fun saveProfile(change: ProfileChange): EditableProfile {
        val path = profilePath()
        api.send(HttpMethod.Patch, path) { jsonBody(profileUpdate(change, MAX_FIELDS)) }
        return profile()
    }

    override suspend fun setPicture(picture: ProfilePicture, upload: Upload?): EditableProfile {
        val name = when (picture) {
            ProfilePicture.Avatar -> "avatar"
            ProfilePicture.Header -> "header"
        }
        if (upload == null) {
            api.send(HttpMethod.Delete, "api/v1/profile/$name")
            return profile()
        }
        val path = profilePath()
        try {
            api.send(HttpMethod.Patch, path) {
                timeout { requestTimeoutMillis = UPLOAD_TIMEOUT }
                val headers = Headers.build {
                    append(HttpHeaders.ContentType, upload.mimeType)
                    append(HttpHeaders.ContentDisposition, "filename=${upload.name.quote()}")
                }
                val content = ChannelProvider(upload.size) { upload.open().toByteReadChannel() }
                setBody(MultiPartFormDataContent(formData { append(name, content, headers) }))
            }
        } finally {
            upload.onDone()
        }
        return profile()
    }

    override suspend fun postingDefaults(): PostingDefaults = mapping.postingDefaults(credentials())

    override suspend fun savePostingDefaults(defaults: PostingDefaults) {
        val body = PostingDefaultsDto(
            PostingDefaultsDto.SourceDto(
                privacy = mapping.visibilityName(defaults.visibility),
                sensitive = defaults.sensitive,
                language = defaults.language,
                quotePolicy = defaults.quotePolicy?.let(::quotePolicyName)
            )
        )
        api.send(HttpMethod.Patch, "api/v1/accounts/update_credentials") { jsonBody(body) }
    }

    override suspend fun featuredHashtags(): List<FeaturedHashtag> =
        api.get<List<FeaturedTagDto>>("api/v1/featured_tags").map(::featuredHashtag)

    override suspend fun suggestedHashtags(): List<String> = try {
        api.get<List<HashtagDto>>("api/v1/featured_tags/suggestions").map { it.name }
    } catch (_: BackendException.NotFound) {
        emptyList()
    }

    override suspend fun featureHashtag(name: String): FeaturedHashtag = featuredHashtag(
        api.call<FeaturedTagDto>(HttpMethod.Post, "api/v1/featured_tags") {
            jsonBody(NameDto(name.removePrefix("#").trim()))
        }.first
    )

    override suspend fun unfeatureHashtag(id: String) = api.send(HttpMethod.Delete, "api/v1/featured_tags/$id")

    override suspend fun endorsements(): List<Author> =
        api.page<AccountDto, Author>("api/v1/endorsements", cursor = null, map = mapping::author).items

    override suspend fun unendorse(person: ProfileId) {
        try {
            api.send(HttpMethod.Post, "api/v1/accounts/${person.value}/unendorse")
        } catch (_: BackendException.NotFound) {
            // Its name before Mastodon 4.4.
            api.send(HttpMethod.Post, "api/v1/accounts/${person.value}/unpin")
        }
    }

    override suspend fun people(group: RelationshipGroup, cursor: Cursor?): Page<Author> {
        val path = when (group) {
            RelationshipGroup.Following -> "api/v1/accounts/${id()}/following"
            RelationshipGroup.Followers -> "api/v1/accounts/${id()}/followers"
            RelationshipGroup.Requests -> "api/v1/follow_requests"
            RelationshipGroup.Muted -> "api/v1/mutes"
            RelationshipGroup.Blocked -> "api/v1/blocks"
        }
        return api.page<AccountDto, Author>(path, cursor, map = mapping::author)
    }

    private suspend fun id(): String = ownId ?: credentials().id

    override suspend fun removeFollower(person: ProfileId) =
        api.send(HttpMethod.Post, "api/v1/accounts/${person.value}/remove_from_followers")

    override suspend fun blockedDomains(cursor: Cursor?): Page<String> =
        api.page<String, String>("api/v1/domain_blocks", cursor) { it }

    override suspend fun unblockDomain(domain: String) =
        api.send(HttpMethod.Delete, "api/v1/domain_blocks") { jsonBody(DomainDto(domain)) }

    private companion object {
        /** Mastodon keeps up to four. Blank ones take the place of those removed. */
        const val MAX_FIELDS = 4
        const val UPLOAD_TIMEOUT = 300_000L
    }
}
