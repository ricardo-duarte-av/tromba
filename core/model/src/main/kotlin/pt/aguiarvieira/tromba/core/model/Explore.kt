package pt.aguiarvieira.tromba.core.model

/** @property name without the `#`. @property recentPeople how many used it lately, or 0 if unknown. */
public data class Hashtag(val name: String, val recentPeople: Int = 0, val following: Boolean = false)

/** People the reader has put together. @property exclusive keeps their posts out of the home timeline. */
public data class PersonList(val id: String, val title: String, val exclusive: Boolean = false)

/** @property morePeople whether there may be more than these, as for [morePosts]. */
public data class SearchResults(
    val people: List<Author>,
    val hashtags: List<Hashtag>,
    val posts: List<Post>,
    val morePeople: Boolean = false,
    val morePosts: Boolean = false
)

public enum class SearchKind { People, Posts }
