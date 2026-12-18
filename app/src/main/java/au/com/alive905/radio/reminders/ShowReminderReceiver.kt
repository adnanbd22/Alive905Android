package au.com.alive905.radio.reminders

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import au.com.alive905.radio.MainActivity
import au.com.alive905.radio.R
import au.com.alive905.radio.security.PermissionGuard

class ShowReminderReceiver : BroadcastReceiver() {

    companion object {
        private const val CHANNEL_ID = "alive905_show_reminders"
        private const val CHANNEL_NAME = "Show Reminders"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val showId = intent?.getStringExtra(ShowReminderManager.EXTRA_SHOW_ID).orEmpty()
        val showName = intent?.getStringExtra(ShowReminderManager.EXTRA_SHOW_NAME).orEmpty()
        val startTime = intent?.getStringExtra(ShowReminderManager.EXTRA_START_TIME).orEmpty()
        if (showId.isBlank() || showName.isBlank()) return

        if (!PermissionGuard.hasNotificationPermission(context)) return

        // Re-schedule automatically for next week's broadcast
        ShowReminderManager.rescheduleSavedReminder(context, showId)

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Reminders 10 minutes before your favourite Alive 90.5FM shows go on air."
        }
        manager.createNotificationChannel(channel)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_SHOW_ID, showId)
        }
        val contentPi = PendingIntent.getActivity(
            context,
            showId.hashCode() and 0x7FFFFFFF,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val bodyText = if (startTime.isNotBlank()) {
            "Starts at $startTime (in ${ShowReminderManager.LEAD_MINUTES} minutes) on Alive 90.5FM."
        } else {
            "Starting in ${ShowReminderManager.LEAD_MINUTES} minutes on Alive 90.5FM."
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_alive905)
            .setContentTitle("$showName is on soon")
            .setContentText(bodyText)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        manager.notify(showId.hashCode() and 0x7FFFFFFF, notification)
    }
}
