package pt.aguiarvieira.tromba.core.data

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.backend.api.BackendFactory
import pt.aguiarvieira.tromba.backend.api.Capabilities
import pt.aguiarvieira.tromba.backend.api.Credentials
import pt.aguiarvieira.tromba.backend.api.FediverseBackend
import pt.aguiarvieira.tromba.backend.api.LoginProvider
import pt.aguiarvieira.tromba.backend.api.PendingLogin
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.model.ServerAddress

/** An account signed in on this device. */
data class Account(
    val key: String,
    val profileId: ProfileId,
    val handle: String,
    val displayName: String,
    val avatarUrl: String?,
    val capabilities: Capabilities
)

/** An account together with the connection that acts on its behalf. */
class Session internal constructor(val account: Account, val backend: FediverseBackend)

sealed interface SessionState {
    data object Loading : SessionState

    data object SignedOut : SessionState

    data class Active(val session: Session) : SessionState
}

class AccountRepository internal constructor(
    private val dao: AccountDao,
    private val secrets: SecretBox,
    private val login: LoginProvider,
    private val backends: BackendFactory,
    private val scope: CoroutineScope
) {
    private val connections = ConcurrentHashMap<String, Pair<ByteArray, FediverseBackend>>()

    val accounts: Flow<List<Account>> = dao.all().map { rows -> rows.map { it.toAccount() }.sortedBy { it.handle } }

    /** The session everything on screen belongs to. */
    val session: StateFlow<SessionState> = dao.all()
        .map { rows -> rows.firstNotNullOfOrNull { it.toSession() } }
        .map { if (it == null) SessionState.SignedOut else SessionState.Active(it) }
        .stateIn(scope, SharingStarted.Eagerly, SessionState.Loading)

    /** Every account with its connection, in the order of [accounts], whichever is active. */
    val sessions: Flow<List<Session>> = dao.all()
        .map { rows -> rows.mapNotNull { it.toSession() }.sortedBy { it.account.handle } }
        .flowOn(Dispatchers.Default)

    /** @return the page to open in a browser. */
    suspend fun beginLogin(address: ServerAddress, redirectUri: String): String {
        val signedInTo = dao.all().first().mapNotNull { it.openCredentials()?.host }.toSet()
        return begin(login.begin(address, redirectUri, signedInTo))
    }

    /**
     * Signs [account] in again, this time with permission to moderate and administer. [completeLogin] then replaces its
     * sign-in, and keeps everything else.
     *
     * @return the page to open in a browser.
     */
    suspend fun beginAdministration(account: Account, redirectUri: String): String {
        val rows = dao.all().first()
        val host = rows.firstOrNull { it.key == account.key }?.openCredentials()?.host
            ?: throw BackendException.LoginRejected("The account is no longer signed in")
        // Only another account on the same server makes the browser ask who is signing in.
        val others = rows.filter { it.key != account.key }.mapNotNull { it.openCredentials()?.host }.toSet()
        return begin(login.begin(ServerAddress(host), redirectUri, others, administration = true))
    }

    private suspend fun begin(pending: PendingLogin): String {
        dao.savePending(PendingLoginRow(0, secrets.seal(json.encodeToString(pending).encodeToByteArray())))
        return pending.authorizeUrl
    }

    /** Finishes the sign-in started by [beginLogin] and makes the account active. */
    suspend fun completeLogin(callbackUrl: String) {
        val pending = dao.pending()?.let { secrets.open(it.payload) }
            ?.let { json.decodeFromString<PendingLogin>(it.decodeToString()) }
            ?: throw BackendException.LoginRejected("No sign-in in progress")
        val credentials = login.complete(pending, callbackUrl)
        val backend = backends.create(credentials)
        val profile = backend.ownProfile()
        val capabilities = backend.capabilities()
        val key = "${profile.author.id.value}@${credentials.host}"
        val replaced = dao.all().first().firstOrNull { it.key == key }?.openCredentials()
        dao.save(
            AccountRow(
                key = key,
                handle = profile.author.handle,
                displayName = profile.author.displayName,
                avatarUrl = profile.author.avatarUrl,
                profileId = profile.author.id.value,
                credentials = secrets.seal(json.encodeToString(credentials).encodeToByteArray()),
                capabilities = json.encodeToString(capabilities),
                lastActive = dao.newestActivation() + 1
            )
        )
        dao.clearPending()
        // Signing in again gives a new token. The server need not keep the old one.
        if (replaced != null && replaced.accessToken != credentials.accessToken) forget(replaced)
    }

    /** Catches up with changes made elsewhere, such as a new avatar or other server settings. Fine to fail. */
    suspend fun refresh(session: Session) {
        val account = session.account
        try {
            val author = session.backend.ownProfile().author
            val capabilities = session.backend.capabilities()
            val fresh = account.copy(
                displayName = author.displayName,
                avatarUrl = author.avatarUrl,
                capabilities = capabilities
            )
            if (fresh != account) {
                dao.update(account.key, fresh.displayName, fresh.avatarUrl, json.encodeToString(capabilities))
            }
        } catch (_: BackendException) {
            // What is known from last time still works.
        }
    }

    suspend fun switchTo(account: Account) = dao.activate(account.key)

    /** Removes the account and its cached posts at once, then asks the server to forget the token. */
    suspend fun signOut(account: Account) {
        val credentials = dao.all().first().firstOrNull { it.key == account.key }?.openCredentials()
        dao.delete(account.key)
        if (credentials != null) forget(credentials)
    }

    private fun forget(credentials: Credentials) {
        scope.launch {
            try {
                login.revoke(credentials)
            } catch (_: BackendException) {
                // The device no longer has the token either way. It stays listed in the server's settings.
            }
        }
    }

    private fun AccountRow.toSession(): Session? {
        // Rows are re-read on every change. Keep the backend unless its credentials were replaced by a new sign-in.
        // In one step, because several readers of the same change must end up with the same one.
        val connection = connections.compute(key) { _, known ->
            known?.takeIf { it.first.contentEquals(credentials) }
                ?: openCredentials()?.let { credentials to backends.create(it) }
        }
        return connection?.let { Session(toAccount(), it.second) }
    }

    private fun AccountRow.openCredentials(): Credentials? =
        secrets.open(credentials)?.let { json.decodeFromString(it.decodeToString()) }

    private fun AccountRow.toAccount() = Account(
        key = key,
        profileId = ProfileId(profileId),
        handle = handle,
        displayName = displayName,
        avatarUrl = avatarUrl,
        capabilities = json.decodeFromString(capabilities)
    )

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
