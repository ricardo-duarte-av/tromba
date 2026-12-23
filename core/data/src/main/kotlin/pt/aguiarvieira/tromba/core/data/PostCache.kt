package pt.aguiarvieira.tromba.core.data

import android.util.LruCache
import pt.aguiarvieira.tromba.core.model.Post
import pt.aguiarvieira.tromba.core.model.PostId

/** Recently seen posts of one account, so that opening one shows it at once instead of a spinner. */
class PostCache internal constructor() {
    private val posts = LruCache<PostId, Post>(1_000)

    fun put(post: Post) {
        posts.put(post.id, post)
    }

    operator fun get(id: PostId): Post? = posts[id]
}
