package au.com.alive905.radio.reminders

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import java.util.concurrent.atomic.AtomicReference
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import au.com.alive905.radio.MainActivity
import au.com.alive905.radio.R
import au.com.alive905.radio.data.WakeUpAlarmConfig
import au.com.alive905.radio.player.RadioPlaybackService
import au.com.alive905.radio.security.PermissionGuard
import au.com.alive905.radio.ui.RadioPreferencesStore
import java.time.ZoneId
import java.time.ZonedDateTime

object WakeUpAlarmManager {

    private const val ACTION_WAKE_UP_ALARM = "au.com.alive905.radio.ACTION_WAKE_UP_ALARM"
    private const val ACTION_SNOOZE_ALARM = "au.com.alive905.radio.ACTION_SNOOZE_ALARM"
    private const val ACTION_DISMISS_ALARM = "au.com.alive905.radio.ACTION_DISMISS_ALARM"
    internal const val EXTRA_IS_SNOOZED = "au.com.alive905.radio.EXTRA_IS_SNOOZED"
    private const val REQUEST_CODE = 905_700
    private const val SNOOZE_TRIGGER_REQUEST_CODE = 905_704
    internal const val SNOOZE_REQUEST_CODE = 905_702
    internal const val DISMISS_REQUEST_CODE = 905_703

    fun computeNextTriggerEpochMs(
        config: WakeUpAlarmConfig,
        now: ZonedDateTime = ZonedDateTime.now(ZoneId.systemDefault())
    ): Long {
        val validDays = config.daysOfWeek.filter { it in 1..7 }.toSet()
        for (offsetDays in 0L..7L) {
            val candidateDate = now.toLocalDate().plusDays(offsetDays)
            val candidateZdt = candidateDate
                .atTime(config.hour.coerceIn(0, 23), config.minute.coerceIn(0, 59))
                .atZone(now.zone)
            if (!candidateZdt.isAfter(now)) continue
            if (validDays.isEmpty() || candidateDate.dayOfWeek.value in validDays) {
                return candidateZdt.toInstant().toEpochMilli()
            }
        }
        return now.plusDays(1L)
            .withHour(config.hour.coerceIn(0, 23))
            .withMinute(config.minute.coerceIn(0, 59))
            .withSecond(0)
            .withNano(0)
            .toInstant()
            .toEpochMilli()
    }

    private fun scheduleWithBestAvailablePrecision(
        context: Context,
        alarmManager: AlarmManager,
        triggerAtMs: Long,
        operationPi: PendingIntent
    ): Boolean {
        val canUseAlarmClock = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            alarmManager.canScheduleExactAlarms()
        if (canUseAlarmClock) {
            try {
                val showIntent = Intent(context, MainActivity::class.java).apply {
                    action = MainActivity.ACTION_SHORTCUT_LISTEN_LIVE
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val showPi = PendingIntent.getActivity(
                    context,
                    REQUEST_CODE + 10,
                    showIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerAtMs, showPi),
                    operationPi
                )
                return true
            } catch (_: SecurityException) {
                // Fall back to inexact Doze-friendly alarm if exact alarm permission was revoked
            } catch (_: Throwable) {
                // Fall through to inexact fallback below
            }
        }
        return try {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, operationPi)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun scheduleAlarm(context: Context, config: WakeUpAlarmConfig): Long? {
        if (!config.enabled) {
            cancelAlarm(context)
            return null
        }
        if (!PermissionGuard.hasNotificationPermission(context)) return null
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return null
        val triggerAtMs = computeNextTriggerEpochMs(config)
        val pi = buildPendingIntent(context)
        return if (scheduleWithBestAvailablePrecision(context, alarmManager, triggerAtMs, pi)) {
            triggerAtMs
        } else {
            null
        }
    }

    fun scheduleSnooze(context: Context, minutes: Int = 9): Long? {
        if (!PermissionGuard.hasNotificationPermission(context)) return null
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return null
        val snoozeAtMs = System.currentTimeMillis() + minutes.coerceIn(1, 60) * 60_000L
        val pi = buildSnoozeTriggerPendingIntent(context)
        return if (scheduleWithBestAvailablePrecision(context, alarmManager, snoozeAtMs, pi)) {
            snoozeAtMs
        } else {
            null
        }
    }

    fun cancelSnooze(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildSnoozeTriggerPendingIntent(context)
        alarmManager.cancel(pi)
        pi.cancel()
    }

    fun rescheduleSavedAlarm(context: Context) {
        val config = RadioPreferencesStore(context).loadWakeUpAlarm()
        if (config.enabled) {
            scheduleAlarm(context, config)
        } else {
            cancelAlarm(context)
        }
    }

    fun cancelAlarm(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildPendingIntent(context)
        alarmManager.cancel(pi)
        pi.cancel()
        cancelSnooze(context)
    }

    internal fun buildPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, WakeUpAlarmReceiver::class.java).apply {
            action = ACTION_WAKE_UP_ALARM
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    internal fun buildSnoozeTriggerPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, WakeUpAlarmReceiver::class.java).apply {
            action = ACTION_WAKE_UP_ALARM
            putExtra(EXTRA_IS_SNOOZED, true)
        }
        return PendingIntent.getBroadcast(
            context,
            SNOOZE_TRIGGER_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    internal fun buildSnoozePendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, WakeUpAlarmReceiver::class.java).apply {
            action = ACTION_SNOOZE_ALARM
        }
        return PendingIntent.getBroadcast(
            context,
            SNOOZE_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    internal fun buildDismissPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, WakeUpAlarmReceiver::class.java).apply {
            action = ACTION_DISMISS_ALARM
        }
        return PendingIntent.getBroadcast(
            context,
            DISMISS_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    internal fun isSnoozeAction(action: String?): Boolean = action == ACTION_SNOOZE_ALARM

    internal fun isDismissAction(action: String?): Boolean = action == ACTION_DISMISS_ALARM
}

class WakeUpAlarmReceiver : BroadcastReceiver() {

    companion object {
        private const val CHANNEL_ID = "alive905_wake_up_alarm"
        private const val CHANNEL_NAME = "Wake-Up Radio Alarm"
        private const val NOTIFICATION_ID = 905_701
        private val activeFallbackRingtone = AtomicReference<Ringtone?>(null)
        private val fallbackHandler = Handler(Looper.getMainLooper())
        private val pendingStopRunnable = AtomicReference<Runnable?>(null)

        fun stopLocalFallbackTone() {
            pendingStopRunnable.getAndSet(null)?.let { fallbackHandler.removeCallbacks(it) }
            activeFallbackRingtone.getAndSet(null)?.let { rt ->
                try {
                    if (rt.isPlaying) rt.stop()
                } catch (_: Throwable) {
                }
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val incomingAction = intent?.action ?: return
        val prefsStore = RadioPreferencesStore(context)
        val config = prefsStore.loadWakeUpAlarm()
        val snoozeMins = config.snoozeMinutes.coerceIn(1, 60)

        if (WakeUpAlarmManager.isSnoozeAction(incomingAction)) {
            stopLocalFallbackTone()
            stopLiveAlarmPlayback(context)
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)?.cancel(NOTIFICATION_ID)
            WakeUpAlarmManager.scheduleSnooze(context, minutes = snoozeMins)
            return
        }
        if (WakeUpAlarmManager.isDismissAction(incomingAction)) {
            stopLocalFallbackTone()
            stopLiveAlarmPlayback(context)
            WakeUpAlarmManager.cancelSnooze(context)
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)?.cancel(NOTIFICATION_ID)
            return
        }
        if (!PermissionGuard.hasNotificationPermission(context)) return
        val isSnoozed = intent.getBooleanExtra(WakeUpAlarmManager.EXTRA_IS_SNOOZED, false)
        if (!config.enabled && !isSnoozed) return

        if (!isSnoozed) {
            if (config.daysOfWeek.isNotEmpty()) {
                WakeUpAlarmManager.scheduleAlarm(context, config)
            } else {
                prefsStore.saveWakeUpAlarm(config.copy(enabled = false))
            }
        }

        val isOnline = hasActiveInternet(context)
        if (isOnline) {
            val svcIntent = Intent(context, RadioPlaybackService::class.java).apply {
                action = RadioPlaybackService.ACTION_START_WAKE_UP_ALARM
            }
            try {
                ContextCompat.startForegroundService(context, svcIntent)
                postAlarmNotification(
                    context = context,
                    title = "Good Morning • Alive 90.5FM",
                    body = "Starting live radio with a gentle wake-up fade-in.",
                    snoozeMinutes = snoozeMins
                )
                return
            } catch (_: Throwable) {
            }
        }

        playLocalFallbackTone(context)
        postAlarmNotification(
            context = context,
            title = if (isOnline) "Alive 90.5FM Wake-Up Alarm" else "Alive 90.5FM Wake-Up Alarm (Offline)",
            body = if (isOnline) {
                "Playing local alarm tone — tap to open Alive 90.5FM and start live radio."
            } else {
                "No internet connection detected. Playing local alarm tone — tap to open Alive 90.5FM."
            },
            snoozeMinutes = snoozeMins
        )
    }

    private fun hasActiveInternet(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (_: Throwable) {
            false
        }
    }

    private fun playLocalFallbackTone(context: Context) {
        try {
            stopLocalFallbackTone()
            val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: return
            val ringtone = RingtoneManager.getRingtone(context.applicationContext, alarmUri) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ringtone.audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            }
            activeFallbackRingtone.set(ringtone)
            ringtone.play()
            val stopTask = Runnable { stopLocalFallbackTone() }
            pendingStopRunnable.set(stopTask)
            fallbackHandler.postDelayed(stopTask, 25_000L)
        } catch (_: Throwable) {
        }
    }

    private fun stopLiveAlarmPlayback(context: Context) {
        try {
            val svcIntent = Intent(context, RadioPlaybackService::class.java).apply {
                action = RadioPlaybackService.ACTION_STOP_STREAM
            }
            context.startService(svcIntent)
        } catch (_: Throwable) {
        }
    }

    private fun postAlarmNotification(context: Context, title: String, body: String, snoozeMinutes: Int = 9) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Wake-Up Radio Alarm notifications for Alive 90.5FM."
        }
        manager.createNotificationChannel(channel)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = MainActivity.ACTION_SHORTCUT_LISTEN_LIVE
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozePi = WakeUpAlarmManager.buildSnoozePendingIntent(context)
        val dismissPi = WakeUpAlarmManager.buildDismissPendingIntent(context)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_alive905)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .addAction(0, "Snooze (${snoozeMinutes}m)", snoozePi)
            .addAction(0, "Dismiss / Stop", dismissPi)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        manager.notify(NOTIFICATION_ID, notification)
    }
}
