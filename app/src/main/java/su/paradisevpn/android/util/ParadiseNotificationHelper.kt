package su.paradisevpn.android.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import su.paradisevpn.android.MainActivity
import su.paradisevpn.android.R

/**
 * Manages local notifications for account, billing, and subscription status updates.
 */
object ParadiseNotificationHelper {
    private const val PREFS_NAME = "paradise_notifications_tracker"
    private const val KEY_LAST_EXPIRING_NOTIFIED_DAY = "last_expiring_day"
    private const val KEY_LAST_EXPIRED_NOTIFIED_DATE = "last_expired_date"

    const val CHANNEL_ACCOUNT = "paradise_account"
    const val CHANNEL_SUBSCRIPTION = "paradise_subscription"

    private const val ID_BALANCE_TOP_UP = 2001
    private const val ID_SUBSCRIPTION_EXPIRING = 2002
    private const val ID_SUBSCRIPTION_EXPIRED = 2003
    private const val ID_TRIAL_EXPIRING = 2004
    private const val ID_DEVICE_ADDED = 2005
    private const val ID_DEVICE_REMOVED = 2006
    private const val ID_DEVICE_SLOTS = 2007

    /**
     * Initializes notification channels on Android 8.0+ (API 26+).
     */
    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val isRu = appLocale(context).language.equals("ru", ignoreCase = true)

        val accountChannel = NotificationChannel(
            CHANNEL_ACCOUNT,
            if (isRu) "Аккаунт и баланс" else "Account & Balance",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = if (isRu) "Уведомления о пополнении баланса и операциях" else "Notifications about balance top-ups and billing"
            enableVibration(true)
        }

        val subscriptionChannel = NotificationChannel(
            CHANNEL_SUBSCRIPTION,
            if (isRu) "Подписка и тариф" else "Subscription & Plans",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = if (isRu) "Предупреждения об окончании подписки и триала" else "Alerts about subscription and trial expiration"
            enableVibration(true)
        }

        notificationManager.createNotificationChannel(accountChannel)
        notificationManager.createNotificationChannel(subscriptionChannel)
    }

    /**
     * Posts a notification when the user balance is topped up.
     */
    fun notifyBalanceTopUp(context: Context, addedRubles: Double, newBalanceRubles: Double) {
        val appContext = context.applicationContext
        createChannels(appContext)

        val isRu = appLocale(appContext).language.equals("ru", ignoreCase = true)
        val formattedAdded = String.format(java.util.Locale.US, "%.0f", addedRubles)
        val formattedTotal = String.format(java.util.Locale.US, "%.0f", newBalanceRubles)

        val title = if (isRu) "Баланс пополнен на $formattedAdded ₽" else "Balance topped up by $formattedAdded ₽"
        val message = if (isRu) "Текущий баланс: $formattedTotal ₽. Спасибо за выбор Paradise!" else "Current balance: $formattedTotal ₽. Thanks for choosing Paradise!"

        val pendingIntent = createContentIntent(appContext)

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ACCOUNT)
            .setSmallIcon(R.drawable.ic_stat_vpn)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(appContext).notify(ID_BALANCE_TOP_UP, notification)
        } catch (_: SecurityException) {
            // Notification permission might not be granted
        }
    }

    /**
     * Posts a notification when a subscription is expiring soon (e.g. 1-3 days remaining).
     */
    fun notifySubscriptionExpiring(context: Context, daysLeft: Int, tariffName: String?) {
        val appContext = context.applicationContext
        createChannels(appContext)

        // Deduplication: notify once per day count
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastDay = prefs.getInt(KEY_LAST_EXPIRING_NOTIFIED_DAY, -1)
        if (lastDay == daysLeft) return
        prefs.edit().putInt(KEY_LAST_EXPIRING_NOTIFIED_DAY, daysLeft).apply()

        val isRu = appLocale(appContext).language.equals("ru", ignoreCase = true)
        val name = tariffName?.takeIf { it.isNotBlank() } ?: if (isRu) "Подписка" else "Subscription"

        val title = if (isRu) {
            if (daysLeft == 1) "Подписка заканчивается завтра!" else "Подписка заканчивается через $daysLeft дн."
        } else {
            if (daysLeft == 1) "Subscription expires tomorrow!" else "Subscription expires in $daysLeft days"
        }

        val message = if (isRu) {
            "Тариф «$name» скоро завершится. Продлите подписку, чтобы не потерять доступ к VPN."
        } else {
            "Plan \"$name\" is expiring soon. Renew your subscription to maintain secure VPN access."
        }

        val pendingIntent = createContentIntent(appContext)

        val notification = NotificationCompat.Builder(appContext, CHANNEL_SUBSCRIPTION)
            .setSmallIcon(R.drawable.ic_stat_vpn)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(appContext).notify(ID_SUBSCRIPTION_EXPIRING, notification)
        } catch (_: SecurityException) {
            // Permission denied
        }
    }

    /**
     * Posts a notification when a subscription has expired.
     */
    fun notifySubscriptionExpired(context: Context, tariffName: String?) {
        val appContext = context.applicationContext
        createChannels(appContext)

        // Deduplication: notify at most once per 24 hours for expired state
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastNotified = prefs.getLong(KEY_LAST_EXPIRED_NOTIFIED_DATE, 0L)
        val now = System.currentTimeMillis()
        if (now - lastNotified < 24 * 60 * 60 * 1000L) return
        prefs.edit().putLong(KEY_LAST_EXPIRED_NOTIFIED_DATE, now).apply()

        val isRu = appLocale(appContext).language.equals("ru", ignoreCase = true)
        val name = tariffName?.takeIf { it.isNotBlank() } ?: if (isRu) "Подписка" else "Subscription"

        val title = if (isRu) "Срок действия подписки истёк" else "Your subscription has expired"
        val message = if (isRu) {
            "Тариф «$name» завершён. Откройте приложение для быстрого продления."
        } else {
            "Plan \"$name\" is expired. Open the app to renew your access."
        }

        val pendingIntent = createContentIntent(appContext)

        val notification = NotificationCompat.Builder(appContext, CHANNEL_SUBSCRIPTION)
            .setSmallIcon(R.drawable.ic_stat_vpn)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(appContext).notify(ID_SUBSCRIPTION_EXPIRED, notification)
        } catch (_: SecurityException) {
            // Permission denied
        }
    }

    /**
     * Posts a notification when a trial period is ending.
     */
    fun notifyTrialExpiring(context: Context, daysLeft: Int) {
        val appContext = context.applicationContext
        createChannels(appContext)

        val isRu = appLocale(appContext).language.equals("ru", ignoreCase = true)
        val title = if (isRu) "Пробный период завершается!" else "Trial period is ending!"
        val message = if (isRu) {
            "Осталось $daysLeft дн. бесплатного доступа. Оформите подписку для непрерывной защиты."
        } else {
            "$daysLeft days left of free trial. Subscribe to keep your VPN connection uninterrupted."
        }

        val pendingIntent = createContentIntent(appContext)

        val notification = NotificationCompat.Builder(appContext, CHANNEL_SUBSCRIPTION)
            .setSmallIcon(R.drawable.ic_stat_vpn)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(appContext).notify(ID_TRIAL_EXPIRING, notification)
        } catch (_: SecurityException) {
            // Permission denied
        }
    }

    /**
     * Posts a notification when a new device is connected to the subscription.
     */
    fun notifyDeviceAdded(context: Context, deviceName: String, totalDevices: Int, deviceLimit: Int) {
        val appContext = context.applicationContext
        createChannels(appContext)

        val isRu = appLocale(appContext).language.equals("ru", ignoreCase = true)
        val title = if (isRu) "Новое устройство подключено" else "New device connected"
        val message = if (isRu) {
            "К вашей подписке подключено «$deviceName» ($totalDevices из $deviceLimit устройств)."
        } else {
            "\"$deviceName\" connected to your subscription ($totalDevices of $deviceLimit devices)."
        }

        val pendingIntent = createContentIntent(appContext)

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ACCOUNT)
            .setSmallIcon(R.drawable.ic_stat_vpn)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(appContext).notify(ID_DEVICE_ADDED, notification)
        } catch (_: SecurityException) {
            // Permission denied
        }
    }

    /**
     * Posts a notification when a device is disconnected/removed.
     */
    fun notifyDeviceRemoved(context: Context, deviceName: String, totalDevices: Int, deviceLimit: Int) {
        val appContext = context.applicationContext
        createChannels(appContext)

        val isRu = appLocale(appContext).language.equals("ru", ignoreCase = true)
        val title = if (isRu) "Устройство отключено" else "Device disconnected"
        val message = if (isRu) {
            "Устройство «$deviceName» отключено от подписки ($totalDevices из $deviceLimit устройств)."
        } else {
            "Device \"$deviceName\" was disconnected ($totalDevices of $deviceLimit devices)."
        }

        val pendingIntent = createContentIntent(appContext)

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ACCOUNT)
            .setSmallIcon(R.drawable.ic_stat_vpn)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(appContext).notify(ID_DEVICE_REMOVED, notification)
        } catch (_: SecurityException) {
            // Permission denied
        }
    }

    /**
     * Posts a notification when device slots are purchased.
     */
    fun notifyDeviceSlotsPurchased(context: Context, addedCount: Int, newLimit: Int) {
        val appContext = context.applicationContext
        createChannels(appContext)

        val isRu = appLocale(appContext).language.equals("ru", ignoreCase = true)
        val title = if (isRu) {
            if (addedCount == 1) "Добавлен +1 слот устройства" else "Добавлено +$addedCount слотов устройств"
        } else {
            if (addedCount == 1) "+1 device slot added" else "+$addedCount device slots added"
        }
        val message = if (isRu) {
            "Лимит устройств увеличен. Теперь доступно до $newLimit устройств одновременно."
        } else {
            "Device limit increased. You can now use up to $newLimit devices simultaneously."
        }

        val pendingIntent = createContentIntent(appContext)

        val notification = NotificationCompat.Builder(appContext, CHANNEL_SUBSCRIPTION)
            .setSmallIcon(R.drawable.ic_stat_vpn)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(appContext).notify(ID_DEVICE_SLOTS, notification)
        } catch (_: SecurityException) {
            // Permission denied
        }
    }

    private fun createContentIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getActivity(context, 0, intent, flags)
    }
}
