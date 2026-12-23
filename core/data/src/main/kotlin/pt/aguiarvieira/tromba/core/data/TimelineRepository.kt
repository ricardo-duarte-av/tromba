package pt.aguiarvieira.tromba.core.data

import java.util.concurrent.ConcurrentHashMap
import pt.aguiarvieira.tromba.core.model.TimelineSource

class TimelineRepository internal constructor(private val dao: HomeDao) {
    private val postCaches = ConcurrentHashMap<String, PostCache>()

    /** Creates a timeline. Only the home timeline is kept on the device. */
    fun timeline(session: Session, source: TimelineSource): Timeline = Timeline(
        backend = session.backend,
        source = source,
        posts = posts(session),
        cache = if (source == TimelineSource.Home) TimelineCache(dao, session.account.key) else null
    )

    /** Post IDs only mean something to one account's server, so accounts never share a cache. */
    fun posts(session: Session): PostCache = postCaches.getOrPut(session.account.key, ::PostCache)
}
