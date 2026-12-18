package au.com.alive905.radio.ui

import android.content.Context
import androidx.core.content.edit
import au.com.alive905.radio.data.EpisodeBookmark
import au.com.alive905.radio.data.OmnyClipInfo
import au.com.alive905.radio.data.QueuedEpisodeItem
import au.com.alive905.radio.data.SavedSongEntry
import au.com.alive905.radio.data.ListeningStats
import au.com.alive905.radio.data.WakeUpAlarmConfig
import au.com.alive905.radio.ui.theme.ThemePreference
import org.json.JSONArray
import org.json.JSONObject

/**
 * Encapsulates all SharedPreferences persistence for user settings, favourites,
 * show reminders, on-demand playback speed, clip resume positions, and Continue Listening.
 */
internal class RadioPreferencesStore(context: Context) {

    companion object {
        private const val PREFS_NAME = "alive905_prefs"
        private const val KEY_THEME_PREFERENCE = "theme_preference"
        private const val KEY_FAVOURITE_SHOWS = "favourite_show_ids"
        private const val KEY_REMINDER_SHOWS = "reminder_show_ids"
        private const val KEY_CLIP_POSITIONS = "clip_positions_json"
        private const val KEY_CONTINUE_LISTENING = "continue_listening_json"
        private const val KEY_PLAYBACK_SPEED = "on_demand_playback_speed"
        private const val KEY_SHOW_PLAYBACK_SPEEDS = "show_playback_speeds_json"
        private const val KEY_ON_DEMAND_QUEUE = "on_demand_queue_json"
        private const val KEY_SAVED_SONGS = "saved_songs_json"
        private const val KEY_WAKE_UP_ALARM = "wake_up_alarm_json"
        private const val KEY_NEW_EPISODE_ALERTS = "new_episode_alerts_enabled"
        private const val KEY_VOICE_BOOST = "on_demand_voice_boost"
        private const val KEY_TRIM_SILENCE = "on_demand_trim_silence"
        private const val KEY_WARN_METERED_DATA = "warn_on_metered_data"
        private const val KEY_LOW_DATA_STREAM_MODE = "low_data_stream_mode"
        private const val KEY_DOWNLOAD_WIFI_ONLY = "download_over_wifi_only"
        private const val KEY_AUTO_DELETE_PLAYED = "auto_delete_played_downloads"
        private const val KEY_KEEP_SCREEN_AWAKE = "keep_screen_awake_listen"
        private const val KEY_LISTENING_STATS = "local_listening_stats_json"
        private const val KEY_AUTO_QUEUE_NEXT = "auto_queue_next_episode"
        private const val KEY_VAULT_MAX_BYTES = "vault_max_bytes"
        private const val KEY_LARGE_TEXT_ACCESSIBILITY = "large_text_accessibility_mode"
        private const val KEY_COMPLETED_CLIP_IDS = "completed_clip_ids_json"
        private const val KEY_EPISODE_BOOKMARKS = "episode_bookmarks_json"
        private const val KEY_HIDE_COMPLETED_EPISODES = "hide_completed_episodes"
        private const val KEY_RESUME_ON_BT_RECONNECT = "resume_on_bt_reconnect"
        private const val KEY_CUSTOM_SLEEP_MINUTES = "custom_sleep_minutes"
        private const val KEY_BEDTIME_MODE = "bedtime_mode_enabled"
        private const val KEY_CMCD_TELEMETRY = "cmcd_telemetry_enabled"
        val PLAYBACK_SPEEDS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadThemePreference(): ThemePreference {
        val raw = prefs.getString(KEY_THEME_PREFERENCE, ThemePreference.SYSTEM.name)
        return runCatching { ThemePreference.valueOf(raw ?: ThemePreference.SYSTEM.name) }
            .getOrDefault(ThemePreference.SYSTEM)
    }

    fun saveThemePreference(preference: ThemePreference) {
        prefs.edit { putString(KEY_THEME_PREFERENCE, preference.name) }
    }

    fun loadFavouriteShowIds(): Set<String> =
        prefs.getStringSet(KEY_FAVOURITE_SHOWS, emptySet())?.toSet().orEmpty()

    fun saveFavouriteShowIds(ids: Set<String>) {
        prefs.edit { putStringSet(KEY_FAVOURITE_SHOWS, ids) }
    }

    fun loadReminderShowIds(): Set<String> =
        prefs.getStringSet(KEY_REMINDER_SHOWS, emptySet())?.toSet().orEmpty()

    fun saveReminderShowIds(ids: Set<String>) {
        prefs.edit { putStringSet(KEY_REMINDER_SHOWS, ids) }
    }

    fun loadPlaybackSpeed(): Float {
        val saved = prefs.getFloat(KEY_PLAYBACK_SPEED, 1.0f)
        return if (saved in PLAYBACK_SPEEDS) saved else 1.0f
    }

    fun savePlaybackSpeed(speed: Float) {
        val valid = if (speed in PLAYBACK_SPEEDS) speed else 1.0f
        prefs.edit { putFloat(KEY_PLAYBACK_SPEED, valid) }
    }

    fun loadShowPlaybackSpeeds(): Map<String, Float> {
        val raw = prefs.getString(KEY_SHOW_PLAYBACK_SPEEDS, null) ?: return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val map = linkedMapOf<String, Float>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val showId = keys.next()
                val sp = obj.optDouble(showId, 1.0).toFloat()
                if (sp in PLAYBACK_SPEEDS) {
                    map[showId] = sp
                }
            }
            map
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    fun saveShowPlaybackSpeed(showId: String, speed: Float) {
        if (showId.isBlank()) return
        val valid = if (speed in PLAYBACK_SPEEDS) speed else 1.0f
        val current = loadShowPlaybackSpeeds().toMutableMap()
        current[showId] = valid
        val obj = JSONObject()
        current.forEach { entry -> obj.put(entry.key, entry.value.toDouble()) }
        prefs.edit { putString(KEY_SHOW_PLAYBACK_SPEEDS, obj.toString()) }
    }

    fun loadClipPositions(): Map<String, Long> {
        val raw = prefs.getString(KEY_CLIP_POSITIONS, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val map = linkedMapOf<String, Long>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optLong(k, 0L)
                if (v > 0L) map[k] = v
            }
            map
        }.getOrDefault(emptyMap())
    }

    fun saveClipPositions(positions: Map<String, Long>) {
        val obj = JSONObject()
        positions.forEach { entry -> obj.put(entry.key, entry.value) }
        prefs.edit { putString(KEY_CLIP_POSITIONS, obj.toString()) }
    }

    fun loadContinueListening(): ContinueListeningEntry? {
        val raw = prefs.getString(KEY_CONTINUE_LISTENING, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val clipId = obj.optString("clipId", "").trim()
            val audioUrl = obj.optString("audioUrl", "").trim()
            val title = obj.optString("title", "").trim()
            if (clipId.isEmpty() || audioUrl.isEmpty() || title.isEmpty()) return@runCatching null
            val posMs = obj.optLong("positionMs", 0L)
            val durMs = obj.optLong("durationMs", 0L)
            val normalizedPos = PlaybackSessionController.normalizeSavedResumePositionMs(posMs, durMs)
                ?: return@runCatching null
            ContinueListeningEntry(
                clip = OmnyClipInfo(
                    id = clipId,
                    title = title,
                    description = obj.optString("description", ""),
                    audioUrl = audioUrl,
                    imageUrl = obj.optString("imageUrl", "").takeIf { it.startsWith("http") },
                    publishedUtc = obj.optString("publishedUtc", ""),
                    durationSeconds = (durMs / 1000.0).coerceAtLeast(0.0),
                    clipUrl = obj.optString("clipUrl", "").takeIf { it.startsWith("http") }
                ),
                showId = obj.optString("showId", ""),
                showName = obj.optString("showName", ""),
                positionMs = normalizedPos,
                durationMs = durMs
            )
        }.getOrNull()
    }

    fun saveContinueListening(entry: ContinueListeningEntry) {
        val obj = JSONObject().apply {
            put("clipId", entry.clip.id)
            put("title", entry.clip.title)
            put("description", entry.clip.description)
            put("audioUrl", entry.clip.audioUrl)
            put("imageUrl", entry.clip.imageUrl ?: JSONObject.NULL)
            put("publishedUtc", entry.clip.publishedUtc)
            put("clipUrl", entry.clip.clipUrl ?: JSONObject.NULL)
            put("showId", entry.showId)
            put("showName", entry.showName)
            put("positionMs", entry.positionMs)
            put("durationMs", entry.durationMs)
        }
        prefs.edit { putString(KEY_CONTINUE_LISTENING, obj.toString()) }
    }

    fun clearContinueListening() {
        prefs.edit { remove(KEY_CONTINUE_LISTENING) }
    }

    fun loadOnDemandQueue(): List<QueuedEpisodeItem> {
        val raw = prefs.getString(KEY_ON_DEMAND_QUEUE, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val clipId = obj.optString("clipId", "").trim()
                    val audioUrl = obj.optString("audioUrl", "").trim()
                    val title = obj.optString("title", "").trim()
                    if (clipId.isEmpty() || audioUrl.isEmpty() || title.isEmpty()) continue
                    add(
                        QueuedEpisodeItem(
                            clip = OmnyClipInfo(
                                id = clipId,
                                title = title,
                                description = obj.optString("description", ""),
                                audioUrl = audioUrl,
                                imageUrl = obj.optString("imageUrl", "").takeIf { it.startsWith("http") },
                                publishedUtc = obj.optString("publishedUtc", ""),
                                durationSeconds = obj.optDouble("durationSeconds", 0.0).takeIf { !it.isNaN() && it > 0.0 } ?: 0.0,
                                clipUrl = obj.optString("clipUrl", "").takeIf { it.startsWith("http") }
                            ),
                            showId = obj.optString("showId", ""),
                            showName = obj.optString("showName", ""),
                            addedAtEpochMs = obj.optLong("addedAtEpochMs", 0L)
                        )
                    )
                }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun saveOnDemandQueue(queue: List<QueuedEpisodeItem>) {
        val arr = JSONArray()
        queue.take(50).forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("clipId", item.clip.id)
                    put("title", item.clip.title)
                    put("description", item.clip.description)
                    put("audioUrl", item.clip.audioUrl)
                    put("imageUrl", item.clip.imageUrl ?: JSONObject.NULL)
                    put("publishedUtc", item.clip.publishedUtc)
                    put("durationSeconds", item.clip.durationSeconds)
                    put("clipUrl", item.clip.clipUrl ?: JSONObject.NULL)
                    put("showId", item.showId)
                    put("showName", item.showName)
                    put("addedAtEpochMs", item.addedAtEpochMs)
                }
            )
        }
        prefs.edit { putString(KEY_ON_DEMAND_QUEUE, arr.toString()) }
    }

    fun loadSavedSongs(): List<SavedSongEntry> {
        val raw = prefs.getString(KEY_SAVED_SONGS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").trim()
                    val title = obj.optString("title", "").trim()
                    if (id.isEmpty() || title.isEmpty()) continue
                    add(
                        SavedSongEntry(
                            id = id,
                            title = title,
                            artist = obj.optString("artist", ""),
                            album = obj.optString("album", ""),
                            artworkUrl = obj.optString("artworkUrl", "").takeIf { it.startsWith("http") },
                            showName = obj.optString("showName", ""),
                            savedAtEpochMs = obj.optLong("savedAtEpochMs", 0L)
                        )
                    )
                }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun saveSavedSongs(songs: List<SavedSongEntry>) {
        val arr = JSONArray()
        songs.take(200).forEach { song ->
            arr.put(
                JSONObject().apply {
                    put("id", song.id)
                    put("title", song.title)
                    put("artist", song.artist)
                    put("album", song.album)
                    put("artworkUrl", song.artworkUrl ?: JSONObject.NULL)
                    put("showName", song.showName)
                    put("savedAtEpochMs", song.savedAtEpochMs)
                }
            )
        }
        prefs.edit { putString(KEY_SAVED_SONGS, arr.toString()) }
    }

    fun loadWakeUpAlarm(): WakeUpAlarmConfig {
        val raw = prefs.getString(KEY_WAKE_UP_ALARM, null) ?: return WakeUpAlarmConfig()
        return try {
            val obj = JSONObject(raw)
            val daysArr = obj.optJSONArray("daysOfWeek")
            val days = buildSet {
                if (daysArr != null) {
                    for (i in 0 until daysArr.length()) {
                        val d = daysArr.optInt(i, -1)
                        if (d in 1..7) add(d)
                    }
                }
            }
            WakeUpAlarmConfig(
                enabled = obj.optBoolean("enabled", false),
                hour = obj.optInt("hour", 7).coerceIn(0, 23),
                minute = obj.optInt("minute", 0).coerceIn(0, 59),
                daysOfWeek = days,
                label = obj.optString("label", "Wake Up to Alive 90.5FM"),
                snoozeMinutes = obj.optInt("snoozeMinutes", 9).coerceIn(1, 60)
            )
        } catch (_: Throwable) {
            WakeUpAlarmConfig()
        }
    }

    fun saveWakeUpAlarm(config: WakeUpAlarmConfig) {
        val daysArr = JSONArray()
        config.daysOfWeek.filter { it in 1..7 }.sorted().forEach { daysArr.put(it) }
        val obj = JSONObject().apply {
            put("enabled", config.enabled)
            put("hour", config.hour)
            put("minute", config.minute)
            put("daysOfWeek", daysArr)
            put("label", config.label)
            put("snoozeMinutes", config.snoozeMinutes.coerceIn(1, 60))
        }
        prefs.edit { putString(KEY_WAKE_UP_ALARM, obj.toString()) }
    }

    fun loadNewEpisodeAlertsEnabled(): Boolean = prefs.getBoolean(KEY_NEW_EPISODE_ALERTS, false)

    fun saveNewEpisodeAlertsEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_NEW_EPISODE_ALERTS, enabled) }
    }

    fun loadVoiceBoostEnabled(): Boolean = prefs.getBoolean(KEY_VOICE_BOOST, false)

    fun saveVoiceBoostEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_VOICE_BOOST, enabled) }
    }

    fun loadTrimSilenceEnabled(): Boolean = prefs.getBoolean(KEY_TRIM_SILENCE, false)

    fun saveTrimSilenceEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_TRIM_SILENCE, enabled) }
    }

    fun loadWarnOnMeteredData(): Boolean = prefs.getBoolean(KEY_WARN_METERED_DATA, false)

    fun saveWarnOnMeteredData(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_WARN_METERED_DATA, enabled) }
    }

    fun loadLowDataStreamModeEnabled(): Boolean = prefs.getBoolean(KEY_LOW_DATA_STREAM_MODE, false)

    fun saveLowDataStreamModeEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_LOW_DATA_STREAM_MODE, enabled) }
    }

    fun loadDownloadOverWifiOnly(): Boolean = prefs.getBoolean(KEY_DOWNLOAD_WIFI_ONLY, false)

    fun saveDownloadOverWifiOnly(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_DOWNLOAD_WIFI_ONLY, enabled) }
    }

    fun loadAutoDeletePlayedDownloads(): Boolean = prefs.getBoolean(KEY_AUTO_DELETE_PLAYED, false)

    fun saveAutoDeletePlayedDownloads(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_AUTO_DELETE_PLAYED, enabled) }
    }

    fun loadKeepScreenAwakeOnListen(): Boolean = prefs.getBoolean(KEY_KEEP_SCREEN_AWAKE, false)

    fun saveKeepScreenAwakeOnListen(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_KEEP_SCREEN_AWAKE, enabled) }
    }

    fun loadListeningStats(): ListeningStats {
        val raw = prefs.getString(KEY_LISTENING_STATS, null) ?: return ListeningStats()
        return runCatching {
            val obj = JSONObject(raw)
            val showsObj = obj.optJSONObject("showListeningSeconds")
            val showsMap = linkedMapOf<String, Long>()
            if (showsObj != null) {
                val keys = showsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = showsObj.optLong(k, 0L)
                    if (k.isNotBlank() && v > 0L) showsMap[k] = v
                }
            }
            ListeningStats(
                totalListeningSeconds = obj.optLong("totalListeningSeconds", 0L).coerceAtLeast(0L),
                liveListeningSeconds = obj.optLong("liveListeningSeconds", 0L).coerceAtLeast(0L),
                onDemandListeningSeconds = obj.optLong("onDemandListeningSeconds", 0L).coerceAtLeast(0L),
                showListeningSeconds = showsMap,
                completedEpisodesCount = obj.optInt("completedEpisodesCount", 0).coerceAtLeast(0)
            )
        }.getOrDefault(ListeningStats())
    }

    fun saveListeningStats(stats: ListeningStats) {
        val boundedShows = stats.showListeningSeconds.entries
            .filter { it.key.isNotBlank() && it.value > 0L }
            .sortedByDescending { it.value }
            .take(50)
        val showsObj = JSONObject()
        boundedShows.forEach { showsObj.put(it.key, it.value) }
        val obj = JSONObject().apply {
            put("totalListeningSeconds", stats.totalListeningSeconds.coerceAtLeast(0L))
            put("liveListeningSeconds", stats.liveListeningSeconds.coerceAtLeast(0L))
            put("onDemandListeningSeconds", stats.onDemandListeningSeconds.coerceAtLeast(0L))
            put("showListeningSeconds", showsObj)
            put("completedEpisodesCount", stats.completedEpisodesCount.coerceAtLeast(0))
        }
        prefs.edit { putString(KEY_LISTENING_STATS, obj.toString()) }
    }

    fun clearListeningStats() {
        prefs.edit { remove(KEY_LISTENING_STATS) }
    }

    fun loadAutoQueueNextEpisode(): Boolean =
        prefs.getBoolean(KEY_AUTO_QUEUE_NEXT, false)

    fun saveAutoQueueNextEpisode(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_AUTO_QUEUE_NEXT, enabled) }
    }

    fun loadVaultMaxBytes(): Long =
        prefs.getLong(KEY_VAULT_MAX_BYTES, 0L).coerceAtLeast(0L)

    fun saveVaultMaxBytes(maxBytes: Long) {
        prefs.edit { putLong(KEY_VAULT_MAX_BYTES, maxBytes.coerceAtLeast(0L)) }
    }

    fun loadLargeTextAccessibilityMode(): Boolean =
        prefs.getBoolean(KEY_LARGE_TEXT_ACCESSIBILITY, false)

    fun saveLargeTextAccessibilityMode(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_LARGE_TEXT_ACCESSIBILITY, enabled) }
    }

    fun loadCompletedClipIds(): Set<String> {
        val raw = prefs.getString(KEY_COMPLETED_CLIP_IDS, null).orEmpty()
        if (raw.isBlank()) return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            val out = LinkedHashSet<String>()
            for (i in 0 until arr.length()) {
                val id = arr.optString(i, "").trim()
                if (id.isNotEmpty()) out.add(id)
            }
            out.toSet()
        }.getOrDefault(emptySet())
    }

    fun saveCompletedClipIds(ids: Set<String>) {
        val trimmed = ids.toList().takeLast(250)
        val arr = JSONArray()
        trimmed.forEach { arr.put(it) }
        prefs.edit { putString(KEY_COMPLETED_CLIP_IDS, arr.toString()) }
    }

    fun loadEpisodeBookmarks(): List<EpisodeBookmark> {
        val raw = prefs.getString(KEY_EPISODE_BOOKMARKS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").trim()
                    val clipId = obj.optString("clipId", "").trim()
                    if (id.isEmpty() || clipId.isEmpty()) continue
                    add(
                        EpisodeBookmark(
                            id = id,
                            clipId = clipId,
                            showId = obj.optString("showId", ""),
                            showName = obj.optString("showName", ""),
                            episodeTitle = obj.optString("episodeTitle", ""),
                            positionMs = obj.optLong("positionMs", 0L).coerceAtLeast(0L),
                            note = obj.optString("note", ""),
                            createdAtEpochMs = obj.optLong("createdAtEpochMs", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveEpisodeBookmarks(bookmarks: List<EpisodeBookmark>) {
        val arr = JSONArray()
        bookmarks.take(200).forEach { bm ->
            arr.put(
                JSONObject()
                    .put("id", bm.id)
                    .put("clipId", bm.clipId)
                    .put("showId", bm.showId)
                    .put("showName", bm.showName)
                    .put("episodeTitle", bm.episodeTitle)
                    .put("positionMs", bm.positionMs.coerceAtLeast(0L))
                    .put("note", bm.note)
                    .put("createdAtEpochMs", bm.createdAtEpochMs)
            )
        }
        prefs.edit { putString(KEY_EPISODE_BOOKMARKS, arr.toString()) }
    }

    fun loadHideCompletedEpisodes(): Boolean =
        prefs.getBoolean(KEY_HIDE_COMPLETED_EPISODES, false)

    fun saveHideCompletedEpisodes(hide: Boolean) {
        prefs.edit { putBoolean(KEY_HIDE_COMPLETED_EPISODES, hide) }
    }

    fun loadResumeOnBluetoothReconnect(): Boolean =
        prefs.getBoolean(KEY_RESUME_ON_BT_RECONNECT, false)

    fun saveResumeOnBluetoothReconnect(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_RESUME_ON_BT_RECONNECT, enabled) }
    }

    fun loadCustomSleepMinutes(): Int =
        prefs.getInt(KEY_CUSTOM_SLEEP_MINUTES, 20).coerceIn(1, 240)

    fun saveCustomSleepMinutes(minutes: Int) {
        prefs.edit { putInt(KEY_CUSTOM_SLEEP_MINUTES, minutes.coerceIn(1, 240)) }
    }

    fun loadBedtimeModeEnabled(): Boolean = prefs.getBoolean(KEY_BEDTIME_MODE, false)

    fun saveBedtimeModeEnabled(enabled: Boolean) = prefs.edit { putBoolean(KEY_BEDTIME_MODE, enabled) }

    fun loadCmcdTelemetryEnabled(): Boolean =
        prefs.getBoolean(KEY_CMCD_TELEMETRY, false)

    fun saveCmcdTelemetryEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_CMCD_TELEMETRY, enabled) }
    }
}
