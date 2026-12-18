package au.com.alive905.radio.data

import android.content.Context
import androidx.core.content.edit
import au.com.alive905.radio.security.SecurityPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class EpisodeDownloadStatus {
    DOWNLOADING,
    DOWNLOADED,
    FAILED
}

data class DownloadedEpisodeRecord(
    val clipId: String,
    val title: String,
    val showId: String,
    val showName: String,
    val audioUrl: String,
    val imageUrl: String? = null,
    val publishedUtc: String = "",
    val durationSeconds: Double = 0.0,
    val clipUrl: String? = null,
    val localFileName: String,
    val sizeBytes: Long,
    val downloadedAtEpochMs: Long = System.currentTimeMillis(),
    val description: String = ""
) {
    fun toOmnyClipInfo(): OmnyClipInfo = OmnyClipInfo(
        id = clipId,
        title = title,
        description = description,
        audioUrl = audioUrl,
        imageUrl = imageUrl,
        publishedUtc = publishedUtc,
        durationSeconds = durationSeconds,
        clipUrl = clipUrl
    )
}

data class EpisodeDownloadProgress(
    val clipId: String,
    val status: EpisodeDownloadStatus,
    val progressPercent: Int = 0,
    val errorMessage: String? = null
)

/**
 * Stores downloaded Omny Studio episodes strictly inside app-private internal storage
 * (`filesDir/private_omny_downloads`) with SHA-256 filenames and per-install XOR byte
 * scrambling so files are inaccessible and unplayable outside the app.
 */
internal class PrivateEpisodeDownloadManager(
    context: Context,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectionSpecs(SecurityPolicy.hardenedTlsSpecs())
        .connectTimeout(20L, TimeUnit.SECONDS)
        .readTimeout(60L, TimeUnit.SECONDS)
        .callTimeout(0L, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(false)
        .build()
) {
    companion object {
        const val TEMP_PLAYBACK_DIR_NAME = "omny_play_tmp"
        private const val PRIVATE_DIR_NAME = "private_omny_downloads"
        private const val METADATA_FILE_NAME = "private_episodes_index.json"
        private const val KEY_PREFS_NAME = "alive905_private_media_vault"
        private const val KEY_VAULT_SEED = "vault_seed_hex"
        private const val MAX_EPISODE_DOWNLOAD_BYTES: Long = 512L * 1024L * 1024L

        internal fun xorTransformInPlace(
            buffer: ByteArray,
            length: Int,
            key: ByteArray,
            fileOffset: Long
        ) {
            if (key.isEmpty()) return
            for (i in 0 until length) {
                val keyIndex = ((fileOffset + i) and 0x7fffffffL).toInt() % key.size
                buffer[i] = (buffer[i].toInt() xor key[keyIndex].toInt()).toByte()
            }
        }

        internal fun obscuredFileNameFor(clipId: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(clipId.toByteArray(Charsets.UTF_8))
            return bytesToHex(digest).take(24) + ".bin"
        }

        internal fun cleanupTemporaryPlaybackFiles(cacheDir: File) {
            val tmpPlayDir = File(cacheDir, TEMP_PLAYBACK_DIR_NAME)
            if (tmpPlayDir.exists()) {
                tmpPlayDir.listFiles()?.forEach { f ->
                    try {
                        if (f.exists()) f.delete()
                    } catch (_: Throwable) {
                    }
                }
            }
        }

        private fun bytesToHex(bytes: ByteArray): String {
            val sb = StringBuilder(bytes.size * 2)
            for (b in bytes) {
                sb.append(String.format(Locale.ENGLISH, "%02x", b.toInt() and 0xff))
            }
            return sb.toString()
        }

        private fun hexToBytes(hex: String): ByteArray {
            val len = hex.length / 2
            val out = ByteArray(len)
            for (i in 0 until len) {
                out[i] = ((Character.digit(hex[i * 2], 16) shl 4) + Character.digit(hex[i * 2 + 1], 16)).toByte()
            }
            return out
        }
    }

    private val appContext = context.applicationContext
    private val vaultDir = File(appContext.filesDir, PRIVATE_DIR_NAME).apply { mkdirs() }
    private val indexFile = File(vaultDir, METADATA_FILE_NAME)
    private val keyPrefs = appContext.getSharedPreferences(KEY_PREFS_NAME, Context.MODE_PRIVATE)
    private val ioLock = Any()
    private val tempPlaybackLock = Any()
    private val keyLock = Any()
    @Volatile
    private var cachedVaultSeed: ByteArray? = null
    private val activeCalls = ConcurrentHashMap<String, okhttp3.Call>()
    private val canceledClipIds = ConcurrentHashMap.newKeySet<String>()

    private val _downloads = MutableStateFlow<Map<String, DownloadedEpisodeRecord>>(emptyMap())
    val downloads: StateFlow<Map<String, DownloadedEpisodeRecord>> = _downloads.asStateFlow()

    private val _progressMap = MutableStateFlow<Map<String, EpisodeDownloadProgress>>(emptyMap())
    val progressMap: StateFlow<Map<String, EpisodeDownloadProgress>> = _progressMap.asStateFlow()

    private val _totalDownloadedBytes = MutableStateFlow(0L)
    val totalDownloadedBytes: StateFlow<Long> = _totalDownloadedBytes.asStateFlow()

    init {
        val initial = loadPersistedRecords()
        _downloads.value = initial
        _totalDownloadedBytes.value = computeTotalBytes(initial)
    }

    private fun getOrCreateVaultSeed(): ByteArray {
        cachedVaultSeed?.let { return it }
        return synchronized(keyLock) {
            cachedVaultSeed?.let { return@synchronized it }
            val existingHex = keyPrefs.getString(KEY_VAULT_SEED, null)
            val resolved = if (!existingHex.isNullOrBlank() && existingHex.length >= 32) {
                hexToBytes(existingHex)
            } else {
                val randomBytes = ByteArray(32)
                SecureRandom().nextBytes(randomBytes)
                keyPrefs.edit { putString(KEY_VAULT_SEED, bytesToHex(randomBytes)) }
                randomBytes
            }
            cachedVaultSeed = resolved
            resolved
        }
    }

    private fun streamKeyFor(localFileName: String): ByteArray {
        val seed = getOrCreateVaultSeed()
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(seed)
        digest.update(localFileName.toByteArray(Charsets.UTF_8))
        return digest.digest()
    }

    fun isDownloaded(clipId: String): Boolean {
        val rec = _downloads.value[clipId] ?: return false
        val file = File(vaultDir, rec.localFileName)
        return file.exists() && file.length() > 0L
    }

    fun cancelDownload(clipId: String) {
        canceledClipIds.add(clipId)
        activeCalls.remove(clipId)?.cancel()
        _progressMap.update { it - clipId }
    }

    suspend fun deleteDownload(clipId: String) = withContext(Dispatchers.IO) {
        cancelDownload(clipId)
        synchronized(ioLock) {
            val current = _downloads.value
            val rec = current[clipId]
            if (rec != null) {
                deleteQuietly(File(vaultDir, rec.localFileName))
            }
            val updated = current - clipId
            _downloads.value = updated
            _totalDownloadedBytes.value = computeTotalBytes(updated)
            persistRecordsLocked(updated)
        }
        _progressMap.update { it - clipId }
    }

    suspend fun clearAllDownloads() = withContext(Dispatchers.IO) {
        canceledClipIds.addAll(activeCalls.keys)
        activeCalls.values.forEach { call ->
            try {
                call.cancel()
            } catch (_: Throwable) {
            }
        }
        activeCalls.clear()
        cleanupTemporaryPlaybackFiles()
        synchronized(ioLock) {
            vaultDir.listFiles()?.forEach { f ->
                if (f.name != METADATA_FILE_NAME) {
                    deleteQuietly(f)
                }
            }
            _downloads.value = emptyMap()
            _progressMap.value = emptyMap()
            _totalDownloadedBytes.value = 0L
            persistRecordsLocked(emptyMap())
        }
    }

    suspend fun preparePlaybackFile(clipId: String): File? = withContext(Dispatchers.IO) {
        val rec = _downloads.value[clipId] ?: return@withContext null
        val vaultFile = File(vaultDir, rec.localFileName)
        if (!vaultFile.exists() || vaultFile.length() <= 0L) return@withContext null
        val coroutineCtx = currentCoroutineContext()

        synchronized(tempPlaybackLock) {
            if (!coroutineCtx.isActive) return@synchronized null
            val tmpPlayDir = File(appContext.cacheDir, TEMP_PLAYBACK_DIR_NAME).apply { mkdirs() }
            // Remove any previous temporary unscrambled files before creating a new one
            tmpPlayDir.listFiles()?.forEach { f ->
                if (f.isFile) {
                    deleteQuietly(f)
                }
            }

            val ext = inferAudioExtension(rec.audioUrl)
            val outFile = File(tmpPlayDir, "${rec.localFileName}.${System.nanoTime()}.tmp.$ext")
            val key = streamKeyFor(rec.localFileName)
            try {
                var aborted = false
                vaultFile.inputStream().use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buf = ByteArray(16 * 1024)
                        var totalRead = 0L
                        while (true) {
                            if (!coroutineCtx.isActive) {
                                aborted = true
                                break
                            }
                            val read = input.read(buf)
                            if (read <= 0) break
                            xorTransformInPlace(buf, read, key, totalRead)
                            output.write(buf, 0, read)
                            totalRead += read
                        }
                        if (!aborted) {
                            output.flush()
                        }
                    }
                }
                if (aborted) {
                    deleteQuietly(outFile)
                    null
                } else if (outFile.exists() && outFile.length() > 0L) {
                    outFile
                } else {
                    null
                }
            } catch (ce: CancellationException) {
                deleteQuietly(outFile)
                throw ce
            } catch (_: Throwable) {
                deleteQuietly(outFile)
                null
            }
        }
    }

    fun cleanupTemporaryPlaybackFiles() {
        synchronized(tempPlaybackLock) {
            cleanupTemporaryPlaybackFiles(appContext.cacheDir)
        }
    }

    suspend fun downloadEpisode(
        clip: OmnyClipInfo,
        showId: String,
        showName: String
    ): Result<DownloadedEpisodeRecord> = withContext(Dispatchers.IO) {
        if (clip.id.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Missing episode ID"))
        }
        if (isDownloaded(clip.id)) {
            _downloads.value[clip.id]?.let { return@withContext Result.success(it) }
        }

        val safeUrl = SecurityPolicy.upgradeToSafeHttpsUrl(clip.audioUrl)
            ?.takeIf { SecurityPolicy.isAllowedMediaUri(it) }
            ?: return@withContext Result.failure(IllegalArgumentException("Disallowed or insecure audio URL"))

        val request = Request.Builder()
            .url(safeUrl)
            .header("User-Agent", "Alive905AndroidApp/1.0")
            .build()
        val call = httpClient.newCall(request)
        if (activeCalls.putIfAbsent(clip.id, call) != null) {
            return@withContext Result.failure(IllegalStateException("Episode download already in progress"))
        }
        canceledClipIds.remove(clip.id)

        _progressMap.update {
            it + (clip.id to EpisodeDownloadProgress(clip.id, EpisodeDownloadStatus.DOWNLOADING, 0))
        }

        val localName = obscuredFileNameFor(clip.id)
        val tempFile = File(vaultDir, "$localName.part")
        val finalFile = File(vaultDir, localName)
        val key = streamKeyFor(localName)
        val coroutineCtx = currentCoroutineContext()

        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Download failed (HTTP ${response.code})")
                }
                val body = response.body
                val contentLength = body.contentLength()
                if (contentLength > MAX_EPISODE_DOWNLOAD_BYTES) {
                    throw IllegalStateException("Episode exceeds maximum supported download size")
                }
                var written = 0L
                var lastPct = -1

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            if (!coroutineCtx.isActive) {
                                call.cancel()
                                throw CancellationException("Episode download cancelled")
                            }
                            val read = input.read(buffer)
                            if (read <= 0) break
                            written += read
                            if (written > MAX_EPISODE_DOWNLOAD_BYTES) {
                                call.cancel()
                                throw IllegalStateException("Episode exceeds maximum supported download size")
                            }
                            xorTransformInPlace(buffer, read, key, written - read)
                            output.write(buffer, 0, read)
                            if (contentLength > 0L) {
                                val pct = ((written * 100L) / contentLength).toInt().coerceIn(0, 99)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    _progressMap.update {
                                        it + (clip.id to EpisodeDownloadProgress(clip.id, EpisodeDownloadStatus.DOWNLOADING, pct))
                                    }
                                }
                            }
                        }
                        output.flush()
                    }
                }

                if (written <= 0L) {
                    throw IllegalStateException("Downloaded audio file was empty")
                }

                if (finalFile.exists()) {
                    deleteQuietly(finalFile)
                }
                if (!tempFile.renameTo(finalFile)) {
                    tempFile.copyTo(finalFile, overwrite = true)
                    deleteQuietly(tempFile)
                }

                val record = DownloadedEpisodeRecord(
                    clipId = clip.id,
                    title = clip.displayTitleForShow(showName),
                    showId = showId,
                    showName = showName,
                    audioUrl = safeUrl,
                    imageUrl = clip.imageUrl,
                    publishedUtc = clip.publishedUtc,
                    durationSeconds = clip.durationSeconds,
                    clipUrl = clip.clipUrl,
                    localFileName = localName,
                    sizeBytes = finalFile.length(),
                    description = clip.description
                )

                synchronized(ioLock) {
                    val updated = _downloads.value + (clip.id to record)
                    _downloads.value = updated
                    _totalDownloadedBytes.value = computeTotalBytes(updated)
                    persistRecordsLocked(updated)
                }

                _progressMap.update {
                    it + (clip.id to EpisodeDownloadProgress(clip.id, EpisodeDownloadStatus.DOWNLOADED, 100))
                }
                Result.success(record)
            }
        } catch (ce: CancellationException) {
            deleteQuietly(tempFile)
            _progressMap.update { it - clip.id }
            throw ce
        } catch (t: Throwable) {
            deleteQuietly(tempFile)
            val wasCanceled = call.isCanceled() || canceledClipIds.remove(clip.id)
            if (wasCanceled) {
                _progressMap.update { it - clip.id }
            } else {
                val errMsg = t.message?.takeIf { it.isNotBlank() } ?: "Download interrupted"
                _progressMap.update {
                    it + (clip.id to EpisodeDownloadProgress(clip.id, EpisodeDownloadStatus.FAILED, 0, errMsg))
                }
            }
            Result.failure(t)
        } finally {
            activeCalls.remove(clip.id, call)
            canceledClipIds.remove(clip.id)
        }
    }

    private fun computeTotalBytes(records: Map<String, DownloadedEpisodeRecord>): Long {
        return records.values.sumOf { rec ->
            val f = File(vaultDir, rec.localFileName)
            if (f.exists()) f.length() else rec.sizeBytes
        }
    }

    private fun loadPersistedRecords(): Map<String, DownloadedEpisodeRecord> {
        if (!indexFile.exists()) return emptyMap()
        return try {
            val raw = indexFile.readText(Charsets.UTF_8)
            val root = JSONObject(raw)
            val map = linkedMapOf<String, DownloadedEpisodeRecord>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val clipId = keys.next()
                val obj = root.optJSONObject(clipId) ?: continue
                val localName = obj.optString("localFileName", "").trim()
                if (localName.isEmpty()) continue
                val f = File(vaultDir, localName)
                if (!SecurityPolicy.isWithinDirectory(vaultDir, f) || !f.exists() || f.length() <= 0L) continue
                map[clipId] = DownloadedEpisodeRecord(
                    clipId = clipId,
                    title = obj.optString("title", "Episode"),
                    showId = obj.optString("showId", ""),
                    showName = obj.optString("showName", ""),
                    audioUrl = obj.optString("audioUrl", ""),
                    imageUrl = obj.optString("imageUrl", "").takeIf { it.startsWith("http") },
                    publishedUtc = obj.optString("publishedUtc", ""),
                    durationSeconds = obj.optDouble("durationSeconds", 0.0).takeIf { !it.isNaN() && it > 0.0 } ?: 0.0,
                    clipUrl = obj.optString("clipUrl", "").takeIf { it.startsWith("http") },
                    localFileName = localName,
                    sizeBytes = f.length(),
                    downloadedAtEpochMs = obj.optLong("downloadedAtEpochMs", 0L),
                    description = obj.optString("description", "")
                )
            }
            map
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    private fun persistRecordsLocked(records: Map<String, DownloadedEpisodeRecord>) {
        try {
            val root = JSONObject()
            records.entries.forEach { entry ->
                val clipId = entry.key
                val rec = entry.value
                root.put(
                    clipId,
                    JSONObject().apply {
                        put("title", rec.title)
                        put("showId", rec.showId)
                        put("showName", rec.showName)
                        put("audioUrl", rec.audioUrl)
                        put("imageUrl", rec.imageUrl ?: JSONObject.NULL)
                        put("publishedUtc", rec.publishedUtc)
                        put("durationSeconds", rec.durationSeconds)
                        put("clipUrl", rec.clipUrl ?: JSONObject.NULL)
                        put("localFileName", rec.localFileName)
                        put("sizeBytes", rec.sizeBytes)
                        put("downloadedAtEpochMs", rec.downloadedAtEpochMs)
                        put("description", rec.description)
                    }
                )
            }
            val tmp = File(vaultDir, "$METADATA_FILE_NAME.tmp")
            tmp.writeText(root.toString(), Charsets.UTF_8)
            if (indexFile.exists()) {
                deleteQuietly(indexFile)
            }
            if (!tmp.renameTo(indexFile)) {
                tmp.copyTo(indexFile, overwrite = true)
                deleteQuietly(tmp)
            }
        } catch (_: Throwable) {
        }
    }

    private fun inferAudioExtension(audioUrl: String): String {
        val cleanPath = audioUrl.substringBefore('?').substringBefore('#').lowercase(Locale.ENGLISH)
        return when {
            cleanPath.endsWith(".m4a") -> "m4a"
            cleanPath.endsWith(".aac") -> "aac"
            cleanPath.endsWith(".ogg") -> "ogg"
            cleanPath.endsWith(".wav") -> "wav"
            else -> "mp3"
        }
    }

    private fun deleteQuietly(file: File) {
        try {
            if (file.exists()) {
                file.delete()
            }
        } catch (_: Throwable) {
        }
    }
}
