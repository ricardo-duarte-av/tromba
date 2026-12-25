package pt.aguiarvieira.tromba.feature.notifications

import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.edit
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.unifiedpush.android.connector.UnifiedPush
import org.unifiedpush.android.connector.keys.KeyManager
import pt.aguiarvieira.tromba.core.data.AccountRepository
import pt.aguiarvieira.tromba.core.data.NotificationRepository

/** Keeps the reader informed while the app is closed: through a UnifiedPush app or Google, by regular checks, or both. */
class Delivery internal constructor(
    private val context: Context,
    private val accounts: AccountRepository,
    private val notifications: NotificationRepository,
    private val checks: BackgroundChecks,
    private val announcer: Announcer,
    private val keys: KeyManager
) {
    /** The server's push key by account, as of the last time [followAccounts] looked. */
    private var known: Map<String, String?>? = null

    private val settings = context.getSharedPreferences("delivery", Context.MODE_PRIVATE)

    /** Whether the reader picked a way. It then stays, even if that means regular checks only. */
    private var decided: Boolean
        get() = settings.getBoolean(DECIDED, false)
        set(value) = settings.edit { putBoolean(DECIDED, value) }

    /** Whether Android lets the app show anything. */
    internal val allowed: Boolean
        get() = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    /** The UnifiedPush app in use, this app itself for Google, or null for regular checks only. */
    internal val distributor: String? get() = UnifiedPush.getSavedDistributor(context)

    /** Google comes last, and only on devices with Play Services. */
    internal fun distributors(): List<Distributor> =
        UnifiedPush.getDistributors(context).map(::describe).sortedBy { it.google }

    private fun describe(name: String): Distributor {
        val label = try {
            context.packageManager.run {
                getApplicationLabel(getApplicationInfo(name, PackageManager.ApplicationInfoFlags.of(0)))
            }
        } catch (_: PackageManager.NameNotFoundException) {
            name
        }
        return Distributor(name, label.toString(), google = name == context.packageName)
    }

    /** Whether every account's server knows where to push to. */
    internal val connected: Flow<Boolean> = combine(accounts.accounts, notifications.pushed) { accounts, pushed ->
        accounts.isNotEmpty() && accounts.all { it.key in pushed }
    }

    /** Domains of servers that have no key to sign pushes with. They cannot push, whatever the reader chooses. */
    internal val withoutPush: Flow<List<String>> =
        combine(accounts.accounts, notifications.pushed) { accounts, pushed ->
            accounts.filter { it.capabilities.pushKey == null && it.key !in pushed }
                .map { it.handle.substringAfterLast('@') }
                .distinct()
        }

    /** Registers accounts that sign in and forgets those that sign out. Run it while the app is open. */
    suspend fun followAccounts(): Nothing {
        accounts.accounts
            .map { accounts -> accounts.associate { it.key to it.capabilities.pushKey } }
            .distinctUntilChanged()
            .collect { current ->
                known?.let { before ->
                    (before.keys - current.keys).forEach { gone ->
                        UnifiedPush.unregister(context, gone, keys)
                        announcer.clear(gone)
                    }
                    (current.keys - before.keys).forEach(checks::now)
                }
                known = current
                // UnifiedPush wants this at every start. It also repairs what the server or the push app has lost.
                register(current)
                if (!allowed || !useDefault()) reschedule()
            }
        error("Accounts never complete")
    }

    /** Call when the reader has just allowed notifications. */
    internal suspend fun allowed() {
        if (!useDefault()) reschedule()
    }

    /**
     * Until the reader decides, a push app they installed goes before Google. With several of them it is up to the reader.
     *
     * @return whether that changed anything.
     */
    private suspend fun useDefault(): Boolean {
        if (decided || distributor != null) return false
        val (google, apps) = distributors().partition { it.google }
        val default = apps.ifEmpty { google }.singleOrNull() ?: return false
        use(default.packageName)
        return true
    }

    /** @param distributor its package name, or null for regular checks only. */
    internal suspend fun choose(distributor: String?) {
        decided = true
        use(distributor)
    }

    private suspend fun use(distributor: String?) {
        if (distributor == this.distributor) return
        if (this.distributor != null) {
            UnifiedPush.removeDistributor(context, keys)
            accounts.sessions.first().forEach { notifications.stopPush(it) }
        }
        if (distributor != null) {
            UnifiedPush.saveDistributor(context, distributor)
            register(accounts.accounts.first().associate { it.key to it.capabilities.pushKey })
        }
        reschedule()
    }

    private fun register(accounts: Map<String, String?>) {
        if (distributor == null) return
        accounts.forEach { (key, pushKey) ->
            UnifiedPush.register(context, instance = key, vapid = pushKey, keyManager = keys)
        }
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

private const val DECIDED = "decided"

/** A UnifiedPush app on this device. @property google whether it is this app itself, which then asks Play Services. */
internal data class Distributor(val packageName: String, val label: String, val google: Boolean)
