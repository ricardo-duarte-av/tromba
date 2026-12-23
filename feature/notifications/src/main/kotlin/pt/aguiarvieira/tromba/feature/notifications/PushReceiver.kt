package pt.aguiarvieira.tromba.feature.notifications

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import org.unifiedpush.android.connector.FailedReason
import org.unifiedpush.android.connector.PushService
import org.unifiedpush.android.connector.data.PushEndpoint
import org.unifiedpush.android.connector.data.PushMessage
import pt.aguiarvieira.tromba.backend.api.PushSubscription
import pt.aguiarvieira.tromba.core.data.NotificationRepository

/**
 * What the reader's UnifiedPush app or Google passes on. Each account registers with its key as the instance.
 *
 * A message only wakes the app, which then asks the server. So pushed and regular checks show the same, filters and
 * grouping included, and servers with the old encryption work too.
 */
internal class PushReceiver : PushService() {
    private val checks by inject<BackgroundChecks>()
    private val notifications by inject<NotificationRepository>()
    private val delivery by inject<Delivery>()
    private val scope by inject<CoroutineScope>()

    override fun onNewEndpoint(endpoint: PushEndpoint, instance: String) {
        val keys = endpoint.pubKeySet ?: return
        checks.subscribe(instance, PushSubscription(endpoint.url, keys.pubKey, keys.auth))
    }

    override fun onMessage(message: PushMessage, instance: String) = checks.now(instance)

    override fun onRegistrationFailed(reason: FailedReason, instance: String) = fallBack(instance)

    override fun onUnregistered(instance: String) = fallBack(instance)

    private fun fallBack(account: String) {
        scope.launch {
            notifications.pushStopped(account)
            delivery.reschedule()
        }
    }
}
