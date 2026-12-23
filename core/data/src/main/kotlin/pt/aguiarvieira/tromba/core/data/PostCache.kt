package pt.aguiarvieira.tromba.core.data

import android.util.LruCache
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import pt.aguiarvieira.tromba.core.model.Post
import pt.aguiarvieira.tromba.core.model.PostId

/** Recently seen posts of one account, so that opening one shows it at once instead of a spinner. */
class PostCache internal constructor() {
    private val posts = LruCache<PostId, Post>(1_000)
    private val mutableChanges = MutableSharedFlow<AccountChange>(extraBufferCapacity = 64)

    /** What the reader did, for screens that hold copies of their own. */
    val changes: SharedFlow<AccountChange> = mutableChanges.asSharedFlow()

    fun put(post: Post) {
        posts.put(post.id, post)
    }

    operator fun get(id: PostId): Post? = posts[id]

    internal fun change(id: PostId, transform: (Post) -> Post) {
        posts[id]?.let { put(transform(it)) }
        announce(AccountChange.OfPost(id, transform))
    }

    internal fun announce(change: AccountChange) {
        mutableChanges.tryEmit(change)
    }
}
