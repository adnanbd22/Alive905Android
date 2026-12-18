package au.com.alive905.radio.security

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

enum class PermissionGatedFeature(
    val featureTitle: String,
    val requirementSummary: String,
    val actionNote: String
) {
    LIVE_PLAYBACK(
        featureTitle = "Live Radio Playback",
        requirementSummary = "The App requires notification permission to display live playback controls and keep audio running in the background.",
        actionNote = "Please allow notification permission so live radio playback can work."
    ),
    ON_DEMAND_PLAYBACK(
        featureTitle = "On-Demand Episode Playback",
        requirementSummary = "The App requires notification permission to display episode playback controls and keep audio running in the background.",
        actionNote = "Please allow notification permission so episode playback can work."
    ),
    SHOW_REMINDER(
        featureTitle = "Show Reminders",
        requirementSummary = "The App requires notification permission to alert you 10 minutes before your chosen show goes on air.",
        actionNote = "Please allow notification permission so show reminders can work."
    ),
    WAKE_UP_ALARM(
        featureTitle = "Wake-Up Radio Alarm",
        requirementSummary = "The App requires notification permission to launch morning radio playback and display wake-up alarm controls.",
        actionNote = "Please allow notification permission so your wake-up alarm can work."
    ),
    NEW_EPISODE_ALERTS(
        featureTitle = "New Episode Alerts",
        requirementSummary = "The App requires notification permission to notify you when your favourited shows publish new On-Demand episodes.",
        actionNote = "Please allow notification permission so new episode alerts can work."
    )
}

/**
 * Enforces explicit Android notification permission before executing notification-dependent
 * or foreground-media tasks across UI, ViewModel, Service, BroadcastReceiver, and Quick Settings Tile.
 */
object PermissionGuard {

    fun hasNotificationPermission(context: Context): Boolean {
        val notificationsEnabled = try {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        } catch (_: Throwable) {
            false
        }
        if (!notificationsEnabled) return false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return true
    }

    /**
     * Returns true when the OS will display the native Android POST_NOTIFICATIONS runtime popup
     * (Android 13+ before permanent denial). Returns false on Android < 13 or after permanent denial,
     * indicating the user must re-enable notifications via Android App Settings.
     */
    fun canRequestRuntimeNotificationDialog(
        activity: Activity?,
        hasRequestedBefore: Boolean
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        if (activity == null) return false
        if (!hasRequestedBefore) return true
        return ActivityCompat.shouldShowRequestPermissionRationale(
            activity,
            Manifest.permission.POST_NOTIFICATIONS
        )
    }
}
