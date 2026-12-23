package pt.aguiarvieira.tromba.feature.notifications

import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.unifiedpush.android.connector.UnifiedPush
import pt.aguiarvieira.tromba.core.data.AccountRepository
import pt.aguiarvieira.tromba.core.data.NotificationRepository

/** Keeps the reader informed while the app is closed: through a UnifiedPush app, by regular checks, or both. */
class Delivery internal constructor(
    private val context: Context,
    private val accounts: AccountRepository,
    private val notifications: NotificationRepository,
    private val checks: BackgroundChecks,
    private val announcer: Announcer
) {
    /** The server's push key by account, as of the last time [followAccounts] looked. */
    private var known: Map<String, String?>? = null

    /** Whether Android lets the app show anything. */
    internal val allowed: Boolean
        get() = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    /** The chosen UnifiedPush app, or null for regular checks only. */
    internal val distributor: String? get() = UnifiedPush.getSavedDistributor(context)

    internal fun distributors(): List<Distributor> = UnifiedPush.getDistributors(context).map { name ->
        val label = try {
            context.packageManager.run {
                getApplicationLabel(getApplicationInfo(name, PackageManager.ApplicationInfoFlags.of(0)))
            }
        } catch (_: PackageManager.NameNotFoundException) {
            name
        }
        Distributor(name, label.toString())
    }

    /** Whether every account's server knows where to push to. */
    internal val connected: Flow<Boolean> = combine(accounts.accounts, notifications.pushed) { accounts, pushed ->
        accounts.isNotEmpty() && accounts.all { it.key in pushed }
    }

    /** Registers accounts that sign in and forgets those that sign out. Run it while the app is open. */
    suspend fun followAccounts(): Nothing {
        accounts.accounts
            .map { accounts -> accounts.associate { it.key to it.capabilities.pushKey } }
            .distinctUntilChanged()
            .collect { current ->
                known?.let { before ->
                    (before.keys - current.keys).forEach { gone ->
                        UnifiedPush.unregister(context, gone)
                        announcer.clear(gone)
                    }
                    (current.keys - before.keys).forEach(checks::now)
                }
                known = current
                // UnifiedPush wants this at every start. It also repairs what the server or the push app has lost.
                register(current)
                reschedule()
            }
        error("Accounts never complete")
    }

    /** Call when the reader has just allowed notifications. */
    internal suspend fun allowed() {
        val only = UnifiedPush.getDistributors(context).singleOrNull()
        if (distributor == null && only != null) choose(only) else reschedule()
    }

    /** @param distributor its package name, or null for regular checks only. */
    internal suspend fun choose(distributor: String?) {
        if (distributor == this.distributor) return
        if (this.distributor != null) {
            UnifiedPush.removeDistributor(context)
            accounts.sessions().forEach { notifications.stopPush(it) }
        }
        if (distributor != null) {
            UnifiedPush.saveDistributor(context, distributor)
            register(accounts.accounts.first().associate { it.key to it.capabilities.pushKey })
        }
        reschedule()
    }

    private fun register(accounts: Map<String, String?>) {
        if (distributor == null) return
        accounts.forEach { (key, pushKey) -> UnifiedPush.register(context, instance = key, vapid = pushKey) }
    }

    internal suspend fun reschedule() = checks.schedule(
        when {
            !allowed -> null

            // Just in case a push gets lost.
            connected.first() -> 6.hours

            // The most often Android allows.
            else -> 15.minutes
        }
    )
}

/** A UnifiedPush app on this device. */
internal data class Distributor(val packageName: String, val label: String)
