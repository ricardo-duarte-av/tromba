package pt.aguiarvieira.tromba.feature.notifications

import android.app.NotificationManager
import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.toJavaDuration
import kotlinx.coroutines.flow.first
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.backend.api.PushSubscription
import pt.aguiarvieira.tromba.core.data.AccountRepository
import pt.aguiarvieira.tromba.core.data.NotificationRepository

/** Work that goes on without the app being open. */
interface BackgroundChecks {
    /** Looks for news on every account from now on, or no longer if [every] is null. */
    fun schedule(every: Duration?)

    /** @param account its key. */
    fun now(account: String)

    fun subscribe(account: String, subscription: PushSubscription)
}

internal class WorkManagerChecks(private val context: Context) : BackgroundChecks {
    private val work get() = WorkManager.getInstance(context)
    private val online = Constraints(requiredNetworkType = NetworkType.CONNECTED)

    override fun schedule(every: Duration?) {
        if (every == null) {
            work.cancelUniqueWork(PERIODIC)
            return
        }
        val request = PeriodicWorkRequestBuilder<CheckWorker>(every.toJavaDuration()).setConstraints(online).build()
        work.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    override fun now(account: String) {
        val request = OneTimeWorkRequestBuilder<CheckWorker>()
            .setInputData(workDataOf(ACCOUNT to account))
            .setConstraints(online)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        // Not dropped when one is running: that one may have asked the server just too early.
        work.enqueueUniqueWork("check/$account", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    override fun subscribe(account: String, subscription: PushSubscription) {
        val data = workDataOf(
            ACCOUNT to account,
            ENDPOINT to subscription.endpoint,
            PUBLIC_KEY to subscription.publicKey,
            AUTH to subscription.auth
        )
        val request = OneTimeWorkRequestBuilder<SubscribeWorker>()
            .setInputData(data)
            .setConstraints(online)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        work.enqueueUniqueWork("subscribe/$account", ExistingWorkPolicy.REPLACE, request)
    }

    private companion object {
        const val PERIODIC = "check"
    }
}

private const val ACCOUNT = "account"
private const val ENDPOINT = "endpoint"
private const val PUBLIC_KEY = "publicKey"
private const val AUTH = "auth"
private const val MAX_ATTEMPTS = 5

/** Checks one account, or all of them. */
internal class CheckWorker(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters),
    KoinComponent {
    private val accounts by inject<AccountRepository>()
    private val notifications by inject<NotificationRepository>()
    private val announcer by inject<Announcer>()

    override suspend fun doWork(): Result {
        if (!applicationContext.getSystemService(NotificationManager::class.java).areNotificationsEnabled()) {
            return Result.success()
        }
        val only = inputData.getString(ACCOUNT)
        val sessions = accounts.sessions.first()
        var failed = false
        sessions.filter { only == null || it.account.key == only }.forEach { session ->
            try {
                notifications.check(session) { announcer.show(session.account, it, nameAccount = sessions.size > 1) }
            } catch (_: BackendException) {
                failed = true
            }
        }
        // The periodic check comes round again by itself.
        return if (failed && only != null && runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.success()
    }
}

/** Tells an account's server where to push to. */
internal class SubscribeWorker(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters),
    KoinComponent {
    private val accounts by inject<AccountRepository>()
    private val notifications by inject<NotificationRepository>()
    private val delivery by inject<Delivery>()

    override suspend fun doWork(): Result {
        val session = accounts.sessions.first().find { it.account.key == inputData.getString(ACCOUNT) }
            ?: return Result.success()
        val subscription = PushSubscription(
            endpoint = inputData.getString(ENDPOINT).orEmpty(),
            publicKey = inputData.getString(PUBLIC_KEY).orEmpty(),
            auth = inputData.getString(AUTH).orEmpty()
        )
        return try {
            notifications.startPush(session, subscription)
            delivery.reschedule()
            Result.success()
        } catch (_: BackendException) {
            // Regular checks go on, and opening the app tries again.
            if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
        }
    }
}
