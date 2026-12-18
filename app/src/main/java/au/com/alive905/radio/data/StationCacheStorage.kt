package au.com.alive905.radio.data

import android.content.Context
import au.com.alive905.radio.security.SecurityPolicy
import android.graphics.BitmapFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

data class CachedGuidePayload(
    val savedAtEpochMs: Long,
    val guideByDay: Map<String, List<ProgramInfo>>
)

data class CachedCatalogPayload(
    val savedAtEpochMs: Long,
    val programs: List<ProgramCatalogItem>,
    val initialCacheComplete: Boolean = true
)

data class CachedExtrasPayload(
    val savedAtEpochMs: Long,
    val extras: StationExtrasData
)

data class CacheStats(
    val lastUpdatedEpochMs: Long? = null,
    val cachedShowCount: Int = 0,
    val cachedImageCount: Int = 0,
    val isSyncing: Boolean = false,
    val isInitialCatalogCaching: Boolean = false,
    val syncProgress: Float = 0f,
    val syncCompletedCount: Int = 0,
    val syncTotalCount: Int = 0,
    val syncStatusMessage: String? = null
)

/**
 * Persistent on-device cache storage:
 * - Stores all images (shows, presenters, sponsors, and album art) in app cache storage
 *   (`context.cacheDir/alive905_cache/images`) for instant offline display. Unchanged image URLs
 *   are re-verified once every 7 days.
 * - Stores Program Guide, Programs Catalog, and Sponsors/Socials JSON (48h / 2-day TTL)
 *   to alleviate server load on alive905.com.au.
 */
class StationCacheStorage(context: Context) {

    companion object {
        const val DEFAULT_TTL_MS: Long = 24L * 60L * 60L * 1000L            // 24 hours (1 day)
        const val IMAGE_REFRESH_TTL_MS: Long = 7L * 24L * 60L * 60L * 1000L // 7 days (re-verify unchanged image URLs weekly)
        const val PROGRAM_GUIDE_TTL_MS: Long = 2L * 24L * 60L * 60L * 1000L // 48 hours (auto-refresh every 2 days)
        const val SPONSORS_TTL_MS: Long = 24L * 60L * 60L * 1000L      // 24 hours (auto-refresh every)
        private const val ROOT_DIR_NAME = "alive905_cache"
        private const val IMAGES_DIR_NAME = "images"
        private const val GUIDE_FILE_PREFIX = "program_guide_"
        private const val CATALOG_FILE_PREFIX = "programs_catalog_"
        private const val EXTRAS_FILE_PREFIX = "station_extras_"
        private const val GUIDE_FILE_NAME = "program_guide_v1.json"
        private const val CATALOG_FILE_NAME = "programs_catalog_v19.json"
        private const val EXTRAS_FILE_NAME = "station_extras_v3.json"
        private const val DOMAIN_GUIDE = "guide"
        private const val DOMAIN_CATALOG = "catalog"
        private const val DOMAIN_EXTRAS = "extras"
        private const val DOMAIN_LIVE = "live"
    }

    // Metadata JSON and images stored together in phone cache storage (`cacheDir`)
    private val appContext: Context = context.applicationContext
    private val rootDir: File = File(appContext.cacheDir, ROOT_DIR_NAME).apply { mkdirs() }
    private val imagesDir: File = File(rootDir, IMAGES_DIR_NAME).apply { mkdirs() }
    private val guideFile: File = File(rootDir, GUIDE_FILE_NAME)
    private val catalogFile: File = File(rootDir, CATALOG_FILE_NAME)
    private val extrasFile: File = File(rootDir, EXTRAS_FILE_NAME)

    private val cacheWriteLock = Any()
    private val cachedImageIndex = ConcurrentHashMap<String, File>()
    private val imageAspectRatioCache = ConcurrentHashMap<String, Float>()
    private val activeImageKeysByDomain = ConcurrentHashMap<String, Set<String>>()
    private val hasWarmedIndex = AtomicBoolean(false)

    /**
     * Performs legacy migration, stale cache cleanup, and lightweight image indexing off the
     * main thread so ViewModel construction never blocks app startup.
     */
    suspend fun warmIndexIfNeeded() = withContext(Dispatchers.IO) {
        if (!hasWarmedIndex.compareAndSet(false, true)) return@withContext
        synchronized(cacheWriteLock) {
            purgeStaleJsonFilesLocked(GUIDE_FILE_PREFIX, GUIDE_FILE_NAME)
            purgeStaleJsonFilesLocked(CATALOG_FILE_PREFIX, CATALOG_FILE_NAME)
            purgeStaleJsonFilesLocked(EXTRAS_FILE_PREFIX, EXTRAS_FILE_NAME)
        }
        // Migrate/delete any legacy filesDir/alive905_cache so images live solely in phone cache storage
        try {
            val oldFilesRoot = File(appContext.filesDir, ROOT_DIR_NAME)
            if (oldFilesRoot.exists()) {
                val oldImages = File(oldFilesRoot, IMAGES_DIR_NAME)
                if (oldImages.exists() && oldImages.isDirectory) {
                    oldImages.listFiles()?.forEach { file ->
                        if (file.isFile && file.name.endsWith(".img") && isValidImageFile(file)) {
                            val dest = File(imagesDir, file.name)
                            if (!dest.exists()) {
                                try {
                                    file.copyTo(dest, overwrite = false)
                                    dest.setLastModified(file.lastModified())
                                } catch (_: Throwable) {
                                }
                            }
                        }
                    }
                }
                oldFilesRoot.deleteRecursively()
            }
        } catch (_: Throwable) {
        }
        refreshImageIndex()
    }

    fun isFresh(savedAtEpochMs: Long, ttlMs: Long = DEFAULT_TTL_MS): Boolean =
        savedAtEpochMs > 0L && (System.currentTimeMillis() - savedAtEpochMs) < ttlMs

    fun refreshImageIndex() {
        cachedImageIndex.clear()
        imageAspectRatioCache.clear()
        imagesDir.listFiles()?.forEach { file ->
            when {
                file.isFile && file.name.endsWith(".img") -> {
                    val len = file.length()
                    if (len in 256L..SecurityPolicy.MAX_IMAGE_DOWNLOAD_BYTES) {
                        cachedImageIndex[file.name] = file
                    } else {
                        try {
                            file.delete()
                        } catch (_: Throwable) {
                        }
                    }
                }
                file.isFile && file.name.endsWith(".tmp") -> {
                    try {
                        file.delete()
                    } catch (_: Throwable) {
                    }
                }
            }
        }
    }

    fun countCachedImages(): Int = cachedImageIndex.size

    fun computeCacheSizeBytes(): Long {
        fun dirSize(dir: File): Long {
            if (!dir.exists()) return 0L
            return dir.listFiles()?.sumOf { f ->
                if (f.isDirectory) dirSize(f) else f.length()
            } ?: 0L
        }
        val ownCacheBytes = dirSize(rootDir)
        val coilCacheDir = File(appContext.cacheDir, "image_cache")
        val coilBytes = dirSize(coilCacheDir)
        return ownCacheBytes + coilBytes
    }

    suspend fun clearAllCache(): CacheStats = withContext(Dispatchers.IO) {
        synchronized(cacheWriteLock) {
            cachedImageIndex.clear()
            imageAspectRatioCache.clear()
            activeImageKeysByDomain.clear()

            fun deleteDirContents(dir: File) {
                if (!dir.exists()) return
                dir.listFiles()?.forEach { child ->
                    if (child.isDirectory) {
                        deleteDirContents(child)
                    }
                    try {
                        child.delete()
                    } catch (_: Throwable) {
                    }
                }
            }
            deleteDirContents(imagesDir)
            rootDir.listFiles()?.forEach { f ->
                if (f.isFile) {
                    try {
                        f.delete()
                    } catch (_: Throwable) {
                    }
                }
            }
            deleteDirContents(File(appContext.cacheDir, "image_cache"))
            rootDir.mkdirs()
            imagesDir.mkdirs()
            Unit
        }
        CacheStats(
            lastUpdatedEpochMs = null,
            cachedShowCount = 0,
            cachedImageCount = 0
        )
    }

    fun getCachedImageFile(url: String?): File? {
        val clean = url?.trim().orEmpty()
        if (!clean.startsWith("http")) return null
        val key = imageFileName(clean)
        val indexed = cachedImageIndex[key]
        if (indexed != null && indexed.exists() && indexed.length() > 0L) {
            return indexed
        }
        val candidate = File(imagesDir, key)
        if (candidate.exists() && isValidImageFile(candidate)) {
            cachedImageIndex[key] = candidate
            return candidate
        }
        return null
    }

    /**
     * Returns true if the image is not yet in phone cache storage OR its cached copy is
     * older than [ttlMs] (default 24 hours) and due for a daily refresh.
     */
    fun isImageDueForRefresh(url: String?, ttlMs: Long = IMAGE_REFRESH_TTL_MS): Boolean {
        val clean = url?.trim().orEmpty()
        if (!clean.startsWith("http")) return false
        val existing = getCachedImageFile(clean) ?: return true
        return !isFresh(existing.lastModified(), ttlMs)
    }

    /**
     * Returns the local cached [File] from phone cache storage if present and valid
     * (instant offline/cached display without re-downloading), otherwise falls back to the remote URL.
     */
    fun resolveImageModel(url: String?): Any? {
        val clean = url?.trim().orEmpty()
        if (clean.isEmpty()) return null
        return getCachedImageFile(clean) ?: clean
    }

    /**
     * Returns the natural `width / height` aspect ratio of a cached image file from phone cache storage
     * (decoded via bounds-only header read with zero pixel allocation).
     */
    fun getCachedImageAspectRatio(url: String?): Float? {
        val clean = url?.trim().orEmpty()
        if (!clean.startsWith("http")) return null
        val key = imageFileName(clean)
        imageAspectRatioCache[key]?.let { return it }
        val file = getCachedImageFile(clean) ?: return null
        val ratio = decodeImageAspectRatio(file) ?: return null
        imageAspectRatioCache[key] = ratio
        return ratio
    }

    /**
     * Removes a single cached image file if Coil ever reports a decode failure on it.
     */
    fun evictCorruptImage(url: String?) {
        val clean = url?.trim().orEmpty()
        if (!clean.startsWith("http")) return
        val key = imageFileName(clean)
        cachedImageIndex.remove(key)
        imageAspectRatioCache.remove(key)
        try {
            val file = File(imagesDir, key)
            if (file.exists()) file.delete()
        } catch (_: Throwable) {
        }
    }

    /**
     * Downloads and validates an image URL into phone cache storage ONLY if it is missing
     * or older than 24 hours ([IMAGE_REFRESH_TTL_MS]). Atomically deletes the old image file
     * as the new refreshed image is saved; if the network download fails, the existing valid
     * cached image is preserved untouched.
     */
    suspend fun cacheImageIfMissing(
        url: String?,
        client: OkHttpClient,
        refreshTtlMs: Long = IMAGE_REFRESH_TTL_MS
    ): Boolean = withContext(Dispatchers.IO) {
        val rawClean = url?.trim().orEmpty()
        val safeHttpsUrl = SecurityPolicy.upgradeToSafeHttpsUrl(rawClean) ?: return@withContext false
        if (!isImageDueForRefresh(rawClean, refreshTtlMs)) return@withContext false

        val key = imageFileName(rawClean)
        val target = File(imagesDir, key)
        val temp = File(imagesDir, "$key.${System.nanoTime()}.tmp")
        if (!SecurityPolicy.isWithinDirectory(imagesDir, target) ||
            !SecurityPolicy.isWithinDirectory(imagesDir, temp)
        ) {
            return@withContext false
        }

        runCatchingCancellable {
            val reqBuilder = Request.Builder()
                .url(safeHttpsUrl)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36")
                .header("Accept", "image/jpeg,image/png,image/webp,*/*;q=0.5")
            if (safeHttpsUrl.contains("alive905.com.au", ignoreCase = true)) {
                reqBuilder.header("Referer", "https://www.alive905.com.au/")
            }
            val request = reqBuilder.build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use false
                val body = response.body
                val contentLength = body.contentLength()
                if (contentLength > SecurityPolicy.MAX_IMAGE_DOWNLOAD_BYTES) {
                    return@use false
                }
                val contentType = response.header("Content-Type").orEmpty().lowercase(Locale.ENGLISH)
                if (contentType.isNotEmpty() && !contentType.startsWith("image/") && !contentType.contains("octet-stream")) {
                    return@use false
                }
                val writtenWithinCap = body.byteStream().use { input ->
                    SecurityPolicy.copyBoundedToFile(input, temp, SecurityPolicy.MAX_IMAGE_DOWNLOAD_BYTES)
                }
                if (!writtenWithinCap) return@use false

                val newRatio = decodeImageAspectRatio(temp)
                if (newRatio != null) {
                    synchronized(cacheWriteLock) {
                        // Delete old cached image file simultaneously as the new one is committed
                        if (target.exists()) target.delete()
                        val moved = temp.renameTo(target)
                        if (!moved) {
                            temp.copyTo(target, overwrite = true)
                            temp.delete()
                        }
                        target.setLastModified(System.currentTimeMillis())
                        cachedImageIndex[key] = target
                        imageAspectRatioCache[key] = newRatio
                        enforceImageStorageBudgetLocked()
                    }
                    true
                } else {
                    temp.delete()
                    false
                }
            }
        }.getOrElse {
            try {
                temp.delete()
            } catch (_: Throwable) {
            }
            false
        }
    }

    /**
     * Updates the active Now Playing / Recently Played artwork URL set and simultaneously
     * deletes any old track artwork files that have rotated out of the active list.
     */
    suspend fun updateLiveArtworkUrls(urls: Collection<String>) = withContext(Dispatchers.IO) {
        synchronized(cacheWriteLock) {
            activeImageKeysByDomain[DOMAIN_LIVE] = urlsToImageKeys(urls)
            pruneOrphanedImagesLocked()
        }
    }

    private fun isValidImageFile(file: File): Boolean = decodeImageAspectRatio(file) != null

    private fun decodeImageAspectRatio(file: File): Float? {
        if (!file.exists() || file.length() < 256L || file.length() > SecurityPolicy.MAX_IMAGE_DOWNLOAD_BYTES) {
            return null
        }
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            val maxDim = SecurityPolicy.MAX_IMAGE_DIMENSION_PX
            if (opts.outWidth in 17..maxDim && opts.outHeight in 17..maxDim) {
                opts.outWidth.toFloat() / opts.outHeight.toFloat()
            } else {
                null
            }
        }.getOrNull()
    }

    suspend fun loadGuide(): CachedGuidePayload? = withContext(Dispatchers.IO) {
        if (!guideFile.exists() || guideFile.length() == 0L || guideFile.length() > SecurityPolicy.MAX_CACHED_JSON_FILE_BYTES) return@withContext null
        runCatchingCancellable {
            val root = JSONObject(guideFile.readText(Charsets.UTF_8))
            val savedAt = root.optLong("savedAtEpochMs", 0L)
            val daysObj = root.optJSONObject("guideByDay") ?: return@runCatchingCancellable null
            val map = linkedMapOf<String, List<ProgramInfo>>()
            val keys = daysObj.keys()
            while (keys.hasNext()) {
                val day = keys.next()
                val arr = daysObj.optJSONArray(day) ?: JSONArray()
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { add(it.toCachedProgramInfo()) }
                    }
                }
                map[day] = list
            }
            activeImageKeysByDomain[DOMAIN_GUIDE] = collectGuideImageKeys(map)
            CachedGuidePayload(savedAtEpochMs = savedAt, guideByDay = map)
        }.getOrNull()
    }

    /**
     * Atomically saves the new Program Guide cache while simultaneously deleting the old
     * guide JSON, any legacy guide cache files, and any orphaned cached images.
     */
    suspend fun saveGuide(guideByDay: Map<String, List<ProgramInfo>>): Long =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            try {
                val daysObj = JSONObject()
                guideByDay.forEach { (key, value) ->
                    val arr = JSONArray()
                    value.forEach { arr.put(it.toCacheJson()) }
                    daysObj.put(key, arr)
                }
                val root = JSONObject().apply {
                    put("savedAtEpochMs", now)
                    put("guideByDay", daysObj)
                }
                synchronized(cacheWriteLock) {
                    atomicReplaceCacheFileLocked(
                        target = guideFile,
                        prefix = GUIDE_FILE_PREFIX,
                        content = root.toString()
                    )
                    activeImageKeysByDomain[DOMAIN_GUIDE] = collectGuideImageKeys(guideByDay)
                    pruneOrphanedImagesLocked()
                }
            } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            }
            now
        }

    suspend fun loadCatalog(): CachedCatalogPayload? = withContext(Dispatchers.IO) {
        if (!catalogFile.exists() || catalogFile.length() == 0L || catalogFile.length() > SecurityPolicy.MAX_CACHED_JSON_FILE_BYTES) return@withContext null
        runCatchingCancellable {
            val root = JSONObject(catalogFile.readText(Charsets.UTF_8))
            val savedAt = root.optLong("savedAtEpochMs", 0L)
            val arr = root.optJSONArray("programs") ?: return@runCatchingCancellable null
            val programs = buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { add(it.toCachedCatalogItem()) }
                }
            }
            val initialComplete = root.optBoolean(
                "initialCacheComplete",
                programs.isNotEmpty() && programs.all { it.detailsFetched }
            )
            activeImageKeysByDomain[DOMAIN_CATALOG] = collectCatalogImageKeys(programs)
            CachedCatalogPayload(
                savedAtEpochMs = savedAt,
                programs = programs,
                initialCacheComplete = initialComplete
            )
        }.getOrNull()
    }

    /**
     * Atomically saves the new Programs Catalog cache while simultaneously deleting the old
     * catalog JSON, any legacy catalog cache files, and any orphaned show/presenter images.
     */
    suspend fun saveCatalog(
        programs: List<ProgramCatalogItem>,
        savedAtEpochMs: Long = System.currentTimeMillis(),
        initialCacheComplete: Boolean = true,
        pruneOrphans: Boolean = true
    ): Long = withContext(Dispatchers.IO) {
        try {
            val arr = JSONArray()
            programs.forEach { arr.put(it.toCacheJson()) }
            val root = JSONObject().apply {
                put("savedAtEpochMs", savedAtEpochMs)
                put("initialCacheComplete", initialCacheComplete)
                put("programs", arr)
            }
            synchronized(cacheWriteLock) {
                atomicReplaceCacheFileLocked(
                    target = catalogFile,
                    prefix = CATALOG_FILE_PREFIX,
                    content = root.toString()
                )
                activeImageKeysByDomain[DOMAIN_CATALOG] = collectCatalogImageKeys(programs)
                if (pruneOrphans) {
                    pruneOrphanedImagesLocked()
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
        }
        savedAtEpochMs
    }

    suspend fun loadStationExtras(): CachedExtrasPayload? = withContext(Dispatchers.IO) {
        if (!extrasFile.exists() || extrasFile.length() == 0L || extrasFile.length() > SecurityPolicy.MAX_CACHED_JSON_FILE_BYTES) return@withContext null
        runCatchingCancellable {
            val root = JSONObject(extrasFile.readText(Charsets.UTF_8))
            val savedAt = root.optLong("savedAtEpochMs", 0L)
            val socialsArr = root.optJSONArray("socialLinks") ?: JSONArray()
            val socials = buildList {
                for (i in 0 until socialsArr.length()) {
                    val obj = socialsArr.optJSONObject(i) ?: continue
                    val platform = runCatching {
                        SocialPlatform.valueOf(obj.optString("platform", ""))
                    }.getOrNull() ?: continue
                    val label = obj.optString("label", "").trim()
                    val url = obj.optString("url", "").trim()
                    if (label.isNotEmpty() && url.startsWith("http")) {
                        add(SocialLinkItem(platform = platform, label = label, url = url))
                    }
                }
            }
            val sponsorsArr = root.optJSONArray("sponsors") ?: JSONArray()
            val sponsors = buildList {
                for (i in 0 until sponsorsArr.length()) {
                    val obj = sponsorsArr.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "").trim()
                    if (name.isEmpty()) continue
                    val ratio = obj.optDouble("logoAspectRatio", Double.NaN)
                        .takeIf { !it.isNaN() && it > 0.1 && it < 20.0 }
                        ?.toFloat()
                    add(
                        SponsorItem(
                            name = name,
                            url = obj.optString("url", "").takeIf { it.startsWith("http") },
                            logoUrl = obj.optString("logoUrl", "").takeIf { it.startsWith("http") },
                            logoAspectRatio = ratio
                        )
                    )
                }
            }
            if (socials.isEmpty() && sponsors.isEmpty()) return@runCatchingCancellable null
            val extras = StationExtrasData(socialLinks = socials, sponsors = sponsors)
            activeImageKeysByDomain[DOMAIN_EXTRAS] = collectExtrasImageKeys(extras)
            CachedExtrasPayload(savedAtEpochMs = savedAt, extras = extras)
        }.getOrNull()
    }

    /**
     * Atomically saves the new Sponsors & Socials cache while simultaneously deleting the old
     * extras JSON, any legacy extras cache files, and any orphaned sponsor logo images.
     */
    suspend fun saveStationExtras(extras: StationExtrasData): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        try {
            val socialsArr = JSONArray()
            extras.socialLinks.forEach { s ->
                socialsArr.put(
                    JSONObject().apply {
                        put("platform", s.platform.name)
                        put("label", s.label)
                        put("url", s.url)
                    }
                )
            }
            val sponsorsArr = JSONArray()
            extras.sponsors.forEach { sp ->
                sponsorsArr.put(
                    JSONObject().apply {
                        put("name", sp.name)
                        put("url", sp.url ?: JSONObject.NULL)
                        put("logoUrl", sp.logoUrl ?: JSONObject.NULL)
                        put("logoAspectRatio", sp.logoAspectRatio?.toDouble() ?: JSONObject.NULL)
                    }
                )
            }
            val root = JSONObject().apply {
                put("savedAtEpochMs", now)
                put("socialLinks", socialsArr)
                put("sponsors", sponsorsArr)
            }
            synchronized(cacheWriteLock) {
                atomicReplaceCacheFileLocked(
                    target = extrasFile,
                    prefix = EXTRAS_FILE_PREFIX,
                    content = root.toString()
                )
                activeImageKeysByDomain[DOMAIN_EXTRAS] = collectExtrasImageKeys(extras)
                pruneOrphanedImagesLocked()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
        }
        now
    }

    /**
     * Writes new cache content to a temp file, deletes the old target file as the new file is
     * atomically renamed into place, and immediately deletes any older versioned or stray `.tmp`
     * files for the same cache prefix.
     */
    private fun atomicReplaceCacheFileLocked(target: File, prefix: String, content: String) {
        val temp = File(target.parentFile, "${target.name}.${System.nanoTime()}.tmp")
        if (!SecurityPolicy.isWithinDirectory(rootDir, target) ||
            !SecurityPolicy.isWithinDirectory(rootDir, temp)
        ) {
            return
        }
        temp.writeText(content, Charsets.UTF_8)
        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        purgeStaleJsonFilesLocked(prefix, target.name)
    }

    private fun purgeStaleJsonFilesLocked(prefix: String, activeFileName: String) {
        rootDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name.startsWith(prefix) && file.name != activeFileName) {
                try {
                    file.delete()
                } catch (_: Throwable) {
                }
            }
        }
    }

    /**
     * Ensures all persisted cache domains on disk have their referenced image keys registered
     * before pruning, then immediately deletes any cached `.img` file on disk that is no longer
     * referenced by any current cache domain (guide, catalog, sponsors, or live/recent tracks).
     */
    private fun pruneOrphanedImagesLocked() {
        ensurePersistedDomainKeysLoadedLocked()
        val keepKeys = HashSet<String>()
        activeImageKeysByDomain.values.forEach { keepKeys.addAll(it) }

        imagesDir.listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            val name = file.name
            if (name.endsWith(".img") && name !in keepKeys) {
                if (runCatching { file.delete() }.getOrDefault(false) || !file.exists()) {
                    cachedImageIndex.remove(name)
                    imageAspectRatioCache.remove(name)
                }
            }
        }
    }

    /**
     * Enforces bounded total disk cache usage (`MAX_IMAGE_CACHE_BYTES` & `MAX_CACHED_IMAGE_COUNT`),
     * evicting the oldest cached images first if the ceiling is ever exceeded.
     */
    private fun enforceImageStorageBudgetLocked() {
        val files = imagesDir.listFiles()?.filter { it.isFile && it.name.endsWith(".img") }.orEmpty()
        var totalBytes = files.sumOf { it.length() }
        var totalCount = files.size
        if (totalBytes <= SecurityPolicy.MAX_IMAGE_CACHE_BYTES && totalCount <= SecurityPolicy.MAX_CACHED_IMAGE_COUNT) {
            return
        }
        val sortedOldestFirst = files.sortedBy { it.lastModified() }
        for (file in sortedOldestFirst) {
            if (totalBytes <= SecurityPolicy.MAX_IMAGE_CACHE_BYTES && totalCount <= SecurityPolicy.MAX_CACHED_IMAGE_COUNT) {
                break
            }
            val size = file.length()
            if (runCatching { file.delete() }.getOrDefault(false) || !file.exists()) {
                cachedImageIndex.remove(file.name)
                imageAspectRatioCache.remove(file.name)
                totalBytes -= size
                totalCount--
            }
        }
    }

    private fun ensurePersistedDomainKeysLoadedLocked() {
        if (!activeImageKeysByDomain.containsKey(DOMAIN_GUIDE)) {
            activeImageKeysByDomain[DOMAIN_GUIDE] = extractImageKeysFromJsonFile(guideFile)
        }
        if (!activeImageKeysByDomain.containsKey(DOMAIN_CATALOG)) {
            activeImageKeysByDomain[DOMAIN_CATALOG] = extractImageKeysFromJsonFile(catalogFile)
        }
        if (!activeImageKeysByDomain.containsKey(DOMAIN_EXTRAS)) {
            activeImageKeysByDomain[DOMAIN_EXTRAS] = extractImageKeysFromJsonFile(extrasFile)
        }
    }

    private fun extractImageKeysFromJsonFile(file: File): Set<String> {
        if (!file.exists() || file.length() == 0L) return emptySet()
        return runCatching {
            val text = file.readText(Charsets.UTF_8).replace("\\/", "/")
            val urlRegex = Regex("https?://[^\"\\\\\\s]+")
            urlRegex.findAll(text)
                .map { imageFileName(it.value.trim()) }
                .toSet()
        }.getOrDefault(emptySet())
    }

    private fun collectGuideImageKeys(guideByDay: Map<String, List<ProgramInfo>>): Set<String> {
        val urls = buildList {
            guideByDay.values.forEach { shows ->
                shows.forEach { show ->
                    show.imageUrl?.let { add(it) }
                    show.presenters.forEach { p -> p.allPhotos.forEach { add(it) } }
                }
            }
        }
        return urlsToImageKeys(urls)
    }

    private fun collectCatalogImageKeys(programs: List<ProgramCatalogItem>): Set<String> {
        val urls = buildList {
            programs.forEach { show ->
                show.imageUrl?.let { add(it) }
                show.presenters.forEach { p -> p.allPhotos.forEach { add(it) } }
            }
        }
        return urlsToImageKeys(urls)
    }

    private fun collectExtrasImageKeys(extras: StationExtrasData): Set<String> {
        val urls = extras.sponsors.mapNotNull { it.logoUrl }
        return urlsToImageKeys(urls)
    }

    private fun urlsToImageKeys(urls: Collection<String>): Set<String> {
        val result = HashSet<String>(urls.size)
        for (raw in urls) {
            val clean = raw.trim()
            if (clean.startsWith("http")) {
                result.add(imageFileName(clean))
            }
        }
        return result
    }

    private fun imageFileName(url: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(url.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "$hex.img"
    }

    private fun ProgramInfo.toCacheJson(): JSONObject = JSONObject().apply {
        put("programId", programId)
        put("name", name)
        put("showType", showType)
        put("hasFeedShowType", hasFeedShowType)
        put("presenter", presenter)
        put("startTime", startTime)
        put("endTime", endTime)
        put("description", description)
        put("imageUrl", imageUrl ?: JSONObject.NULL)
        put("url", url ?: JSONObject.NULL)
        val presentersArr = JSONArray()
        presenters.forEach { presentersArr.put(it.toCacheJson()) }
        put("presenters", presentersArr)
    }

    private fun JSONObject.toCachedProgramInfo(): ProgramInfo {
        val presentersArr = optJSONArray("presenters") ?: JSONArray()
        val parsedPresenters = buildList {
            for (i in 0 until presentersArr.length()) {
                presentersArr.optJSONObject(i)?.let { add(it.toCachedPresenterInfo()) }
            }
        }
        return ProgramInfo(
            programId = optString("programId", ""),
            name = optString("name", ""),
            showType = optString("showType", ""),
            hasFeedShowType = optBoolean("hasFeedShowType", false),
            presenter = optString("presenter", ""),
            presenters = parsedPresenters,
            startTime = optString("startTime", ""),
            endTime = optString("endTime", ""),
            description = optString("description", ""),
            imageUrl = optString("imageUrl", "").takeIf { it.startsWith("http") },
            url = optString("url", "").takeIf { it.startsWith("http") }
        )
    }

    private fun PresenterInfo.toCacheJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("bio", bio)
        put("photoUrl", photoUrl ?: JSONObject.NULL)
        val photosArr = JSONArray()
        photos.forEach { photosArr.put(it) }
        put("photos", photosArr)
    }

    private fun JSONObject.toCachedPresenterInfo(): PresenterInfo {
        val photosArr = optJSONArray("photos") ?: JSONArray()
        val photoList = buildList {
            for (i in 0 until photosArr.length()) {
                val u = photosArr.optString(i, "").trim()
                if (u.startsWith("http")) add(u)
            }
        }
        val mainPhoto = optString("photoUrl", "").takeIf { it.startsWith("http") }
            ?: photoList.firstOrNull()
        return PresenterInfo(
            id = optString("id", ""),
            name = optString("name", ""),
            bio = optString("bio", ""),
            photoUrl = mainPhoto,
            photos = photoList.ifEmpty { listOfNotNull(mainPhoto) }
        )
    }

    private fun ProgramCatalogItem.toCacheJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("programId", programId)
        put("name", name)
        put("showType", showType)
        put("hasFeedShowType", hasFeedShowType)
        put("description", description)
        put("imageUrl", imageUrl ?: JSONObject.NULL)
        put("url", url ?: JSONObject.NULL)
        put("omnyProgramId", omnyProgramId ?: JSONObject.NULL)
        put("omnyShowSlug", omnyShowSlug ?: JSONObject.NULL)
        put("omnyShowUrl", omnyShowUrl ?: JSONObject.NULL)
        put("detailsFetched", detailsFetched)
        val slotsArr = JSONArray()
        scheduleSlots.forEach { slot ->
            slotsArr.put(
                JSONObject().apply {
                    put("day", slot.day)
                    put("startTime", slot.startTime)
                    put("endTime", slot.endTime)
                }
            )
        }
        put("scheduleSlots", slotsArr)
        val presentersArr = JSONArray()
        presenters.forEach { presentersArr.put(it.toCacheJson()) }
        put("presenters", presentersArr)
    }

    private fun JSONObject.toCachedCatalogItem(): ProgramCatalogItem {
        val slotsArr = optJSONArray("scheduleSlots") ?: JSONArray()
        val slots = buildList {
            for (i in 0 until slotsArr.length()) {
                val obj = slotsArr.optJSONObject(i) ?: continue
                add(
                    ShowScheduleSlot(
                        day = obj.optString("day", ""),
                        startTime = obj.optString("startTime", ""),
                        endTime = obj.optString("endTime", "")
                    )
                )
            }
        }
        val presentersArr = optJSONArray("presenters") ?: JSONArray()
        val presenters = buildList {
            for (i in 0 until presentersArr.length()) {
                presentersArr.optJSONObject(i)?.let { add(it.toCachedPresenterInfo()) }
            }
        }
        return ProgramCatalogItem(
            id = optString("id", ""),
            programId = optString("programId", ""),
            name = optString("name", ""),
            showType = optString("showType", ""),
            hasFeedShowType = optBoolean("hasFeedShowType", false),
            description = optString("description", ""),
            imageUrl = optString("imageUrl", "").takeIf { it.startsWith("http") },
            url = optString("url", "").takeIf { it.startsWith("http") },
            scheduleSlots = slots,
            presenters = presenters,
            omnyProgramId = optString("omnyProgramId", "").takeIf { it.isNotBlank() && it != "null" },
            omnyShowSlug = optString("omnyShowSlug", "").takeIf { it.isNotBlank() && it != "null" },
            omnyShowUrl = optString("omnyShowUrl", "").takeIf { it.startsWith("http") },
            detailsFetched = optBoolean("detailsFetched", false)
        )
    }
}
