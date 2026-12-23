package pt.aguiarvieira.tromba.core.data

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import pt.aguiarvieira.tromba.core.model.TimelineSource

class TimelineRepository internal constructor(
    private val dao: HomeDao,
    private val drafts: DraftRepository,
    private val scope: CoroutineScope
) {
    private val postCaches = ConcurrentHashMap<String, PostCache>()
    private val interactions = ConcurrentHashMap<String, Interactions>()

    /** Creates a timeline. Only the home timeline is kept on the device. */
    fun timeline(session: Session, source: TimelineSource): Timeline = Timeline(
        backend = session.backend,
        source = source,
        reader = session.account.profileId,
        posts = posts(session),
        cache = if (source == TimelineSource.Home) TimelineCache(dao, session.account.key) else null
    )

    /** Post IDs only mean something to one account's server, so accounts never share a cache. */
    fun posts(session: Session): PostCache = postCaches.getOrPut(session.account.key, ::PostCache)

    /** One per account, so that every screen shares its queue and events. A new sign-in gets a new one. */
    fun interactions(session: Session): Interactions = interactions.compute(session.account.key) { _, known ->
        known?.takeIf { it.backend === session.backend }
            ?: Interactions(session.backend, posts(session), scope) { drafts.delete(it) }
    }!!
}
