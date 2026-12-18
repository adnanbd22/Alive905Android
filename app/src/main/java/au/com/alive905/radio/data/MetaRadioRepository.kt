package au.com.alive905.radio.data

import android.content.Context
import au.com.alive905.radio.BuildConfig
import au.com.alive905.radio.R
import au.com.alive905.radio.data.HtmlParsingUtils.decodeHtmlEntities
import au.com.alive905.radio.data.HtmlParsingUtils.normalizeImageUrl
import au.com.alive905.radio.data.HtmlParsingUtils.normalizePageUrl
import au.com.alive905.radio.data.HtmlParsingUtils.optShowType
import au.com.alive905.radio.data.HtmlParsingUtils.optStringFirst
import au.com.alive905.radio.security.SecurityPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

class MetaRadioRepository {

    companion object {
        // Shared across ViewModel, Service, TileService, and WorkManager so connection pools
        // and OkHttp dispatcher threads are reused cleanly instead of leaking per instance.
        private val sharedHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectionSpecs(SecurityPolicy.hardenedTlsSpecs())
                .dispatcher(
                    Dispatcher().apply {
                        maxRequests = 16
                        maxRequestsPerHost = 4
                    }
                )
                .connectionPool(ConnectionPool(6, 2, TimeUnit.MINUTES))
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(12, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(false)
                .build()
        }

        private const val MAX_TRACK_METADATA_CACHE = 400
        private const val MAX_BROKEN_ARTWORK_URLS = 200
        private val sharedTrackMetadataCache = ConcurrentHashMap<String, TrackMetadataLookupResult>()
        private val sharedBrokenArtworkUrls = ConcurrentHashMap.newKeySet<String>()
        private val sharedAudiometaCooldownUntilMs = AtomicLong(0L)

        private val sharedLiveMetadataClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectionSpecs(SecurityPolicy.hardenedTlsSpecs())
                .cache(null)
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(6, TimeUnit.SECONDS)
                .callTimeout(8, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .followRedirects(true)
                .followSslRedirects(false)
                .build()
        }
    }

    val httpClient: OkHttpClient
        get() = sharedHttpClient

    private val liveMetadataClient: OkHttpClient
        get() = sharedLiveMetadataClient

    private val omnyApiClient = OmnyApiClient(liveMetadataClient)
    private val showPageScraper = ShowPageScraper(httpClient, omnyApiClient)
    private val sponsorScraper = SponsorScraper(httpClient)



    private val daysOrder = listOf(
        "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
    )

    suspend fun fetchStationNow(): Result<StationNowData> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            // Bypass WordPress/LiteSpeed/CDN/proxy caching with a fresh timestamp + random nonce
            // and strict no-cache headers so Now Playing and Recently Played always reflect live updates.
            val freshUrl = "${RadioEndpoints.STATION_NOW_URL}&_t=${System.currentTimeMillis()}&_r=${Random.nextInt(100_000, 999_999)}"
            val body = getLiveJsonString(freshUrl, bypassCache = true)
            val root = JSONObject(body)

            val currentProgram = root.optJSONObject("program_now")?.toProgramInfo()
            val nextProgram = root.optJSONObject("program_next")?.toProgramInfo()

            // Handle `now` whether MetaRadio returns a JSONObject or a single-item JSONArray.
            // If MetaRadio returns null/false/empty, validNowTrack is null (presenter talking).
            val nowObj = root.optJSONObject("now")
                ?: root.optJSONArray("now")?.optJSONObject(0)
            val rawNowTrack = nowObj?.toTrackInfo()
            val validNowTrack = rawNowTrack
                ?.takeUnless { isStationOrTalkPlaceholder(it, currentProgram) }
                ?.let { applyCachedTrackArtworkOnly(it) }

            val recentList = buildList {
                val rawRecent = root.opt("recent")
                    ?: root.opt("recent_tracks")
                    ?: root.opt("history")
                when (rawRecent) {
                    is JSONArray -> {
                        for (i in 0 until rawRecent.length()) {
                            rawRecent.optJSONObject(i)?.toTrackInfo()
                                ?.let { applyCachedTrackArtworkOnly(it) }
                                ?.let { add(it) }
                        }
                    }
                    is JSONObject -> {
                        val orderedKeys = buildList {
                            val keys = rawRecent.keys()
                            while (keys.hasNext()) add(keys.next())
                        }.sortedWith(compareBy<String>({ it.toIntOrNull() ?: Int.MAX_VALUE }, { it }))
                        for (key in orderedKeys) {
                            rawRecent.optJSONObject(key)?.toTrackInfo()
                                ?.let { applyCachedTrackArtworkOnly(it) }
                                ?.let { add(it) }
                        }
                    }
                }
            }

            StationNowData(
                nowTrack = validNowTrack,
                recentTracks = recentList,
                currentProgram = currentProgram,
                nextProgram = nextProgram
            )
        }
    }

    /**
     * Non-blocking fast path: keeps real MetaRadio artwork or applies already-cached iTunes art.
     * Drops MetaRadio generic default placeholder URLs so real album art can be resolved asynchronously.
     */
    private fun trackLookupCacheKey(track: TrackInfo): String {
        val normArtist = ScheduleMatcher.normalizeTitle(track.artist)
        val normTitle = ScheduleMatcher.normalizeTitle(track.title)
        return "$normArtist|$normTitle".trim('|')
    }

    private fun isUsableTrackArtworkUrl(url: String?): Boolean {
        val clean = url?.trim().orEmpty()
        return clean.startsWith("http") &&
            !isMetaRadioDefaultArt(clean) &&
            clean !in sharedBrokenArtworkUrls
    }

    fun markTrackArtworkUrlBroken(track: TrackInfo, brokenUrl: String?) {
        val clean = brokenUrl?.trim().orEmpty()
        if (clean.startsWith("http")) {
            if (sharedBrokenArtworkUrls.size >= MAX_BROKEN_ARTWORK_URLS) {
                sharedBrokenArtworkUrls.clear()
            }
            sharedBrokenArtworkUrls.add(clean)
        }
        val cacheKey = trackLookupCacheKey(track)
        val cached = sharedTrackMetadataCache[cacheKey]
        if (cached != null && cached.artworkUrl == clean) {
            sharedTrackMetadataCache.remove(cacheKey)
        }
    }

    private fun applyCachedTrackArtworkOnly(track: TrackInfo): TrackInfo {
        val hasRealArtwork = isUsableTrackArtworkUrl(track.artworkUrl)
        val cacheKey = trackLookupCacheKey(track)
        val cached = if (cacheKey.isNotBlank()) sharedTrackMetadataCache[cacheKey] else null
        val cachedArt = cached?.artworkUrl?.takeIf { isUsableTrackArtworkUrl(it) }
        val resolvedArt = when {
            hasRealArtwork -> track.artworkUrl
            !cachedArt.isNullOrBlank() -> cachedArt
            else -> null
        }
        val resolvedAlbum = track.album.ifBlank { cached?.albumName.orEmpty() }
        return track.copy(
            artworkUrl = resolvedArt,
            album = resolvedAlbum
        )
    }

    fun needsAlbumArtLookup(track: TrackInfo): Boolean {
        val hasRealArt = isUsableTrackArtworkUrl(track.artworkUrl)
        if (hasRealArt && track.album.isNotBlank()) return false
        val cacheKey = trackLookupCacheKey(track)
        return cacheKey.isNotBlank() && !sharedTrackMetadataCache.containsKey(cacheKey)
    }

    suspend fun enrichLiveTrack(track: TrackInfo): TrackInfo = withContext(Dispatchers.IO) {
        enrichTrackWithMetadata(track)
    }

    suspend fun fetchProgramGuide(): Result<Map<String, List<ProgramInfo>>> =
        withContext(Dispatchers.IO) {
            runCatchingCancellable {
                val body = HtmlParsingUtils.getJsonString(httpClient, RadioEndpoints.STATION_GUIDE_URL).trim()
                val grouped = linkedMapOf<String, MutableList<ProgramInfo>>()
                daysOrder.forEach { grouped[it] = mutableListOf() }

                if (body.startsWith("{")) {
                    val root = JSONObject(body)
                    val container = root.optJSONObject("guide")
                        ?: root.optJSONObject("schedule")
                        ?: root.optJSONObject("days")
                        ?: root

                    var matchedDayKey = false
                    for (day in daysOrder) {
                        val dayKey = container.keys().asSequence().firstOrNull {
                            it.equals(day, ignoreCase = true) ||
                                it.equals(day.take(3), ignoreCase = true)
                        }
                        if (dayKey != null) {
                            matchedDayKey = true
                            val arr = container.optJSONArray(dayKey)
                            if (arr != null) {
                                parseProgramArray(arr).forEach { grouped[day]?.add(it) }
                            }
                        }
                    }

                    if (!matchedDayKey) {
                        val listArr = root.optJSONArray("programs")
                            ?: root.optJSONArray("guide")
                            ?: root.optJSONArray("schedule")
                            ?: root.optJSONArray("days")
                        if (listArr != null) {
                            distributeArrayIntoDays(listArr, grouped)
                        }
                    }
                } else if (body.startsWith("[")) {
                    distributeArrayIntoDays(JSONArray(body), grouped)
                }

                grouped.mapValues { it.value.toList() }
            }
        }

    /**
     * Loads the lightweight bundled fallback program guide (`res/raw/fallback_programs_catalog.json`)
     * so first-time overseas or offline installs still display Alive 90.5FM's weekly schedule cleanly
     * if alive905.com.au is momentarily unreachable.
     */
    fun loadBundledFallbackGuide(context: Context): Map<String, List<ProgramInfo>> {
        return runCatching {
            val raw = context.resources.openRawResource(R.raw.fallback_programs_catalog)
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            val root = JSONObject(raw)
            val grouped = linkedMapOf<String, List<ProgramInfo>>()
            for (day in daysOrder) {
                val arr = root.optJSONArray(day) ?: JSONArray()
                grouped[day] = parseProgramArray(arr)
            }
            grouped
        }.getOrDefault(emptyMap())
    }

    /**
     * Detects when MetaRadio's `now` slot holds a station ID, sweeper, promo, or show name
     * instead of an actual song (indicating the presenter/studio is on air).
     */
    private fun isStationOrTalkPlaceholder(track: TrackInfo, program: ProgramInfo?): Boolean {
        val normTitle = ScheduleMatcher.normalizeTitle(track.title)
        val normArtist = ScheduleMatcher.normalizeTitle(track.artist)

        if (normTitle.isEmpty()) return true

        val stationPlaceholders = setOf(
            "alive 90 5",
            "alive 90 5fm",
            "alive 905",
            "alive 905fm",
            "2ccr",
            "your sound your community",
            "station id",
            "news",
            "live",
            "live studio",
            "talk"
        )
        if (normTitle in stationPlaceholders) return true

        if (normArtist.isEmpty()) {
            val normShow = ScheduleMatcher.normalizeTitle(program?.name.orEmpty())
            return (normShow.isNotEmpty() && normTitle == normShow) ||
                normTitle.contains("alive 90 5") ||
                normTitle.contains("alive 905")
        }

        return false
    }

    /**
     * Enriches the live track with:
     * 1. High-resolution 600x600 album artwork (preferring MetaRadio's real artwork, falling back to iTunes)
     * 2. Album title
     * 3. Track duration in milliseconds (preferring MetaRadio's duration if supplied, falling back to iTunes `trackTimeMillis`)
     *    so the app can determine when the song ends and the presenter resumes talking.
     */
    private fun enrichTrackWithMetadata(track: TrackInfo): TrackInfo {
        val hasRealArtwork = isUsableTrackArtworkUrl(track.artworkUrl)
        val hasDuration = track.durationMs != null && track.durationMs > 15_000L

        if (hasRealArtwork && hasDuration && track.album.isNotBlank()) {
            return track
        }

        val cacheKey = trackLookupCacheKey(track)
        if (cacheKey.isBlank()) {
            return track.copy(artworkUrl = if (hasRealArtwork) track.artworkUrl else null)
        }

        val cached = sharedTrackMetadataCache[cacheKey] ?: lookupTrackMetadataWithFallbacks(track)?.also {
            // Only cache after at least one provider returned a valid HTTP 200 response (bounded size)
            if (sharedTrackMetadataCache.size >= MAX_TRACK_METADATA_CACHE) {
                sharedTrackMetadataCache.keys.take(MAX_TRACK_METADATA_CACHE / 4).forEach { k ->
                    sharedTrackMetadataCache.remove(k)
                }
            }
            sharedTrackMetadataCache[cacheKey] = it
        }

        val cachedArt = cached?.artworkUrl?.takeIf { isUsableTrackArtworkUrl(it) }
        val resolvedArt = when {
            hasRealArtwork -> track.artworkUrl
            !cachedArt.isNullOrBlank() -> cachedArt
            else -> null
        }
        val resolvedAlbum = track.album.ifBlank { cached?.albumName.orEmpty() }
        val resolvedDuration = when {
            hasDuration -> track.durationMs
            cached?.durationMs != null && cached.durationMs > 15_000L -> cached.durationMs
            else -> null
        }

        return track.copy(
            artworkUrl = resolvedArt,
            album = resolvedAlbum,
            durationMs = resolvedDuration
        )
    }

    private fun splitTrackArtistTitle(track: TrackInfo): Pair<String, String> {
        val rawArtist = track.artist.trim()
        val rawTitle = track.title.trim()
        if (rawArtist.isNotEmpty()) return rawArtist to rawTitle
        for (sep in listOf(" - ", " – ", " — ")) {
            val idx = rawTitle.indexOf(sep)
            if (idx > 0 && idx + sep.length < rawTitle.length) {
                return rawTitle.substring(0, idx).trim() to rawTitle.substring(idx + sep.length).trim()
            }
        }
        return "" to rawTitle
    }

    private fun lookupTrackMetadataWithFallbacks(track: TrackInfo): TrackMetadataLookupResult? {
        val itunesResult = lookupItunesTrackMetadata(track)
        if (itunesResult != null && isUsableTrackArtworkUrl(itunesResult.artworkUrl)) {
            return itunesResult
        }
        val deezerResult = lookupDeezerTrackMetadata(track)
        if (deezerResult != null && isUsableTrackArtworkUrl(deezerResult.artworkUrl)) {
            return TrackMetadataLookupResult(
                artworkUrl = deezerResult.artworkUrl,
                albumName = deezerResult.albumName ?: itunesResult?.albumName,
                durationMs = deezerResult.durationMs ?: itunesResult?.durationMs
            )
        }
        val audiometaResult = lookupAudiometaTrackMetadata(track)
        if (audiometaResult != null && isUsableTrackArtworkUrl(audiometaResult.artworkUrl)) {
            return TrackMetadataLookupResult(
                artworkUrl = audiometaResult.artworkUrl,
                albumName = audiometaResult.albumName ?: deezerResult?.albumName ?: itunesResult?.albumName,
                durationMs = audiometaResult.durationMs ?: deezerResult?.durationMs ?: itunesResult?.durationMs
            )
        }
        return itunesResult ?: deezerResult ?: audiometaResult
    }

    private fun cleanForAlbumArtSearch(raw: String): String =
        raw.replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("\\[[^]]*]"), " ")
            .replace(Regex("(?i)\\b(?:feat\\.?|ft\\.?|featuring)\\b.*$"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun lookupItunesTrackMetadata(track: TrackInfo): TrackMetadataLookupResult? {
        val splitPair = splitTrackArtistTitle(track)
        val rawArtist = splitPair.first
        val rawTitle = splitPair.second
        val cleanArtist = cleanForAlbumArtSearch(rawArtist)
        val cleanTitle = cleanForAlbumArtSearch(rawTitle)
        val queries = buildList {
            val cleanedCombined = listOf(cleanArtist, cleanTitle).filter { it.isNotBlank() }.joinToString(" ").trim()
            if (cleanedCombined.isNotBlank()) add(cleanedCombined)
            val rawCombined = listOf(rawArtist, rawTitle).filter { it.isNotBlank() }.joinToString(" ").trim()
            if (rawCombined.isNotBlank() && !rawCombined.equals(cleanedCombined, ignoreCase = true)) add(rawCombined)
        }
        if (queries.isEmpty()) return TrackMetadataLookupResult(null, null, null)

        var anyHttpSucceeded = false
        for (query in queries) {
            val attempt = runCatching {
                val encoded = URLEncoder.encode(query, "UTF-8")
                val url = "https://itunes.apple.com/search?term=$encoded&entity=song&limit=5"
                val json = getLiveJsonString(url)
                anyHttpSucceeded = true
                val results = JSONObject(json).optJSONArray("results") ?: return@runCatching null
                val normTargetTitle = ScheduleMatcher.normalizeTitle(cleanTitle.ifBlank { track.title })
                val normTargetArtist = ScheduleMatcher.normalizeTitle(cleanArtist.ifBlank { track.artist })

                var bestObj: JSONObject? = null
                var bestScore = -1
                for (i in 0 until results.length()) {
                    val item = results.optJSONObject(i) ?: continue
                    val art100 = item.optString("artworkUrl100", "").trim()
                    if (!art100.startsWith("http")) continue
                    val itemTitle = ScheduleMatcher.normalizeTitle(item.optString("trackName", ""))
                    val itemArtist = ScheduleMatcher.normalizeTitle(item.optString("artistName", ""))
                    var score = 1
                    if (normTargetTitle.isNotEmpty() && (itemTitle == normTargetTitle || itemTitle.contains(normTargetTitle))) score += 4
                    if (normTargetArtist.isNotEmpty() && (itemArtist == normTargetArtist || itemArtist.contains(normTargetArtist) || normTargetArtist.contains(itemArtist))) score += 4
                    if (score > bestScore) {
                        bestScore = score
                        bestObj = item
                    }
                }
                val chosen = bestObj ?: return@runCatching null
                val art100 = chosen.optString("artworkUrl100", "").trim()
                val art600 = normalizeImageUrl(art100.replace("100x100bb", "600x600bb"))
                val album = chosen.optString("collectionName", "").trim().takeIf { it.isNotEmpty() }
                val trackTimeMs = chosen.optLong("trackTimeMillis", 0L).takeIf { it > 0L }
                TrackMetadataLookupResult(
                    artworkUrl = art600,
                    albumName = album,
                    durationMs = trackTimeMs
                )
            }.getOrNull()
            if (attempt != null && !attempt.artworkUrl.isNullOrBlank()) {
                return attempt
            }
        }
        return if (anyHttpSucceeded) TrackMetadataLookupResult(null, null, null) else null
    }

    private fun lookupDeezerTrackMetadata(track: TrackInfo): TrackMetadataLookupResult? {
        val splitPair = splitTrackArtistTitle(track)
        val cleanArtist = cleanForAlbumArtSearch(splitPair.first)
        val cleanTitle = cleanForAlbumArtSearch(splitPair.second)
        val query = listOf(cleanArtist, cleanTitle).filter { it.isNotBlank() }.joinToString(" ").trim()
        if (query.isBlank()) return null

        return runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "https://api.deezer.com/search?q=$encoded&limit=5"
            val json = getLiveJsonString(url)
            val dataArr = JSONObject(json).optJSONArray("data")
                ?: return@runCatching TrackMetadataLookupResult(null, null, null)
            val normTargetTitle = ScheduleMatcher.normalizeTitle(cleanTitle.ifBlank { splitPair.second })
            val normTargetArtist = ScheduleMatcher.normalizeTitle(cleanArtist.ifBlank { splitPair.first })

            var bestObj: JSONObject? = null
            var bestScore = -1
            for (i in 0 until dataArr.length()) {
                val item = dataArr.optJSONObject(i) ?: continue
                val albumObj = item.optJSONObject("album")
                val cover = albumObj?.optStringFirst("cover_big", "cover_medium", "cover_xl", "cover")
                    ?.let { normalizeImageUrl(it) }
                    ?: continue
                if (!isUsableTrackArtworkUrl(cover)) continue
                val itemTitle = ScheduleMatcher.normalizeTitle(item.optString("title", ""))
                val itemArtist = ScheduleMatcher.normalizeTitle(item.optJSONObject("artist")?.optString("name", "").orEmpty())
                var score = 1
                if (normTargetTitle.isNotEmpty() && (itemTitle == normTargetTitle || itemTitle.contains(normTargetTitle))) score += 4
                if (normTargetArtist.isNotEmpty() && (itemArtist == normTargetArtist || itemArtist.contains(normTargetArtist) || normTargetArtist.contains(itemArtist))) score += 4
                if (score > bestScore) {
                    bestScore = score
                    bestObj = item
                }
            }
            val chosen = bestObj ?: return@runCatching TrackMetadataLookupResult(null, null, null)
            val albumObj = chosen.optJSONObject("album")
            val artUrl = albumObj?.optStringFirst("cover_big", "cover_medium", "cover_xl", "cover")
                ?.let { normalizeImageUrl(it) }
            val albumName = albumObj?.optString("title", "")?.trim()?.takeIf { it.isNotEmpty() }
            val durSec = chosen.optLong("duration", 0L)
            TrackMetadataLookupResult(
                artworkUrl = artUrl,
                albumName = albumName,
                durationMs = if (durSec > 10L) durSec * 1000L else null
            )
        }.getOrNull()
    }

    /**
     * Third-tier metadata & album cover fallback using the authenticated audiometa.io v1 API
     * (`GET https://api.audiometa.io/v1/search?q=...&type=track&limit=5`).
     * Automatically skips when `BuildConfig.AUDIOMETA_API_KEY` is blank or during an HTTP 429
     * rate-limit cooldown window (100 requests/minute per key).
     */
    private fun lookupAudiometaTrackMetadata(track: TrackInfo): TrackMetadataLookupResult? {
        val apiKey = BuildConfig.AUDIOMETA_API_KEY.trim()
        if (apiKey.isEmpty()) return null

        val now = System.currentTimeMillis()
        if (now < sharedAudiometaCooldownUntilMs.get()) return null

        val splitPair = splitTrackArtistTitle(track)
        val cleanArtist = cleanForAlbumArtSearch(splitPair.first)
        val cleanTitle = cleanForAlbumArtSearch(splitPair.second)
        val query = listOf(cleanArtist, cleanTitle).filter { it.isNotBlank() }.joinToString(" ").trim()
        if (query.isBlank()) return null

        return runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "${RadioEndpoints.AUDIOMETA_API_BASE}/search?q=$encoded&type=track&limit=5"
            if (!SecurityPolicy.isSafePublicHttpsUrl(url)) return@runCatching null

            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $apiKey")
                .header("User-Agent", "Alive905AndroidApp/1.0")
                .build()

            liveMetadataClient.newCall(request).execute().use { response ->
                when (response.code) {
                    429 -> {
                        val retryAfterSec = response.header("Retry-After")?.trim()?.toLongOrNull()
                            ?.coerceIn(10L, 120L) ?: 60L
                        sharedAudiometaCooldownUntilMs.set(System.currentTimeMillis() + retryAfterSec * 1000L)
                        return@use null
                    }
                    401, 403 -> {
                        // Back off for 5 minutes if API key is invalid or revoked
                        sharedAudiometaCooldownUntilMs.set(System.currentTimeMillis() + 300_000L)
                        return@use null
                    }
                }
                if (!response.isSuccessful) return@use null
                val json = SecurityPolicy.readBoundedResponseBody(
                    response,
                    SecurityPolicy.MAX_JSON_RESPONSE_BYTES
                )
                parseAudiometaTrackSearchResponse(
                    json = json,
                    targetTitle = cleanTitle.ifBlank { splitPair.second },
                    targetArtist = cleanArtist.ifBlank { splitPair.first }
                )
            }
        }.getOrNull()
    }

    internal fun parseAudiometaTrackSearchResponse(
        json: String,
        targetTitle: String,
        targetArtist: String
    ): TrackMetadataLookupResult {
        val root = JSONObject(json)
        val items = root.optJSONObject("tracks")?.optJSONArray("items")
            ?: root.optJSONArray("items")
            ?: return TrackMetadataLookupResult(null, null, null)

        val normTargetTitle = ScheduleMatcher.normalizeTitle(targetTitle)
        val normTargetArtist = ScheduleMatcher.normalizeTitle(targetArtist)

        var bestObj: JSONObject? = null
        var bestScore = -1
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val albumObj = item.optJSONObject("album")
            val cover = extractAudiometaCoverUrl(albumObj) ?: extractAudiometaCoverUrl(item) ?: continue
            if (!isUsableTrackArtworkUrl(cover)) continue

            val itemTitle = ScheduleMatcher.normalizeTitle(item.optString("name", ""))
            val artistNames = buildList {
                val artistsArr = item.optJSONArray("artists")
                if (artistsArr != null) {
                    for (j in 0 until artistsArr.length()) {
                        val aObj = artistsArr.optJSONObject(j)
                        val aName = aObj?.optString("name", "")?.trim()
                            ?: artistsArr.optString(j, "").trim()
                        if (aName.isNotEmpty()) add(aName)
                    }
                }
                val singleArtist = item.optJSONObject("artist")?.optString("name", "")?.trim()
                    ?: item.optString("artist", "").trim()
                if (singleArtist.isNotEmpty()) add(singleArtist)
            }.joinToString(" ")
            val itemArtist = ScheduleMatcher.normalizeTitle(artistNames)

            var score = 1
            if (normTargetTitle.isNotEmpty() && (itemTitle == normTargetTitle || itemTitle.contains(normTargetTitle))) {
                score += 4
            }
            if (normTargetArtist.isNotEmpty() && (
                itemArtist == normTargetArtist ||
                    itemArtist.contains(normTargetArtist) ||
                    normTargetArtist.contains(itemArtist)
                )
            ) {
                score += 4
            }
            if (score > bestScore) {
                bestScore = score
                bestObj = item
            }
        }

        val chosen = bestObj ?: return TrackMetadataLookupResult(null, null, null)
        val albumObj = chosen.optJSONObject("album")
        val artUrl = extractAudiometaCoverUrl(albumObj) ?: extractAudiometaCoverUrl(chosen)
        val albumName = albumObj?.optString("name", "")?.trim()?.takeIf { it.isNotEmpty() }
        val durationMs = chosen.optLong("duration_ms", 0L).takeIf { it > 10_000L }
            ?: chosen.optLong("duration", 0L).takeIf { it > 10L }?.times(1000L)

        return TrackMetadataLookupResult(
            artworkUrl = artUrl,
            albumName = albumName,
            durationMs = durationMs
        )
    }

    private fun extractAudiometaCoverUrl(container: JSONObject?): String? {
        if (container == null) return null
        val imagesArr = container.optJSONArray("images")
        if (imagesArr != null && imagesArr.length() > 0) {
            var bestUrl: String? = null
            var bestWidth = -1
            for (i in 0 until imagesArr.length()) {
                when (val elem = imagesArr.opt(i)) {
                    is JSONObject -> {
                        val candidate = normalizeImageUrl(elem.optStringFirst("url", "src", "href"))
                            ?: continue
                        val w = elem.optInt("width", 0)
                        // Prefer 300..800px album covers, otherwise pick largest available
                        val score = if (w in 300..800) 10_000 + w else w
                        if (score > bestWidth) {
                            bestWidth = score
                            bestUrl = candidate
                        }
                    }
                    is String -> {
                        val candidate = normalizeImageUrl(elem)
                        if (candidate != null && bestUrl == null) {
                            bestUrl = candidate
                        }
                    }
                }
            }
            if (bestUrl != null) return bestUrl
        }
        return normalizeImageUrl(container.optStringFirst("cover_url", "image_url", "artwork_url", "image", "cover"))
    }

    private fun isMetaRadioDefaultArt(url: String): Boolean {
        val lower = url.lowercase(Locale.ENGLISH)
        val fileName = lower.substringBefore("?").substringAfterLast("/")
        return lower.contains("/img/default") ||
            fileName.startsWith("default.") ||
            fileName.startsWith("default_") ||
            fileName.startsWith("default-") ||
            lower.contains("default_100.") ||
            lower.contains("default_600.") ||
            lower.contains("default-artwork") ||
            lower.contains("default_artwork") ||
            lower.contains("no-artwork") ||
            lower.contains("no_artwork") ||
            lower.contains("noart") ||
            lower.contains("no-art") ||
            lower.contains("no_art") ||
            lower.contains("no-image") ||
            lower.contains("no_image") ||
            lower.contains("alive-905-primary") ||
            lower.contains("alive905-logo") ||
            lower.contains("alive-logo") ||
            lower.contains("placeholder")
    }

    private fun distributeArrayIntoDays(
        arr: JSONArray,
        grouped: LinkedHashMap<String, MutableList<ProgramInfo>>
    ) {
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val nestedPrograms = obj.optJSONArray("programs") ?: obj.optJSONArray("shows")
            val dayRaw = obj.optStringFirst("day", "dayName", "day_of_week", "weekday")
            val matchedDay = normalizeDay(dayRaw)

            if (nestedPrograms != null && matchedDay != null) {
                parseProgramArray(nestedPrograms).forEach { grouped[matchedDay]?.add(it) }
            } else {
                val program = obj.toProgramInfo()
                if (program != null) {
                    val targetDay = matchedDay ?: daysOrder[i % 7]
                    grouped[targetDay]?.add(program)
                }
            }
        }
    }

    private fun parseProgramArray(arr: JSONArray): List<ProgramInfo> = buildList {
        for (i in 0 until arr.length()) {
            arr.optJSONObject(i)?.toProgramInfo()?.let { add(it) }
        }
    }

    private fun normalizeDay(raw: String): String? {
        val clean = raw.trim().lowercase(Locale.ENGLISH)
        if (clean.isEmpty()) return null
        return daysOrder.firstOrNull {
            it.lowercase(Locale.ENGLISH) == clean || it.take(3).lowercase(Locale.ENGLISH) == clean
        } ?: when (clean) {
            "1" -> "Monday"
            "2" -> "Tuesday"
            "3" -> "Wednesday"
            "4" -> "Thursday"
            "5" -> "Friday"
            "6" -> "Saturday"
            "0", "7" -> "Sunday"
            else -> null
        }
    }

    private fun getLiveJsonString(url: String, bypassCache: Boolean = false): String {
        if (!SecurityPolicy.isSafePublicHttpsUrl(url)) error("Blocked unsafe live JSON URL")
        val requestBuilder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "Alive905AndroidApp/1.0")
        if (bypassCache) {
            requestBuilder
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("Cache-Control", "no-cache, no-store, must-revalidate, max-age=0")
                .header("Pragma", "no-cache")
                .header("Expires", "0")
        }
        val request = requestBuilder.build()
        liveMetadataClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("HTTP ${response.code} fetching live metadata")
            }
            return SecurityPolicy.readBoundedResponseBody(response, SecurityPolicy.MAX_JSON_RESPONSE_BYTES)
        }
    }

    private fun JSONObject.toTrackInfo(): TrackInfo? {
        val title = decodeHtmlEntities(optStringFirst("title", "track", "name")).trim()
        val artist = decodeHtmlEntities(optStringFirst("artist", "performer")).trim()
        if (title.isBlank() && artist.isBlank()) return null

        // MetaRadio WordPress API places artwork URLs inside `links` (artwork_600, artwork),
        // while older/custom feeds may place them at the top level or as relative/http paths.
        val linksObj = optJSONObject("links")
        val rawArt = linksObj?.optStringFirst("artwork_600", "artwork", "image_600", "image", "thumbnail")
            ?.let { normalizeImageUrl(it) }
            ?: normalizeImageUrl(optStringFirst("artwork_600", "artwork", "artwork_url", "cover", "cover_art", "image_600", "image", "image_url", "thumbnail"))

        val rawTime = optStringFirst("time", "starttime", "startTime", "played_at")
        val startEpochMs = ScheduleMatcher.parseToInstantEpochMs(rawTime)

        // Optional duration from MetaRadio (duration/length in seconds or endTime/expires)
        val durationSec = optStringFirst("duration", "length", "duration_seconds")
            .toDoubleOrNull()?.takeIf { it > 0.0 }
        val endEpochMs = optStringFirst("endTime", "end_time", "expires", "endDateTime", "endDateTime_unix")
            .takeIf { it.isNotBlank() }
            ?.let { ScheduleMatcher.parseToInstantEpochMs(it) }

        val durationMs = when {
            durationSec != null && durationSec > 10.0 -> (durationSec * 1000.0).toLong()
            startEpochMs != null && endEpochMs != null && endEpochMs > startEpochMs ->
                endEpochMs - startEpochMs
            else -> null
        }

        return TrackInfo(
            title = title.ifBlank { "Alive 90.5FM" },
            artist = artist,
            album = decodeHtmlEntities(optStringFirst("album", "release")).trim(),
            time = ScheduleMatcher.formatTo12HourTime(rawTime),
            rawTime = rawTime,
            token = optStringFirst("token", "playoutid", "id"),
            artworkUrl = rawArt,
            startInstantEpochMs = startEpochMs,
            durationMs = durationMs
        )
    }

    private fun JSONObject.toProgramInfo(): ProgramInfo? {
        val name = decodeHtmlEntities(optStringFirst("name", "title", "programName", "show")).trim()
        if (name.isBlank()) return null
        val description = decodeHtmlEntities(
            optStringFirst("description", "summary", "excerpt")
                .replace(Regex("<[^>]*>"), " ")
        ).replace(Regex("\\s+"), " ").trim()
        val rawFeedType = optShowType()
        val resolvedType = ShowTypeResolver.resolve(
            name = name,
            description = description,
            rawFeedType = rawFeedType
        )
        val structuredPresenters = parsePresentersFromJson()
        val presenterText = optStringFirst("presenter", "host").ifBlank {
            structuredPresenters.joinToString(", ") { it.name }
        }
        val finalPresenters = structuredPresenters.ifEmpty {
            splitPresenterNames(presenterText).map { pName ->
                PresenterInfo(
                    id = ScheduleMatcher.normalizeTitle(pName),
                    name = pName
                )
            }
        }
        return ProgramInfo(
            programId = optStringFirst("programId", "program_id", "id"),
            name = name,
            showType = resolvedType,
            hasFeedShowType = rawFeedType.isNotBlank(),
            presenter = presenterText,
            presenters = finalPresenters,
            startTime = optStringFirst("startTime", "start_time", "start", "time"),
            endTime = optStringFirst("endTime", "end_time", "end"),
            description = description,
            imageUrl = (optJSONObject("links")?.optStringFirst("image_600", "artwork_600", "image", "artwork")
                ?.let { normalizeImageUrl(it) }
                ?: normalizeImageUrl(optStringFirst("image_600", "image", "artwork", "thumbnail"))),
            url = normalizePageUrl(
                optStringFirst("url", "link", "permalink", "show_url", "page_url", "website")
                    .ifBlank {
                        optJSONObject("links")
                            ?.optStringFirst("url", "link", "permalink", "website", "self")
                            .orEmpty()
                    }
            )
        )
    }

    private fun JSONObject.parsePresentersFromJson(): List<PresenterInfo> {
        val candidateKeys = listOf("presenters", "hosts", "presenter_list", "presenterDetails")
        for (key in candidateKeys) {
            if (!has(key) || isNull(key)) continue
            val raw = opt(key) ?: continue
            if (raw is JSONArray) {
                val list = buildList {
                    for (i in 0 until raw.length()) {
                        when (val elem = raw.opt(i)) {
                            is JSONObject -> {
                                val rawName = elem.optStringFirst("name", "title", "display_name", "full_name")
                                if (rawName.isNotBlank()) {
                                    val splitNames = splitPresenterNames(rawName)
                                    val bio = decodeHtmlEntities(
                                        elem.optStringFirst("bio", "description", "about", "excerpt")
                                            .replace(Regex("<[^>]*>"), " ")
                                    ).replace(Regex("\\s+"), " ").trim()
                                    val photos = buildList {
                                        val primary = elem.optStringFirst(
                                            "image_600", "photo_600", "photo", "image", "avatar", "thumbnail", "picture"
                                        )
                                        normalizeImageUrl(primary)?.let { add(it) }
                                        val extraArr = elem.optJSONArray("photos") ?: elem.optJSONArray("images")
                                        if (extraArr != null) {
                                            for (j in 0 until extraArr.length()) {
                                                normalizeImageUrl(extraArr.optString(j, ""))?.let { add(it) }
                                            }
                                        }
                                    }.distinct()

                                    if (splitNames.size > 1) {
                                        // MetaRadio occasionally packs all co-hosts into one JSONObject name string
                                        splitNames.forEach { pName ->
                                            add(
                                                PresenterInfo(
                                                    id = ScheduleMatcher.normalizeTitle(pName),
                                                    name = pName
                                                )
                                            )
                                        }
                                    } else {
                                        val cleanName = splitNames.firstOrNull() ?: rawName
                                        add(
                                            PresenterInfo(
                                                id = elem.optStringFirst("id", "slug")
                                                    .ifBlank { ScheduleMatcher.normalizeTitle(cleanName) },
                                                name = cleanName,
                                                bio = bio,
                                                photoUrl = photos.firstOrNull(),
                                                photos = photos
                                            )
                                        )
                                    }
                                }
                            }
                            is String -> {
                                splitPresenterNames(elem).forEach { pName ->
                                    add(PresenterInfo(id = ScheduleMatcher.normalizeTitle(pName), name = pName))
                                }
                            }
                        }
                    }
                }
                if (list.isNotEmpty()) return list
            }
        }
        return emptyList()
    }

    /**
     * Splits combined presenter strings (e.g. "Sean Hickey & Aranka Nolan",
     * "Kirstin Groll, Rod Staples, Mike Allen & Phil Lane", or "Rod Staples | Mike Allen | Phil Lane")
     * into individual presenter names while keeping parentheticals intact.
     */
    fun splitPresenterNames(raw: String): List<String> {
        val cleaned = decodeHtmlEntities(raw)
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("<[^>]*>"), " ")
            .replace("\t", ", ")
            .replace(Regex(" {2,}"), ", ")
            .replace(Regex("(?i)^(?:hosted|presented)\\s+by\\s+"), "")
            .replace(Regex("(?i)^with\\s+"), "")
            .trim()
        if (cleaned.isEmpty()) return emptyList()

        val parts = mutableListOf<String>()
        val current = StringBuilder()
        var parenDepth = 0
        var i = 0
        while (i < cleaned.length) {
            val c = cleaned[i]
            when {
                c == '(' -> {
                    parenDepth++
                    current.append(c)
                    i++
                }
                c == ')' -> {
                    if (parenDepth > 0) parenDepth--
                    current.append(c)
                    i++
                }
                parenDepth == 0 && (
                    c == ',' || c == '&' || c == '/' || c == '|' ||
                    c == ';' || c == '+' || c == '•' || c == '·' ||
                    c == '\n' || c == '\r'
                ) -> {
                    parts.add(current.toString().trim())
                    current.clear()
                    i++
                }
                parenDepth == 0 && (
                    cleaned.regionMatches(i, " and ", 0, 5, ignoreCase = true) ||
                    cleaned.regionMatches(i, " with ", 0, 6, ignoreCase = true) ||
                    cleaned.regionMatches(i, " feat. ", 0, 7, ignoreCase = true) ||
                    cleaned.regionMatches(i, " feat ", 0, 6, ignoreCase = true) ||
                    cleaned.regionMatches(i, " ft. ", 0, 5, ignoreCase = true) ||
                    cleaned.regionMatches(i, " - ", 0, 3, ignoreCase = false) ||
                    cleaned.regionMatches(i, " – ", 0, 3, ignoreCase = false) ||
                    cleaned.regionMatches(i, " — ", 0, 3, ignoreCase = false)
                ) -> {
                    val step = when {
                        cleaned.regionMatches(i, " feat. ", 0, 7, ignoreCase = true) -> 7
                        cleaned.regionMatches(i, " with ", 0, 6, ignoreCase = true) -> 6
                        cleaned.regionMatches(i, " feat ", 0, 6, ignoreCase = true) -> 6
                        cleaned.regionMatches(i, " and ", 0, 5, ignoreCase = true) -> 5
                        cleaned.regionMatches(i, " ft. ", 0, 5, ignoreCase = true) -> 5
                        else -> 3
                    }
                    parts.add(current.toString().trim())
                    current.clear()
                    i += step
                }
                else -> {
                    current.append(c)
                    i++
                }
            }
        }
        if (current.isNotEmpty()) {
            parts.add(current.toString().trim())
        }

        val ignored = setOf("", "tba", "tbc", "none", "automated", "various", "presenter", "presenters", "host", "hosts")
        return parts
            .map { it.trim().trimEnd('.', ';', '-', ':') }
            .filter { it.lowercase(Locale.ENGLISH) !in ignored }
            .distinctBy { ScheduleMatcher.normalizeTitle(it) }
    }

    /**
     * Deduplicates the 7-day Program Guide into a clean list of shows for the Programs tab,
     * merging all weekly broadcast slots and preserving any previously cached presenter photos/bios.
     */
    fun buildProgramCatalogFromGuide(
        guideByDay: Map<String, List<ProgramInfo>>,
        existingCatalog: List<ProgramCatalogItem> = emptyList()
    ): List<ProgramCatalogItem> {
        val existingByKey = existingCatalog.associateBy { it.id }
        val grouped = linkedMapOf<String, MutableList<Pair<String, ProgramInfo>>>()

        for (day in daysOrder) {
            val shows = guideByDay[day].orEmpty()
            for (show in shows) {
                val key = show.programId.takeIf { it.isNotBlank() }
                    ?: ScheduleMatcher.normalizeTitle(show.name)
                if (key.isBlank()) continue
                grouped.getOrPut(key) { mutableListOf() }.add(day to show)
            }
        }

        return grouped.map { (key, value) ->
            val entries = value
            val primary = entries.first().second
            val existing = existingByKey[key]

            val slots = entries.map { (first, second) ->
                ShowScheduleSlot(
                    day = first,
                    startTime = second.startTime,
                    endTime = second.endTime
                )
            }.distinct()

            // Merge presenters from all slots + existing cached presenter bios & photos
            val mergedPresenters = showPageScraper.mergePresenterLists(
                primary = entries.flatMap { it.second.presenters },
                secondary = existing?.presenters.orEmpty()
            )

            val bestDescription = entries.firstNotNullOfOrNull {
                it.second.description.takeIf { desc -> desc.isNotBlank() }
            } ?: existing?.description.orEmpty()

            val bestImage = entries.firstNotNullOfOrNull { it.second.imageUrl }
                ?: existing?.imageUrl

            val bestUrl = entries.firstNotNullOfOrNull { it.second.url }
                ?: existing?.url

            val bestType = entries.firstOrNull { it.second.hasFeedShowType && it.second.showType.isNotBlank() }
                ?.second?.showType
                ?: primary.showType.ifBlank { existing?.showType.orEmpty() }

            ProgramCatalogItem(
                id = key,
                programId = primary.programId,
                name = primary.name,
                showType = bestType,
                hasFeedShowType = entries.any { it.second.hasFeedShowType } || (existing?.hasFeedShowType == true),
                description = bestDescription,
                imageUrl = bestImage,
                url = bestUrl,
                scheduleSlots = slots,
                presenters = mergedPresenters,
                omnyProgramId = existing?.omnyProgramId,
                omnyShowSlug = existing?.omnyShowSlug,
                omnyShowUrl = existing?.omnyShowUrl,
                detailsFetched = existing?.detailsFetched == true
            )
        }.sortedWith(
            compareBy<ProgramCatalogItem> {
                val norm = ScheduleMatcher.normalizeTitle(it.name)
                // Place automated / station filler slots at the bottom of the Programs directory
                if (norm == "music overnight" || norm == "your sound your community") 1 else 0
            }.thenBy { it.name.lowercase(Locale.ENGLISH) }
        )
    }
    suspend fun fetchShowsDirectoryUrls(): Map<String, String> =
        showPageScraper.fetchShowsDirectoryUrls()

    suspend fun discoverWpPresenters(): Map<String, PresenterInfo> =
        showPageScraper.discoverWpPresenters()

    suspend fun fetchShowDetailsFromPage(
        program: ProgramCatalogItem,
        wpPresenters: Map<String, PresenterInfo> = emptyMap(),
        showsDirectoryUrls: Map<String, String> = emptyMap()
    ): ProgramCatalogItem = showPageScraper.fetchShowDetailsFromPage(
        program = program,
        wpPresenters = wpPresenters,
        showsDirectoryUrls = showsDirectoryUrls
    )

    suspend fun fetchOmnyOrgPrograms(): List<OmnyShowSummary> =
        omnyApiClient.fetchOmnyOrgPrograms()

    fun resolveOmnyShowForProgram(
        program: ProgramCatalogItem,
        orgPrograms: List<OmnyShowSummary>
    ): ResolvedOmnyShow? = omnyApiClient.resolveOmnyShowForProgram(program, orgPrograms)

    fun generateOmnySlugCandidates(program: ProgramCatalogItem): List<String> =
        omnyApiClient.generateOmnySlugCandidates(program)

    suspend fun fetchOmnyClipsForShow(
        programId: String?,
        showSlug: String,
        omnyPageUrl: String,
        pageSize: Int = 10,
        cursor: String? = null
    ): Result<OmnyShowClipsResult> = omnyApiClient.fetchOmnyClipsForShow(
        programId = programId,
        showSlug = showSlug,
        omnyPageUrl = omnyPageUrl,
        pageSize = pageSize,
        cursor = cursor
    )

    fun defaultStationExtras(): StationExtrasData = sponsorScraper.defaultStationExtras()

    suspend fun fetchStationExtras(): StationExtrasData = sponsorScraper.fetchStationExtras()


    private fun probeAudioStreamReachability(): String {
        val t0 = System.currentTimeMillis()
        return try {
            val req = Request.Builder()
                .url(RadioEndpoints.STREAM_URL)
                .header("Range", "bytes=0-1023")
                .header("Icy-MetaData", "1")
                .header("User-Agent", "Alive905AndroidApp/1.0")
                .build()
            liveMetadataClient.newCall(req).execute().use { resp ->
                val ms = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                val ct = resp.header("Content-Type").orEmpty().ifBlank { "stream" }
                if (resp.isSuccessful) {
                    "HTTP ${resp.code} ($ct) • ${ms}ms"
                } else {
                    "HTTP ${resp.code} • ${ms}ms"
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val ms = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
            "Unreachable (${ms}ms): ${t.javaClass.simpleName}"
        }
    }

    suspend fun probeStationNowDiagnostics(
        playerState: String,
        lastPlayerError: String?,
        cachedImageCount: Int,
        downloadedEpisodeCount: Int,
        downloadedBytes: Long
    ): DiagnosticsReport = withContext(Dispatchers.IO) {
        val streamCheck = probeAudioStreamReachability()
        val startMs = System.currentTimeMillis()
        try {
            val freshUrl = "${RadioEndpoints.STATION_NOW_URL}&_t=$startMs&_r=${Random.nextInt(100_000, 999_999)}"
            val request = Request.Builder()
                .url(freshUrl)
                .header("Accept", "application/json")
                .header("User-Agent", "Alive905AndroidApp/1.0")
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("Cache-Control", "no-cache, no-store, must-revalidate, max-age=0")
                .header("Pragma", "no-cache")
                .header("Expires", "0")
                .build()

            liveMetadataClient.newCall(request).execute().use { response ->
                val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                val code = response.code
                val cfMitigatedHeader = response.header("cf-mitigated").orEmpty()
                val cfRay = response.header("cf-ray").orEmpty()
                val serverHeader = response.header("server").orEmpty()
                val body = try {
                    SecurityPolicy.readBoundedResponseBody(response, SecurityPolicy.MAX_JSON_RESPONSE_BYTES)
                } catch (_: Throwable) {
                    ""
                }
                val trimmed = body.trimStart()
                val isJson = trimmed.startsWith("{")
                val looksLikeCfChallenge = cfMitigatedHeader.isNotBlank() ||
                    trimmed.contains("Just a moment", ignoreCase = true) ||
                    trimmed.contains("cf-browser-verification", ignoreCase = true) ||
                    trimmed.contains("Attention Required! | Cloudflare", ignoreCase = true) ||
                    (code == 403 && serverHeader.contains("cloudflare", ignoreCase = true))

                val cfDetail = when {
                    looksLikeCfChallenge -> buildString {
                        append("BLOCKED / CHALLENGED")
                        if (cfMitigatedHeader.isNotBlank()) append(" (cf-mitigated: $cfMitigatedHeader)")
                        if (cfRay.isNotBlank()) append(" • Ray: $cfRay")
                    }
                    cfRay.isNotBlank() -> "Pass (CF-Ray: $cfRay)"
                    else -> "No WAF challenge detected"
                }

                if (response.isSuccessful && isJson && !looksLikeCfChallenge) {
                    val root = JSONObject(trimmed)
                    val programNowObj = root.optJSONObject("program_now")
                    val showName = programNowObj?.optString("name", "")?.trim().orEmpty()
                    val nowObj = root.optJSONObject("now") ?: root.optJSONArray("now")?.optJSONObject(0)
                    val trackTitle = nowObj?.optString("title", "")?.trim().orEmpty()
                    val trackArtist = nowObj?.optString("artist", "")?.trim().orEmpty()
                    val trackSummary = listOf(trackTitle, trackArtist).filter { it.isNotBlank() }.joinToString(" — ")
                    val missingMetaRadioPayload = programNowObj == null && nowObj == null && root.optJSONArray("recent") == null && root.optJSONObject("recent") == null

                    DiagnosticsReport(
                        checkedAtEpochMs = System.currentTimeMillis(),
                        httpCode = code,
                        latencyMs = latency,
                        cloudflareMitigated = false,
                        metaRadioOutageSuspected = missingMetaRadioPayload,
                        statusSummary = if (missingMetaRadioPayload) {
                            "HTTP $code (${latency}ms) • Empty MetaRadio payload (possible outage)"
                        } else {
                            "HTTP $code OK • ${latency}ms"
                        },
                        cloudflareDetail = cfDetail,
                        parsedShowName = showName.ifBlank { "None reported" },
                        parsedTrackSummary = trackSummary.ifBlank { "Presenter / Studio On Air" },
                        playerState = playerState,
                        lastPlayerError = lastPlayerError,
                        cachedImageCount = cachedImageCount,
                        downloadedEpisodeCount = downloadedEpisodeCount,
                        downloadedBytes = downloadedBytes,
                        audioStreamReachability = streamCheck
                    )
                } else {
                    val isServerOutage = code >= 500 || (response.isSuccessful && !isJson && !looksLikeCfChallenge)
                    val reason = when {
                        looksLikeCfChallenge -> "HTTP $code (${latency}ms) • Blocked by Cloudflare WAF"
                        code >= 500 -> "HTTP $code (${latency}ms) • MetaRadio / Origin Server Outage"
                        !response.isSuccessful -> "HTTP $code Error • ${latency}ms"
                        else -> "HTTP $code (${latency}ms) • Non-JSON response (possible MetaRadio outage)"
                    }
                    DiagnosticsReport(
                        checkedAtEpochMs = System.currentTimeMillis(),
                        httpCode = code,
                        latencyMs = latency,
                        cloudflareMitigated = looksLikeCfChallenge,
                        metaRadioOutageSuspected = isServerOutage,
                        statusSummary = reason,
                        cloudflareDetail = cfDetail,
                        parsedShowName = "Unavailable",
                        parsedTrackSummary = "Unavailable",
                        playerState = playerState,
                        lastPlayerError = lastPlayerError,
                        cachedImageCount = cachedImageCount,
                        downloadedEpisodeCount = downloadedEpisodeCount,
                        downloadedBytes = downloadedBytes,
                        audioStreamReachability = streamCheck
                    )
                }
            }
        } catch (t: Throwable) {
            val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            DiagnosticsReport(
                checkedAtEpochMs = System.currentTimeMillis(),
                httpCode = null,
                latencyMs = latency,
                cloudflareMitigated = false,
                metaRadioOutageSuspected = true,
                statusSummary = "Network / Timeout Error (${latency}ms): ${t.javaClass.simpleName}",
                cloudflareDetail = "Not reached",
                parsedShowName = "Unavailable",
                parsedTrackSummary = "Unavailable",
                playerState = playerState,
                lastPlayerError = lastPlayerError,
                cachedImageCount = cachedImageCount,
                downloadedEpisodeCount = downloadedEpisodeCount,
                downloadedBytes = downloadedBytes,
                audioStreamReachability = streamCheck
            )
        }
    }
}
