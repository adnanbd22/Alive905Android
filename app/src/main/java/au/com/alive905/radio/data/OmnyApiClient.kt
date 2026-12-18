package au.com.alive905.radio.data

import au.com.alive905.radio.data.HtmlParsingUtils.optStringFirst
import au.com.alive905.radio.security.SecurityPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

internal class OmnyApiClient(
    private val liveMetadataClient: OkHttpClient
) {
    fun extractOmnyShowFromHtml(html: String): ResolvedOmnyShow? {
        val unescaped = html.replace("\\/", "/")

        val slugMatch = Regex("(?i)https?://(?:www\\.)?omny\\.fm/shows/([a-z0-9-]+)").find(unescaped)
        val slug = slugMatch?.groupValues?.getOrNull(1)?.trim()?.lowercase(Locale.ENGLISH).orEmpty()

        val uuidFromPlaylist = Regex(
            "(?i)https?://(?:www\\.)?omnycontent\\.com/d/playlist/[0-9a-f-]+/([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})"
        ).find(unescaped)?.groupValues?.getOrNull(1)?.lowercase(Locale.ENGLISH)

        val uuidFromApi = Regex(
            "(?i)https?://api\\.omny\\.fm/(?:api/)?orgs/[0-9a-f-]+/programs/([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})"
        ).find(unescaped)?.groupValues?.getOrNull(1)?.lowercase(Locale.ENGLISH)

        val programId = uuidFromPlaylist ?: uuidFromApi
        if (slug.isBlank() && programId.isNullOrBlank()) return null

        val publishedUrl = if (slug.isNotBlank()) "https://omny.fm/shows/$slug" else ""
        return ResolvedOmnyShow(
            programId = programId,
            slug = slug,
            publishedUrl = publishedUrl
        )
    }

    /**
     * Simple GET helper for Omny Studio's Consumer API (avoids custom Cache-Control/Pragma headers
     * per Omny's official Consumer API & Cloudflare WAF recommendations).
     */
    private fun getOmnyJsonString(url: String): String {
        if (!SecurityPolicy.isSafePublicHttpsUrl(url)) error("Blocked unsafe Omny API URL")
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .build()
        liveMetadataClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("HTTP ${response.code} fetching Omny API")
            }
            return SecurityPolicy.readBoundedResponseBody(response, SecurityPolicy.MAX_JSON_RESPONSE_BYTES)
        }
    }

    /**
     * Fetches Alive 90.5FM's public Omny Studio programs catalog once so shows can be matched
     * to their Omny Studio programId UUID and slug.
     */
    suspend fun fetchOmnyOrgPrograms(): List<OmnyShowSummary> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            val json = getOmnyJsonString("${RadioEndpoints.OMNY_API_BASE}/programs")
            val root = JSONObject(json)
            val arr = root.optJSONArray("Programs") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("Id", "").trim()
                    val slug = obj.optString("Slug", "").trim().lowercase(Locale.ENGLISH)
                    val name = obj.optString("Name", "").trim()
                    if (slug.isBlank() && id.isBlank()) continue
                    val publishedUrl = obj.optString("PublishedUrl", "").trim()
                        .takeIf { it.startsWith("http") }
                        ?: if (slug.isNotBlank()) "https://omny.fm/shows/$slug" else ""
                    val art = obj.optString("ArtworkUrl", "").trim()
                        .takeIf { it.startsWith("http") }
                    add(
                        OmnyShowSummary(
                            id = id,
                            slug = slug,
                            name = name.ifBlank { slug },
                            publishedUrl = publishedUrl,
                            artworkUrl = art
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Matches an Alive 90.5FM catalog show to its Omny Studio programId UUID, slug, and public URL.
     */
    fun resolveOmnyShowForProgram(
        program: ProgramCatalogItem,
        orgPrograms: List<OmnyShowSummary>
    ): ResolvedOmnyShow? {
        // 1. Direct match from previously extracted webpage embed (enriched with UUID from orgPrograms if available)
        if (!program.omnyShowSlug.isNullOrBlank() || !program.omnyProgramId.isNullOrBlank()) {
            val slug = program.omnyShowSlug?.trim()?.lowercase(Locale.ENGLISH).orEmpty()
            val matchedOrg = orgPrograms.firstOrNull { omny ->
                (!program.omnyProgramId.isNullOrBlank() && omny.id.equals(program.omnyProgramId, ignoreCase = true)) ||
                    (slug.isNotBlank() && omny.slug.equals(slug, ignoreCase = true))
            }
            val finalSlug = slug.ifBlank { matchedOrg?.slug.orEmpty() }
            val finalId = program.omnyProgramId ?: matchedOrg?.id?.takeIf { it.isNotBlank() }
            val finalUrl = program.omnyShowUrl?.takeIf { it.startsWith("http") }
                ?: matchedOrg?.publishedUrl?.takeIf { it.startsWith("http") }
                ?: if (finalSlug.isNotBlank()) "https://omny.fm/shows/$finalSlug" else ""
            if (finalSlug.isNotBlank() || !finalId.isNullOrBlank()) {
                return ResolvedOmnyShow(programId = finalId, slug = finalSlug, publishedUrl = finalUrl)
            }
        }

        if (orgPrograms.isEmpty()) return null

        val normName = ScheduleMatcher.normalizeTitle(program.name)
        val strippedThe = normName.removePrefix("the ").trim()
        val strippedShow = strippedThe.removeSuffix(" show").trim()
        val urlSlug = program.url?.trimEnd('/')?.substringAfterLast("/")?.lowercase(Locale.ENGLISH).orEmpty()
        val urlSlugNoThe = urlSlug.removePrefix("the-")

        // 2. Exact slug or normalized title match
        orgPrograms.firstOrNull { omny ->
            val oNorm = ScheduleMatcher.normalizeTitle(omny.name)
            val oNoThe = oNorm.removePrefix("the ").trim()
            val oCore = oNoThe.removeSuffix(" show").trim()
            (urlSlug.isNotBlank() && (omny.slug.equals(urlSlug, ignoreCase = true) || omny.slug.equals(urlSlugNoThe, ignoreCase = true))) ||
                oNorm == normName ||
                oNoThe == strippedThe ||
                (strippedShow.length >= 4 && oCore == strippedShow)
        }?.let {
            return ResolvedOmnyShow(programId = it.id.ifBlank { null }, slug = it.slug, publishedUrl = it.publishedUrl)
        }

        // 3. Partial containment match (e.g. "Monday Drive" <-> "Monday Drive Show")
        if (strippedShow.length >= 5) {
            orgPrograms.firstOrNull { omny ->
                val oCore = ScheduleMatcher.normalizeTitle(omny.name)
                    .removePrefix("the ")
                    .removeSuffix(" show")
                    .trim()
                oCore.length >= 5 && (oCore.contains(strippedShow) || strippedShow.contains(oCore))
            }?.let {
                return ResolvedOmnyShow(programId = it.id.ifBlank { null }, slug = it.slug, publishedUrl = it.publishedUrl)
            }
        }

        // 4. Token overlap match (handles punctuation/subtitle variations)
        val pTokens = strippedShow.split(" ").filter { it.length >= 3 }.toSet()
        if (pTokens.size >= 2) {
            val bestMatch = orgPrograms
                .mapNotNull { omny ->
                    val oTokens = ScheduleMatcher.normalizeTitle(omny.name).split(" ").filter { it.length >= 3 }.toSet()
                    val overlap = pTokens.intersect(oTokens).size
                    if (overlap >= 2 && overlap * 2 >= pTokens.size) omny to overlap else null
                }
                .maxByOrNull { it.second }
                ?.first
            if (bestMatch != null) {
                return ResolvedOmnyShow(
                    programId = bestMatch.id.ifBlank { null },
                    slug = bestMatch.slug,
                    publishedUrl = bestMatch.publishedUrl
                )
            }
        }

        return null
    }

    /**
     * Generates plausible Omny Studio slugs directly from a show's name/URL so clips can be
     * fetched via `https://api.omny.fm/programs/{slug}/clips` even if org listing didn't match.
     */
    fun generateOmnySlugCandidates(program: ProgramCatalogItem): List<String> {
        val norm = ScheduleMatcher.normalizeTitle(program.name)
        val base = norm.replace(" ", "-").trim('-')
        val noThe = base.removePrefix("the-")
        val urlSlug = program.url?.trimEnd('/')?.substringAfterLast("/")?.lowercase(Locale.ENGLISH).orEmpty()
        val urlNoThe = urlSlug.removePrefix("the-")
        return buildList {
            if (!program.omnyShowSlug.isNullOrBlank()) add(program.omnyShowSlug.trim().lowercase(Locale.ENGLISH))
            if (urlSlug.isNotBlank()) add(urlSlug)
            if (urlNoThe.isNotBlank()) add(urlNoThe)
            if (base.isNotBlank()) add(base)
            if (noThe.isNotBlank()) add(noThe)
            if (noThe.isNotBlank() && !noThe.endsWith("-show")) add("$noThe-show")
            if (noThe.endsWith("-show")) add(noThe.removeSuffix("-show"))
        }.filter { it.length >= 3 }.distinct().take(5)
    }

    /**
     * Fetches the latest playable on-demand audio clips using the OFFICIAL Omny Consumer API routes:
     * 1. By programId UUID: `https://api.omny.fm/orgs/{orgId}/programs/{programId}/clips?pageSize=...`
     * 2. By program slug:   `https://api.omny.fm/programs/{programSlug}/clips?pageSize=...` (without `/orgs/{orgId}`)
     */
    suspend fun fetchOmnyClipsForShow(
        programId: String?,
        showSlug: String,
        omnyPageUrl: String,
        pageSize: Int = 10,
        cursor: String? = null
    ): Result<OmnyShowClipsResult> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            val cleanId = programId?.trim().orEmpty()
            val cleanSlug = showSlug.trim().lowercase(Locale.ENGLISH)
            val safePageSize = pageSize.coerceIn(1, 50)
            val cursorQuery = cursor?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.let { "&cursor=${URLEncoder.encode(it, "UTF-8")}" }
                .orEmpty()

            var body: String? = null
            var lastError: Throwable? = null
            var resolvedProgramId = cleanId.ifBlank { null }

            // 1. Try official UUID endpoint first when programId is available
            if (cleanId.isNotBlank()) {
                val idUrl = "${RadioEndpoints.OMNY_API_BASE}/programs/$cleanId/clips?pageSize=$safePageSize$cursorQuery"
                runCatchingCancellable { getOmnyJsonString(idUrl) }
                    .onSuccess { body = it }
                    .onFailure { lastError = it }
            }

            // 2. Try official slug endpoint (NO /orgs/{orgId} prefix!)
            if (body == null && cleanSlug.isNotBlank()) {
                val slugUrl = "${RadioEndpoints.OMNY_API_ROOT}/programs/$cleanSlug/clips?pageSize=$safePageSize$cursorQuery"
                runCatchingCancellable { getOmnyJsonString(slugUrl) }
                    .onSuccess { body = it }
                    .onFailure { lastError = it }
            }

            // 3. Secondary fallback: resolve program metadata by slug to obtain PublishedUrl & ProgramId
            var resolvedUrl = omnyPageUrl.trim()
            if (body == null && cleanSlug.isNotBlank()) {
                val progInfoJson = runCatchingCancellable {
                    getOmnyJsonString("${RadioEndpoints.OMNY_API_ROOT}/programs/$cleanSlug")
                }.getOrNull()
                if (!progInfoJson.isNullOrBlank()) {
                    val progObj = JSONObject(progInfoJson)
                    val discoveredId = progObj.optString("Id", "").trim()
                    val discoveredPubUrl = progObj.optString("PublishedUrl", "").trim()
                    if (discoveredPubUrl.startsWith("http")) resolvedUrl = discoveredPubUrl
                    if (discoveredId.isNotBlank()) {
                        resolvedProgramId = discoveredId
                        val idUrl = "${RadioEndpoints.OMNY_API_BASE}/programs/$discoveredId/clips?pageSize=$safePageSize$cursorQuery"
                        runCatchingCancellable { getOmnyJsonString(idUrl) }
                            .onSuccess { body = it }
                            .onFailure { lastError = it }
                    }
                }
            }

            val jsonBody = body ?: throw (lastError ?: IllegalStateException("No Omny clips response"))
            val root = JSONObject(jsonBody)
            val arr = root.optJSONArray("Clips") ?: JSONArray()
            val nextCursor = root.optString("Cursor", "")
                .trim()
                .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            val totalCount = if (root.has("TotalCount") && !root.isNull("TotalCount")) {
                root.optInt("TotalCount", -1).takeIf { it >= 0 }
            } else {
                null
            }
            var discoveredSlug = cleanSlug

            val clips = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("Id", "").trim()
                    val title = obj.optString("Title", "").trim()
                    if (discoveredSlug.isBlank()) {
                        discoveredSlug = obj.optString("ProgramSlug", "").trim().lowercase(Locale.ENGLISH)
                    }
                    if (resolvedProgramId.isNullOrBlank()) {
                        resolvedProgramId = obj.optString("ProgramId", "").trim().ifBlank { null }
                    }
                    val mediaUrls = obj.optJSONObject("MediaUrls")
                    val audioUrl = obj.optString("AudioUrl", "").trim()
                        .takeIf { it.startsWith("http") }
                        ?: mediaUrls?.optString("AudioUrl", "")?.trim()
                            ?.takeIf { it.startsWith("http") }
                        ?: continue
                    if (title.isBlank()) continue
                    val plainDesc = obj.optStringFirst("Description", "Summary")
                    val htmlDesc = obj.optString("DescriptionHtml", "").trim()
                    val rawDesc = plainDesc.ifBlank { htmlDesc }
                    val desc = HtmlParsingUtils.decodeHtmlEntities(
                        rawDesc
                            .replace(Regex("(?i)<br\\s*/?>"), " ")
                            .replace(Regex("(?i)</p>\\s*<p[^>]*>"), " ")
                            .replace(Regex("<[^>]*>"), " ")
                    )
                        .replace(Regex("\\s+"), " ")
                        .trim()
                    val img = HtmlParsingUtils.normalizeImageUrl(
                        obj.optStringFirst("ImageUrl", "ArtworkUrl", "ThumbnailUrl")
                            .ifBlank { mediaUrls?.optStringFirst("ImageUrl", "ArtworkUrl").orEmpty() }
                    )
                    val publishedUtc = obj.optString("PublishedUtc", "").trim()
                    val durationSec = obj.optDouble("DurationSeconds", 0.0).takeIf { !it.isNaN() && it > 0.0 } ?: 0.0
                    val clipUrl = obj.optStringFirst("PublishedUrl", "ShareUrl")
                        .takeIf { it.startsWith("http") }
                    add(
                        OmnyClipInfo(
                            id = id.ifBlank { audioUrl },
                            title = title,
                            description = desc,
                            audioUrl = audioUrl,
                            imageUrl = img,
                            publishedUtc = publishedUtc,
                            durationSeconds = durationSec,
                            clipUrl = clipUrl
                        )
                    )
                }
            }

            val rawReturnedCount = arr.length()
            val hasMore = nextCursor != null &&
                rawReturnedCount > 0 &&
                (if (totalCount != null) clips.size < totalCount else rawReturnedCount >= safePageSize)

            val finalPageUrl = resolvedUrl.takeIf { it.startsWith("http") }
                ?: if (discoveredSlug.isNotBlank()) "https://omny.fm/shows/$discoveredSlug" else ""

            OmnyShowClipsResult(
                showSlug = discoveredSlug,
                omnyPageUrl = finalPageUrl,
                clips = clips,
                programId = resolvedProgramId,
                nextCursor = nextCursor,
                totalCount = totalCount,
                hasMore = hasMore
            )
        }
    }

}
