package pt.aguiarvieira.tromba.core.model

import kotlinx.serialization.Serializable

@Serializable
public data class Profile(
    val author: Author,
    val url: String?,
    val headerUrl: String?,
    val noteHtml: String,
    val fields: List<Field>,
    val posts: Int,
    val followers: Int,
    val following: Int
) {
    @Serializable
    public data class Field(val name: String, val valueHtml: String, val verified: Boolean)
}
