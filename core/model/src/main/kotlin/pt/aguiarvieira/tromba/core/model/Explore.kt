package pt.aguiarvieira.tromba.core.model

/** @property name without the `#`. @property recentPeople how many used it lately, or 0 if unknown. */
public data class Hashtag(val name: String, val recentPeople: Int = 0, val following: Boolean = false)

public data class SearchResults(val people: List<Author>, val hashtags: List<Hashtag>, val posts: List<Post>)
