package pt.aguiarvieira.tromba.core.model

import kotlinx.serialization.Serializable

/**
 * The reader's own profile as they wrote it, to change it. Values the server does not have are null.
 *
 * @property note plain text, as typed.
 * @property hideCollections whether others see whom the reader follows and who follows them.
 * @property showMedia whether the profile has a tab with media only, and [showMediaReplies] media in replies there.
 * @property showFeatured whether the profile shows featured hashtags and people.
 */
public data class EditableProfile(
    val displayName: String,
    val note: String,
    val fields: List<ProfileField>,
    val avatarUrl: String?,
    val headerUrl: String?,
    val avatarDescription: String? = null,
    val headerDescription: String? = null,
    val locked: Boolean = false,
    val bot: Boolean = false,
    val discoverable: Boolean? = null,
    val indexable: Boolean? = null,
    val hideCollections: Boolean? = null,
    val showMedia: Boolean? = null,
    val showMediaReplies: Boolean? = null,
    val showFeatured: Boolean? = null
)

/** One row of the table on a profile. @property value plain text, as typed. */
@Serializable
public data class ProfileField(val name: String, val value: String)

/**
 * What to change in [EditableProfile]. Null leaves a value as it is.
 *
 * @property fields replaces all of them.
 */
public data class ProfileChange(
    val displayName: String? = null,
    val note: String? = null,
    val fields: List<ProfileField>? = null,
    val avatarDescription: String? = null,
    val headerDescription: String? = null,
    val locked: Boolean? = null,
    val bot: Boolean? = null,
    val discoverable: Boolean? = null,
    val indexable: Boolean? = null,
    val hideCollections: Boolean? = null,
    val showMedia: Boolean? = null,
    val showMediaReplies: Boolean? = null,
    val showFeatured: Boolean? = null
)

public enum class ProfilePicture { Avatar, Header }

/** Who may quote new posts unless they say otherwise. */
@Serializable
public enum class QuotePolicy { Public, Followers, Nobody }

/**
 * What new posts get when they do not say, as the server keeps it.
 *
 * @property quotePolicy null when the server has no quotes.
 */
public data class PostingDefaults(
    val visibility: Visibility = Visibility.Public,
    val sensitive: Boolean = false,
    val language: String? = null,
    val quotePolicy: QuotePolicy? = null
)

/** A hashtag the reader shows on their profile. */
public data class FeaturedHashtag(val id: String, val name: String, val posts: Int)

/** The people, and servers, the reader has a relationship with, as the server's relationships page groups them. */
public enum class RelationshipGroup { Following, Followers, Requests, Muted, Blocked }
