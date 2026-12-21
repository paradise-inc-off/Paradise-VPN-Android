package su.paradisevpn.android.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import su.paradisevpn.android.util.ParadiseNotificationHelper
import java.util.concurrent.TimeUnit

class SubscriptionRefreshWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val cache = SubscriptionConfigCache(applicationContext)
        val tokenStore = SecureTokenStore(applicationContext)
        val generation = tokenStore.generation()
        val previous = tokenStore.withGeneration(generation) {
            if (tokenStore.hasSession()) cache.binding() else null
        }
            ?: return Result.success()
        val client = BackendSubscriptionClient(applicationContext)
        return try {
            val api = ParadiseApi(tokenStore, applicationContext)
            val user = api.getMe()
            val subscription = api.getSubscription().subscription
            val devices = subscription?.let { api.getDevices(it.id) }
            val access = resolveVpnAccess(subscription, devices, client.deviceHwid())
            val binding = tokenStore.withGeneration(generation) {
                cache.updateIfCurrent(previous, user.id, subscription?.takeIf { access.allowed })
            } ?: return Result.success()
            cache.refresh(binding, client)
            if (generation != tokenStore.generation() || cache.binding() != binding) return Result.success()

            // Push-уведомления об истечении подписки
            val sub = cache.loadSubscription()
            if (sub != null) {
                when {
                    sub.isExpired -> {
                        ParadiseNotificationHelper.notifySubscriptionExpired(
                            applicationContext, sub.tariffName
                        )
                    }
                    sub.isTrial && sub.daysLeft in 1..3 -> {
                        ParadiseNotificationHelper.notifyTrialExpiring(
                            applicationContext, sub.daysLeft
                        )
                    }
                    !sub.isTrial && sub.daysLeft in 1..7 -> {
                        ParadiseNotificationHelper.notifySubscriptionExpiring(
                            applicationContext, sub.daysLeft, sub.tariffName
                        )
                    }
                }
            }

            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: FeedAccessDenied) {
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

object SubscriptionRefreshScheduler {
    private const val UNIQUE_WORK = "paradise_subscription_periodic_refresh"

    fun applySettings(context: Context, intervalHours: Long) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        if (intervalHours <= 0L) {
            workManager.cancelUniqueWork(UNIQUE_WORK)
            return
        }
        val safeHours = intervalHours.coerceAtLeast(6L)
        val request = PeriodicWorkRequestBuilder<SubscriptionRefreshWorker>(safeHours, TimeUnit.HOURS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .build()
        workManager.enqueueUniquePeriodicWork(
            UNIQUE_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }
}
