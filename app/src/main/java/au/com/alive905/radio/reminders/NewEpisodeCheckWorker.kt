package au.com.alive905.radio.reminders

import kotlinx.coroutines.CancellationException
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import au.com.alive905.radio.MainActivity
import au.com.alive905.radio.R
import au.com.alive905.radio.data.MetaRadioRepository
import au.com.alive905.radio.data.StationCacheStorage
import au.com.alive905.radio.security.PermissionGuard
import au.com.alive905.radio.ui.RadioPreferencesStore
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object NewEpisodeAlertScheduler {

    private const val UNIQUE_WORK_NAME = "alive905_new_episode_alerts"

    fun syncSchedule(context: Context, enabled: Boolean) {
        val appContext = context.applicationContext
        val wm = try {
            WorkManager.getInstance(appContext)
        } catch (_: Throwable) {
            return
        }
        if (!enabled || !PermissionGuard.hasNotificationPermission(appContext)) {
            wm.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.UNMETERED)
            .setRequiresBatteryNotLow(true)
            .build()
        val request = PeriodicWorkRequestBuilder<NewEpisodeCheckWorker>(6L, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        wm.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}

class NewEpisodeCheckWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val TRACKER_PREFS = "alive905_new_episode_tracker"
        private const val KEY_LAST_SEEN_MAP = "last_seen_clip_by_show_json"
        private const val CHANNEL_ID = "alive905_new_episodes"
        private const val CHANNEL_NAME = "New On-Demand Episodes"
    }

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        if (!PermissionGuard.hasNotificationPermission(ctx)) {
            return Result.success()
        }
        val prefsStore = RadioPreferencesStore(ctx)
        if (!prefsStore.loadNewEpisodeAlertsEnabled()) {
            return Result.success()
        }
        val favIds = prefsStore.loadFavouriteShowIds()
        if (favIds.isEmpty()) {
            return Result.success()
        }

        val catalog = StationCacheStorage(ctx).loadCatalog()?.programs.orEmpty()
        val favPrograms = catalog.filter { it.id in favIds }.take(12)
        if (favPrograms.isEmpty()) {
            return Result.success()
        }

        val repo = MetaRadioRepository()
        val trackerPrefs = ctx.getSharedPreferences(TRACKER_PREFS, Context.MODE_PRIVATE)
        val lastSeenJson = try {
            JSONObject(trackerPrefs.getString(KEY_LAST_SEEN_MAP, "{}") ?: "{}")
        } catch (_: Throwable) {
            JSONObject()
        }

        val orgPrograms = try {
            repo.fetchOmnyOrgPrograms()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            emptyList()
        }

        var updatedSeen = false
        for (program in favPrograms) {
            val resolved = repo.resolveOmnyShowForProgram(program, orgPrograms)
            val slug = resolved?.slug ?: repo.generateOmnySlugCandidates(program).firstOrNull() ?: continue
            val pageUrl = resolved?.publishedUrl
                ?: program.omnyShowUrl
                ?: "https://omny.fm/shows/$slug"

            val latestClip = repo.fetchOmnyClipsForShow(
                programId = resolved?.programId,
                showSlug = slug,
                omnyPageUrl = pageUrl,
                pageSize = 2
            ).getOrNull()?.clips?.firstOrNull() ?: continue

            val previousClipId = lastSeenJson.optString(program.id, "").trim()
            if (previousClipId.isEmpty()) {
                lastSeenJson.put(program.id, latestClip.id)
                updatedSeen = true
            } else if (previousClipId != latestClip.id) {
                lastSeenJson.put(program.id, latestClip.id)
                updatedSeen = true
                val rawTitle = latestClip.title.trim()
                val bodySummary = if (rawTitle.isNotBlank() && !rawTitle.equals(program.name, ignoreCase = true)) {
                    rawTitle
                } else {
                    "A new On-Demand episode of ${program.name} is ready to play."
                }
                postNewEpisodeNotification(
                    context = ctx,
                    showId = program.id,
                    showName = program.name,
                    episodeTitle = bodySummary
                )
            }
        }

        if (updatedSeen) {
            trackerPrefs.edit { putString(KEY_LAST_SEEN_MAP, lastSeenJson.toString()) }
        }
        return Result.success()
    }

    private fun postNewEpisodeNotification(
        context: Context,
        showId: String,
        showName: String,
        episodeTitle: String
    ) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Alerts when your favourited Alive 90.5FM shows publish a new On-Demand episode."
        }
        manager.createNotificationChannel(channel)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_SHOW_ID, showId)
        }
        val notifId = ("new_ep_$showId").hashCode() and 0x7FFFFFFF
        val contentPi = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_alive905)
            .setContentTitle("New Episode: $showName")
            .setContentText(episodeTitle)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        manager.notify(notifId, notification)
    }
}
