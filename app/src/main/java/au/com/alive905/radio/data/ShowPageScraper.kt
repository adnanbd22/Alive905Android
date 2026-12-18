package au.com.alive905.radio.data

import au.com.alive905.radio.data.HtmlParsingUtils.decodeHtmlEntities
import au.com.alive905.radio.data.HtmlParsingUtils.extractAllImagesWithPositions
import au.com.alive905.radio.data.HtmlParsingUtils.extractCandidateHeadings
import au.com.alive905.radio.data.HtmlParsingUtils.extractMetaContent
import au.com.alive905.radio.data.HtmlParsingUtils.isChromeImageUrl
import au.com.alive905.radio.data.HtmlParsingUtils.normalizeImageUrl
import au.com.alive905.radio.data.HtmlParsingUtils.normalizePageUrl
import au.com.alive905.radio.data.HtmlParsingUtils.normalizeWpImageBase
import au.com.alive905.radio.data.HtmlParsingUtils.optStringFirst
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

internal class ShowPageScraper(
    private val httpClient: OkHttpClient,
    private val omnyApiClient: OmnyApiClient
) {
    companion object {
        private val ERROR_TITLE_REGEX = Regex(
            "(?is)<title>[^<]*(?:page not found|\\b404\\b|error establishing a database connection|502 bad gateway|503 service)[^<]*</title>"
        )

        internal fun isErrorOrChallengeHtml(html: String): Boolean {
            val trimmed = html.trim()
            if (trimmed.length < 200) return true
            val sample = trimmed.take(4096)
            return sample.contains("cf-browser-verification", ignoreCase = true) ||
                sample.contains("challenge-platform", ignoreCase = true) ||
                sample.contains("Attention Required! | Cloudflare", ignoreCase = true) ||
                (sample.contains("Just a moment", ignoreCase = true) && sample.contains("cloudflare", ignoreCase = true)) ||
                sample.contains("Enable JavaScript and cookies to continue", ignoreCase = true) ||
                ERROR_TITLE_REGEX.containsMatchIn(sample)
        }
    }

    private val showTitleStopWords = setOf(
        "the", "in", "on", "at", "of", "for", "and", "with", "show", "radio", "alive", "905", "fm"
    )

    private fun stripShowStopWords(raw: String): String =
        ScheduleMatcher.normalizeTitle(raw)
            .split(" ")
            .filter { it.isNotEmpty() && it !in showTitleStopWords && !it.all(Char::isDigit) }
            .joinToString(" ")

    /**
     * Fetches Alive 90.5FM's WordPress show custom post types AND shows directory pages once
     * to map every show title/slug (including stopword-normalized keys) to its exact webpage URL.
     */
    suspend fun fetchShowsDirectoryUrls(): Map<String, String> = withContext(Dispatchers.IO) {
        val map = linkedMapOf<String, String>()

        fun registerShowLink(rawUrl: String, titleHint: String = "") {
            val url = normalizePageUrl(rawUrl) ?: return
            val slug = url.trimEnd('/').substringAfterLast("/")
            if (slug.isBlank() || slug.equals("alive-905fm-shows", ignoreCase = true) || slug.equals("page", ignoreCase = true)) {
                return
            }
            val slugClean = slug.replace(Regex("-\\d+$"), "")
            val normSlug = ScheduleMatcher.normalizeTitle(slugClean.replace("-", " "))
            if (normSlug.isNotEmpty()) map.putIfAbsent(normSlug, url)
            val compactSlug = normSlug.replace(" ", "")
            if (compactSlug.length >= 4) map.putIfAbsent(compactSlug, url)
            val coreSlug = stripShowStopWords(normSlug)
            if (coreSlug.length >= 4) map.putIfAbsent(coreSlug, url)

            if (titleHint.length in 2..90) {
                val normText = ScheduleMatcher.normalizeTitle(titleHint)
                if (normText.isNotEmpty()) map.putIfAbsent(normText, url)
                val compactText = normText.replace(" ", "")
                if (compactText.length >= 4) map.putIfAbsent(compactText, url)
                val coreText = stripShowStopWords(normText)
                if (coreText.length >= 4) map.putIfAbsent(coreText, url)
            }
        }

        // 1. WordPress REST API JSON first (covers exposed show/program CPTs in bulk)
        try {
            val typesJson = HtmlParsingUtils.getJsonString(httpClient, "${RadioEndpoints.WP_API_BASE}/types")
            val typesRoot = JSONObject(typesJson)
            val restBases = mutableListOf<String>()
            val keys = typesRoot.keys()
            while (keys.hasNext()) {
                val slug = keys.next()
                val obj = typesRoot.optJSONObject(slug) ?: continue
                val restBase = obj.optString("rest_base", "").trim()
                val lower = "$slug $restBase".lowercase(Locale.ENGLISH)
                if (restBase.isNotBlank() && (lower.contains("show") || lower.contains("program"))) {
                    restBases.add(restBase)
                }
            }
            for (restBase in restBases.distinct().take(3)) {
                for (page in 1..5) {
                    val itemsJson = runCatchingCancellable {
                        HtmlParsingUtils.getJsonString(httpClient, "${RadioEndpoints.WP_API_BASE}/$restBase?per_page=100&page=$page")
                    }.getOrNull() ?: break
                    val arr = runCatching { JSONArray(itemsJson) }.getOrNull() ?: break
                    if (arr.length() == 0) break
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val link = obj.optString("link", "").trim()
                        val rawTitle = obj.optJSONObject("title")?.optString("rendered", "").orEmpty()
                        val cleanTitle = decodeHtmlEntities(rawTitle.replace(Regex("<[^>]*>"), " "))
                            .replace(Regex("\\s+"), " ")
                            .trim()
                        if (link.startsWith("http")) {
                            registerShowLink(link, cleanTitle)
                        }
                    }
                    if (arr.length() < 100) break
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
        }

        // 2. Paginate /alive-905fm-shows/ (up to 8 pages; stops immediately when no next page exists)
        for (page in 1..8) {
            val pageUrl = if (page == 1) RadioEndpoints.SHOWS_DIRECTORY_URL else "${RadioEndpoints.SHOWS_DIRECTORY_URL}page/$page/"
            val html = runCatchingCancellable { HtmlParsingUtils.getRawText(httpClient, pageUrl) }
                    .getOrNull()
                    ?.takeUnless(::isErrorOrChallengeHtml) ?: break
            val linkRegex = Regex("(?is)<a\\b[^>]+href=[\"']([^\"']*/alive-905fm-shows/[^\"'#?]+/?)[\"'][^>]*>(.*?)</a>")
            var foundOnPage = 0
            for (m in linkRegex.findAll(html)) {
                val href = m.groupValues[1]
                if (href.contains("/page/", ignoreCase = true)) continue
                val linkText = decodeHtmlEntities(m.groupValues[2].replace(Regex("<[^>]*>"), " "))
                    .replace(Regex("\\s+"), " ")
                    .trim()
                registerShowLink(href, linkText)
                foundOnPage++
            }
            if (foundOnPage == 0 || !html.contains("/alive-905fm-shows/page/${page + 1}", ignoreCase = true)) break
        }

        map
    }

    /**
     * Attempts to discover ALL presenter profiles & photos in bulk from the WordPress REST API
     * (`/wp-json/wp/v2/types`), paginating across pages 1..3 and inspecting featured media,
     * Yoast og_image, ACF image fields, and body images.
     */
    suspend fun discoverWpPresenters(): Map<String, PresenterInfo> = withContext(Dispatchers.IO) {
        val discovered = linkedMapOf<String, PresenterInfo>()
        try {
            val typesJson = HtmlParsingUtils.getJsonString(httpClient, "${RadioEndpoints.WP_API_BASE}/types")
            val typesRoot = JSONObject(typesJson)
            val restBases = mutableListOf<String>()
            val keys = typesRoot.keys()
            while (keys.hasNext()) {
                val slug = keys.next()
                val obj = typesRoot.optJSONObject(slug) ?: continue
                val restBase = obj.optString("rest_base", "").trim()
                val lower = "$slug $restBase".lowercase(Locale.ENGLISH)
                if (restBase.isNotBlank() && (
                    lower.contains("presenter") ||
                    lower.contains("host") ||
                    lower.contains("team") ||
                    lower.contains("people") ||
                    lower.contains("member") ||
                    lower.contains("staff")
                )) {
                    restBases.add(restBase)
                }
            }

            for (restBase in restBases.distinct().take(5)) {
                for (page in 1..3) {
                    val itemsJson = runCatchingCancellable {
                        HtmlParsingUtils.getJsonString(httpClient, "${RadioEndpoints.WP_API_BASE}/$restBase?per_page=100&page=$page&_embed")
                    }.getOrNull() ?: break
                    val arr = runCatching { JSONArray(itemsJson) }.getOrNull() ?: break
                    if (arr.length() == 0) break

                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val rawTitle = item.optJSONObject("title")?.optString("rendered", "")
                            ?: item.optString("name", "")
                        val cleanName = decodeHtmlEntities(rawTitle.replace(Regex("<[^>]*>"), "")).trim()
                        if (cleanName.isBlank()) continue

                        val rawBio = item.optJSONObject("content")?.optString("rendered", "")
                            ?: item.optJSONObject("excerpt")?.optString("rendered", "")
                            ?: ""
                        val cleanBio = decodeHtmlEntities(rawBio.replace(Regex("<[^>]*>"), " "))
                            .replace(Regex("\\s+"), " ")
                            .trim()

                        val photos = mutableListOf<String>()
                        // 1. Embedded featured media
                        val featuredMedia = item.optJSONObject("_embedded")
                            ?.optJSONArray("wp:featuredmedia")
                            ?.optJSONObject(0)
                        featuredMedia?.optString("source_url", "")
                            ?.let { normalizeImageUrl(it) }
                            ?.takeIf { !isChromeImageUrl(it) }
                            ?.let { photos.add(it) }
                        val sizes = featuredMedia?.optJSONObject("media_details")?.optJSONObject("sizes")
                        listOf("medium_large", "large", "full", "medium").forEach { sizeKey ->
                            sizes?.optJSONObject(sizeKey)?.optString("source_url", "")
                                ?.let { normalizeImageUrl(it) }
                                ?.takeIf { !isChromeImageUrl(it) }
                                ?.let { photos.add(it) }
                        }

                        // 2. Yoast SEO og_image
                        item.optJSONObject("yoast_head_json")
                            ?.optJSONArray("og_image")
                            ?.optJSONObject(0)
                            ?.optString("url", "")
                            ?.let { normalizeImageUrl(it) }
                            ?.takeIf { !isChromeImageUrl(it) }
                            ?.let { photos.add(it) }

                        // 3. ACF custom fields (string URL or { url: "..." } object)
                        val acf = item.optJSONObject("acf")
                        if (acf != null) {
                            val acfPhotoKeys = listOf(
                                "photo", "image", "presenter_photo", "presenter_image",
                                "profile_photo", "profile_picture", "avatar", "headshot", "picture"
                            )
                            for (k in acfPhotoKeys) {
                                when (val v = acf.opt(k)) {
                                    is String -> normalizeImageUrl(v)
                                        ?.takeIf { !isChromeImageUrl(it) }
                                        ?.let { photos.add(it) }
                                    is JSONObject -> normalizeImageUrl(v.optStringFirst("url", "source_url"))
                                        ?.takeIf { !isChromeImageUrl(it) }
                                        ?.let { photos.add(it) }
                                }
                            }
                        }

                        // 4. First portrait image in presenter content if still empty
                        if (photos.isEmpty() && rawBio.isNotBlank()) {
                            extractAllImagesWithPositions(rawBio)
                                .filter { !isCbfOrBannerImage(it) && !isChromeImageUrl(it.url) }
                                .map { it.url }
                                .firstOrNull()
                                ?.let { photos.add(it) }
                        }

                        val uniquePhotos = photos.distinctBy { normalizeWpImageBase(it) }
                        val normKey = ScheduleMatcher.normalizeTitle(cleanName)
                        if (normKey.isNotEmpty() && (uniquePhotos.isNotEmpty() || cleanBio.isNotBlank())) {
                            val existing = discovered[normKey]
                            if (existing == null || existing.allPhotos.isEmpty()) {
                                discovered[normKey] = PresenterInfo(
                                    id = normKey,
                                    name = cleanName,
                                    bio = cleanBio.ifBlank { existing?.bio.orEmpty() },
                                    photoUrl = uniquePhotos.firstOrNull() ?: existing?.photoUrl,
                                    photos = uniquePhotos.ifEmpty { existing?.allPhotos.orEmpty() }
                                )
                            }
                        }
                    }
                    if (arr.length() < 100) break
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
        }
        discovered
    }

    /**
     * Fallback: queries WordPress's public Media Library (`/wp-json/wp/v2/media?search=...`)
     * for a presenter whose photo wasn't found via CPT or show page HTML.
     * Requires at least 2 name tokens (never searches bare first names) and blocks unrelated
     * flyers, banners, or money/currency topic illustrations.
     */
    private fun searchWpMediaForPresenter(
        presenterName: String,
        excludedBaseNames: Set<String>,
        showName: String = ""
    ): String? {
        val cleanName = ScheduleMatcher.stripDiacritics(
            presenterName.replace(Regex("\\([^)]*\\)"), " ")
        ).trim()
        val allTokens = ScheduleMatcher.normalizeTitle(cleanName).split(" ").filter { it.length >= 2 }
        // Never search global WP Media Library on a bare first name alone
        if (allTokens.size < 2) return null

        val genericWords = setOf(
            "show", "radio", "alive", "905", "photo", "image", "picture", "presenter",
            "host", "banner", "cover", "logo", "cbf", "sponsor", "final", "edit", "copy",
            "with", "from", "the", "and", "festival", "pageant", "event", "flyer", "poster",
            "newsletter", "money", "cash", "currency", "dollar"
        )
        val blockedMediaTokens = setOf(
            "festival", "pageant", "flyer", "poster", "newsletter",
            "money", "cash", "dollar", "currency", "banknote", "coin", "piggy"
        )
        val presenterTokenSet = allTokens.toSet()
        val surnameTokens = allTokens.drop(1).filter { it.length >= 3 && it !in genericWords }
        val strongSurnameTokens = allTokens.drop(1).filter { it.length >= 5 && it !in genericWords }
        val showDistinctiveWords = ScheduleMatcher.normalizeTitle(showName)
            .split(" ")
            .filter { it.length >= 4 && it !in genericWords && it !in presenterTokenSet }
            .toSet()

        val searchQueries = buildList {
            add(cleanName)
            if (allTokens.size >= 3) {
                add("${allTokens[0]} ${allTokens.last()}")
                add("${allTokens[0]} ${allTokens[1]}")
            }
            strongSurnameTokens.forEach { add(it) }
        }.distinct()

        for (query in searchQueries) {
            val foundUrl = runCatching {
                val encoded = URLEncoder.encode(query, "UTF-8")
                val json = HtmlParsingUtils.getJsonString(httpClient, "${RadioEndpoints.WP_API_BASE}/media?search=$encoded&per_page=10")
                val arr = JSONArray(json)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val mime = obj.optString("mime_type", "").lowercase(Locale.ENGLISH)
                    if (!mime.startsWith("image/") || mime.contains("svg") || mime.contains("gif")) continue
                    val url = normalizeImageUrl(obj.optString("source_url", "")) ?: continue
                    if (isChromeImageUrl(url) || normalizeWpImageBase(url) in excludedBaseNames) continue

                    val title = obj.optJSONObject("title")?.optString("rendered", "").orEmpty()
                    val alt = obj.optString("alt_text", "")
                    val slug = obj.optString("slug", "")
                    val combinedMeta = "$title $alt $slug ${normalizeWpImageBase(url)}"
                    if (combinedMeta.contains("community broadcasting", ignoreCase = true) ||
                        combinedMeta.contains("cbf", ignoreCase = true)
                    ) {
                        continue
                    }
                    val haystack = ScheduleMatcher.normalizeTitle(combinedMeta)
                    val hayWords = haystack.split(" ").toSet()

                    if (hayWords.any { it in blockedMediaTokens }) continue

                    val matchesShowTitle = showDistinctiveWords.any { w -> w in hayWords || haystack.contains(w) }
                    val matchesSurname = surnameTokens.any { s -> s in hayWords || (s.length >= 5 && haystack.contains(s)) }
                    if (matchesShowTitle && !matchesSurname) continue

                    val matchedAll = allTokens.count { t -> t in hayWords || (t.length >= 4 && haystack.contains(t)) }
                    val isConfidentMatch = (matchesSurname && matchedAll >= 2) ||
                        (!matchesShowTitle && strongSurnameTokens.any { s -> s in hayWords })
                    if (isConfidentMatch) {
                        return@runCatching url
                    }
                }
                null
            }.getOrNull()
            if (foundUrl != null) return foundUrl
        }
        return null
    }

    private fun resolveShowPageUrl(
        program: ProgramCatalogItem,
        showsDirectoryUrls: Map<String, String>
    ): String? {
        program.url?.let { normalizePageUrl(it) }?.let { return it }

        val normName = ScheduleMatcher.normalizeTitle(program.name)
        showsDirectoryUrls[normName]?.let { return it }
        val compactName = normName.replace(" ", "")
        showsDirectoryUrls[compactName]?.let { return it }

        val strippedThe = normName.removePrefix("the ").trim()
        showsDirectoryUrls[strippedThe]?.let { return it }

        val coreName = stripShowStopWords(normName)
        if (coreName.isNotEmpty()) {
            showsDirectoryUrls[coreName]?.let { return it }
        }

        // Substring match
        if (strippedThe.length >= 5) {
            showsDirectoryUrls.entries.firstOrNull { entry ->
                entry.key.length >= 5 && (entry.key.contains(strippedThe) || strippedThe.contains(entry.key))
            }?.let { return it.value }
        }

        // Token-overlap match (e.g. "It's Now Time Australia" -> "its-now-time-in-australia")
        val targetTokens = coreName.split(" ").filter { it.length >= 3 }.toSet()
        if (targetTokens.size >= 2) {
            val best = showsDirectoryUrls.entries.maxByOrNull { entry ->
                val candTokens = stripShowStopWords(entry.key).split(" ").filter { it.length >= 3 }.toSet()
                if (candTokens.isEmpty()) 0 else targetTokens.intersect(candTokens).size
            }
            if (best != null) {
                val candTokens = stripShowStopWords(best.key).split(" ").filter { it.length >= 3 }.toSet()
                val overlap = targetTokens.intersect(candTokens).size
                if (overlap >= 2 && overlap * 4 >= targetTokens.size * 3) {
                    return best.value
                }
            }
        }

        if (normName.contains("sports round") || normName.contains("sports roundup")) {
            return "https://www.alive905.com.au/alive-905fm-shows/sunday-sports-roundup/"
        }
        val slug = normName.replace(" ", "-").trim('-')
        return if (slug.isNotBlank()) "https://www.alive905.com.au/alive-905fm-shows/$slug/" else null
    }

    /**
     * Fetches a show's webpage on alive905.com.au once, reconciles webpage presenters with
     * MetaRadio guide presenters (upgrading first-name-only entries to full names and adding
     * any missing co-hosts), and pairs each presenter with their left-side portrait & bio.
     */
    suspend fun fetchShowDetailsFromPage(
        program: ProgramCatalogItem,
        wpPresenters: Map<String, PresenterInfo> = emptyMap(),
        showsDirectoryUrls: Map<String, String> = emptyMap()
    ): ProgramCatalogItem = withContext(Dispatchers.IO) {
        var workingPresenters = program.presenters

        val resolvedPageUrl = resolveShowPageUrl(program, showsDirectoryUrls)
        val descriptionLooksTruncated = program.description.isBlank() ||
            program.description.length < 40 ||
            program.description.endsWith("...") ||
            program.description.endsWith("…")

        // Always fetch the webpage when presenters have single-token (first-name-only) names so we can
        // upgrade them to full names and discover any additional co-hosts listed on the show page.
        val hasShortOrIncompletePresenters = workingPresenters.isEmpty() ||
            workingPresenters.any {
                it.allPhotos.isEmpty() ||
                    it.bio.isBlank() ||
                    !it.name.trim().contains(" ")
            }

        val hasIncompleteData = hasShortOrIncompletePresenters ||
            program.imageUrl.isNullOrBlank() ||
            descriptionLooksTruncated ||
            program.omnyShowSlug.isNullOrBlank()

        if (resolvedPageUrl.isNullOrBlank()) {
            return@withContext program.copy(
                presenters = workingPresenters,
                detailsFetched = !hasIncompleteData
            )
        }

        if (!hasIncompleteData) {
            return@withContext program.copy(
                url = resolvedPageUrl,
                presenters = workingPresenters,
                detailsFetched = true
            )
        }

        var finalPageUrl = resolvedPageUrl
        var html = runCatchingCancellable { HtmlParsingUtils.getRawText(httpClient, finalPageUrl) }
            .getOrNull()
            ?.takeUnless(::isErrorOrChallengeHtml)
        if (html.isNullOrBlank()) {
            val normShowName = ScheduleMatcher.normalizeTitle(program.name)
            val altCandidates = buildList {
                if (normShowName.contains("sports round") || normShowName.contains("sports roundup")) {
                    add("https://www.alive905.com.au/alive-905fm-shows/sunday-sports-roundup/")
                }
                val compactSlug = normShowName.replace(" ", "")
                if (compactSlug.isNotBlank()) {
                    add("https://www.alive905.com.au/alive-905fm-shows/$compactSlug/")
                }
                val dashedSlug = normShowName.replace(" ", "-").trim('-')
                if (dashedSlug.isNotBlank()) {
                    add("https://www.alive905.com.au/alive-905fm-shows/$dashedSlug/")
                }
            }.distinct().filter { !it.equals(finalPageUrl, ignoreCase = true) }

            for (altUrl in altCandidates) {
                val altHtml = runCatchingCancellable { HtmlParsingUtils.getRawText(httpClient, altUrl) }
                    .getOrNull()
                    ?.takeUnless(::isErrorOrChallengeHtml)
                if (!altHtml.isNullOrBlank()) {
                    html = altHtml
                    finalPageUrl = altUrl
                    break
                }
            }
        }

        if (html.isNullOrBlank()) {
            return@withContext program.copy(
                presenters = workingPresenters,
                detailsFetched = false
            )
        }

        val extractedOmny = omnyApiClient.extractOmnyShowFromHtml(html)
        val resolvedOmnyProgramId = extractedOmny?.programId ?: program.omnyProgramId
        val resolvedOmnySlug = extractedOmny?.slug?.takeIf { it.isNotBlank() } ?: program.omnyShowSlug
        val resolvedOmnyUrl = extractedOmny?.publishedUrl?.takeIf { it.startsWith("http") } ?: program.omnyShowUrl

        val ogImage = extractMetaContent(html, "og:image")
            ?.let { normalizeImageUrl(it) }
            ?.takeIf { !isChromeImageUrl(it) }
        val ogDesc = extractMetaContent(html, "og:description")
            ?.let { decodeHtmlEntities(it).trim() }
            .orEmpty()

        val mainHtml = extractShowBodyHtml(html)
        val cbfNoticeOffset = findCbfGrantNoticeOffset(mainHtml)

        val normShowForCover = ScheduleMatcher.normalizeTitle(program.name)
        val showNamedAfterSoloPresenter = workingPresenters.size == 1 && run {
            val firstTok = ScheduleMatcher.normalizeTitle(workingPresenters[0].name)
                .split(" ")
                .firstOrNull { it.length >= 4 }
            firstTok != null && normShowForCover.split(" ").contains(firstTok)
        }

        val coverBaseNames = mutableSetOf<String>()
        program.imageUrl?.let { coverBaseNames.add(normalizeWpImageBase(it)) }
        if (workingPresenters.size > 1 || showNamedAfterSoloPresenter) {
            ogImage?.let { coverBaseNames.add(normalizeWpImageBase(it)) }
        }

        val allBodyImages = extractAllImagesWithPositions(mainHtml)
            .filter { img ->
                !isChromeImageUrl(img.url) &&
                    !isCbfOrBannerImage(img) &&
                    (cbfNoticeOffset < 0 || kotlin.math.abs(img.offset - cbfNoticeOffset) > 450)
            }
        val nonCoverImages = allBodyImages
            .filter { img -> normalizeWpImageBase(img.url) !in coverBaseNames }

        // 1. Discover ALL presenters present on the show webpage by combining BOTH
        //    Pass 0 [Left Photo | Right Name+Bio] rows AND heading+bio presenter blocks so
        //    partially-matched rows never hide co-hosts (e.g. Sunday Sports Roundup's 5 hosts).
        val leftRightRows = extractLeftPhotoRightBioRows(mainHtml, program.name, cbfNoticeOffset)
        val headingMatches = extractCandidateHeadings(mainHtml)

        val fromLeftRightRows = leftRightRows.map { row ->
            val base = PresenterInfo(
                id = ScheduleMatcher.normalizeTitle(row.nameText),
                name = row.nameText,
                bio = row.bioText,
                photoUrl = row.photoUrl,
                photos = listOf(row.photoUrl)
            )
            val wpMatch = findPresenterMatch(row.nameText, wpPresenters)
            if (wpMatch != null) mergeSinglePresenter(base, wpMatch) else base
        }
        val fromHeadings = extractPresentersFromHeadings(
            mainHtml = mainHtml,
            headings = headingMatches,
            contentImages = nonCoverImages,
            showName = program.name,
            wpPresenters = wpPresenters
        )
        val combinedWebPresenters = deduplicatePresenterProfiles(fromLeftRightRows + fromHeadings)
        val webpagePresenters: List<PresenterInfo> = combinedWebPresenters.ifEmpty {
            extractPresenterNamesFromShowText(mainHtml, program.name).map { pName ->
                val base = PresenterInfo(id = ScheduleMatcher.normalizeTitle(pName), name = pName)
                val wpMatch = findPresenterMatch(pName, wpPresenters)
                if (wpMatch != null) mergeSinglePresenter(base, wpMatch) else base
            }
        }

        // 2. Reconcile MetaRadio guide presenters with webpage presenters:
        //    - Upgrades first-name-only / partial guide names to full webpage names (e.g. "Peter" -> "Peter Gangemi")
        //    - Appends any missing webpage co-presenters (e.g. "Steve Cahill" on Positive Energy Show)
        workingPresenters = reconcileGuideAndWebpagePresenters(
            guidePresenters = workingPresenters,
            webpagePresenters = webpagePresenters
        ).map { presenter ->
            if (presenter.allPhotos.isEmpty() || presenter.bio.isBlank()) {
                val wpMatch = findPresenterMatch(presenter.name, wpPresenters)
                if (wpMatch != null) mergeSinglePresenter(presenter, wpMatch) else presenter
            } else {
                presenter
            }
        }

        val assignedPhotoBases = mutableSetOf<String>()
        val assignedImageOffsets = mutableSetOf<Int>()
        workingPresenters.forEach { p ->
            p.allPhotos.forEach { assignedPhotoBases.add(normalizeWpImageBase(it)) }
        }

        val matchedPhotoByPresenter = mutableMapOf<Int, MutableList<String>>()
        val matchedBioByPresenter = mutableMapOf<Int, String>()
        val usedRowIndices = mutableSetOf<Int>()
        val allPresenterNames = workingPresenters.map { it.name }

        // Pass 0 match: Pair each presenter with their explicit [Left Photo | Right Name & Bio] DOM row.
        // IMPORTANT: Always accept `row.photoUrl` even if another presenter on the same show shares
        // the exact same image URL (e.g. shared duo/team portrait or reused studio photo).
        workingPresenters.forEachIndexed { pIdx, presenter ->
            val photos = mutableListOf<String>()
            photos.addAll(presenter.allPhotos)
            var bio = presenter.bio

            val rowIdx = findBestRowIndexForPresenter(
                presenterName = presenter.name,
                rows = leftRightRows,
                usedIndices = usedRowIndices,
                allPresenterNames = allPresenterNames
            )
            if (rowIdx >= 0) {
                usedRowIndices.add(rowIdx)
                val row = leftRightRows[rowIdx]
                if (photos.isEmpty()) {
                    photos.add(row.photoUrl)
                    assignedPhotoBases.add(normalizeWpImageBase(row.photoUrl))
                    // Mark the DOM image inside this row as consumed so Pass 2B won't double-count it
                    allBodyImages
                        .firstOrNull { img ->
                            img.offset in row.rowStartOffset..row.rowEndOffset &&
                                normalizeWpImageBase(img.url) == normalizeWpImageBase(row.photoUrl)
                        }
                        ?.let { assignedImageOffsets.add(it.offset) }
                }
                if (bio.isBlank() && row.bioText.isNotBlank()) {
                    bio = row.bioText
                }
            }

            matchedPhotoByPresenter[pIdx] = photos
            matchedBioByPresenter[pIdx] = bio
        }

        // Map each presenter to their exact heading (or bio-adjacent name anchor) in DOM order
        val usedHeadingIndices = mutableSetOf<Int>()
        val presenterAnchors = workingPresenters.mapIndexed { pIdx, presenter ->
            val hIdx = findBestHeadingIndexForPresenter(
                presenterName = presenter.name,
                headings = headingMatches,
                usedIndices = usedHeadingIndices,
                allPresenterNames = allPresenterNames
            )
            if (hIdx >= 0) {
                usedHeadingIndices.add(hIdx)
                PresenterAnchor(
                    presenterIndex = pIdx,
                    presenter = presenter,
                    headingIndex = hIdx,
                    heading = headingMatches[hIdx]
                )
            } else {
                val textAnchor = findFallbackNameAnchorInHtml(mainHtml, presenter.name, allBodyImages)
                PresenterAnchor(
                    presenterIndex = pIdx,
                    presenter = presenter,
                    headingIndex = -1,
                    heading = textAnchor
                )
            }
        }

        val anchoredInDomOrder = presenterAnchors
            .mapNotNull { anchor -> anchor.heading?.let { anchor to it } }
            .sortedBy { it.second.startOffset }

        // Pass 1: High-confidence filename / alt-text match per presenter
        // Prefer an unassigned image first; fall back to allowing a shared duo/team photo whose
        // filename or alt text matches this presenter's name too.
        for ((presenterIndex, presenter) in presenterAnchors) {
            val photos = matchedPhotoByPresenter.getOrPut(presenterIndex) { mutableListOf() }
            if (photos.isEmpty()) {
                val exactImg = findExactNamedImageForPresenter(
                    presenterName = presenter.name,
                    images = allBodyImages,
                    usedBases = assignedPhotoBases
                ) ?: findExactNamedImageForPresenter(
                    presenterName = presenter.name,
                    images = allBodyImages,
                    usedBases = emptySet()
                )
                if (exactImg != null) {
                    photos.add(exactImg.url)
                    assignedPhotoBases.add(normalizeWpImageBase(exactImg.url))
                    assignedImageOffsets.add(exactImg.offset)
                }
            }
        }

        // Pass 2A (Strictly Left-of-Name Rule): Each presenter's photo sits on the left side of their
        // name & bio, so in DOM order it appears strictly between the previous presenter's heading (`prevEnd`)
        // and the current presenter's heading (`curr.startOffset`).
        // Tracks consumed DOM positions (`assignedImageOffsets`) rather than blocking shared URLs, so
        // if Presenter 2's card renders the same image URL as Presenter 1, Presenter 2 still gets it!
        for (i in anchoredInDomOrder.indices) {
            val anchor = anchoredInDomOrder[i].first
            val curr = anchoredInDomOrder[i].second
            val pIdx = anchor.presenterIndex
            val prevEnd = if (i > 0) anchoredInDomOrder[i - 1].second.endOffset else 0
            val nextStart = if (i < anchoredInDomOrder.lastIndex) {
                anchoredInDomOrder[i + 1].second.startOffset
            } else {
                mainHtml.length
            }

            val safeStart = maxOf(prevEnd, curr.startOffset - 4_500).coerceIn(0, mainHtml.length)
            val safeEnd = curr.startOffset.coerceIn(safeStart, mainHtml.length)

            val photos = matchedPhotoByPresenter.getOrPut(pIdx) { mutableListOf() }
            if (photos.isEmpty() && safeEnd > safeStart) {
                // 1. Prefer a distinct unused non-cover image immediately preceding this presenter
                val precedingDistinctNonCover = nonCoverImages
                    .filter { img ->
                        img.offset in safeStart until safeEnd &&
                            img.offset !in assignedImageOffsets &&
                            normalizeWpImageBase(img.url) !in assignedPhotoBases
                    }
                    .maxByOrNull { it.offset }

                // 2. Allow a separate DOM <img> immediately preceding this presenter even if it shares the same URL as an earlier host
                val precedingSharedNonCover = precedingDistinctNonCover ?: nonCoverImages
                    .filter { img ->
                        img.offset in safeStart until safeEnd &&
                            img.offset !in assignedImageOffsets
                    }
                    .maxByOrNull { it.offset }

                // 3. Allow a separate DOM <img> immediately preceding this presenter even if it also matches the show cover/group photo
                //    (except when a solo show is named after its host, e.g. "Conversando con Luisa", whose banner is show art)
                val precedingAny = precedingSharedNonCover ?: if (!showNamedAfterSoloPresenter) {
                    allBodyImages
                        .filter { img ->
                            img.offset in maxOf(safeStart, safeEnd - 3_500) until safeEnd &&
                                img.offset !in assignedImageOffsets
                        }
                        .maxByOrNull { it.offset }
                } else {
                    null
                }

                if (precedingAny != null) {
                    photos.add(precedingAny.url)
                    assignedPhotoBases.add(normalizeWpImageBase(precedingAny.url))
                    assignedImageOffsets.add(precedingAny.offset)
                }
            }

            if (matchedBioByPresenter[pIdx].isNullOrBlank()) {
                val bioSliceStart = curr.endOffset.coerceIn(0, mainHtml.length)
                val bioSliceEnd = minOf(nextStart, curr.endOffset + 2500).coerceIn(bioSliceStart, mainHtml.length)
                if (bioSliceEnd > bioSliceStart) {
                    val afterHeading = mainHtml.substring(bioSliceStart, bioSliceEnd)
                    val bio = extractFirstParagraphBio(afterHeading, anchor.presenter.name)
                    if (bio.isNotBlank()) {
                        matchedBioByPresenter[pIdx] = bio
                    }
                }
            }
        }

        // Pass 2C (Safe Reverse-DOM Fallback): Only if a presenter STILL has no photo after Pass 0, 1, and 2A
        // (e.g. CSS row-reverse placed their photo right after their bio), inspect strictly within their own
        // card before the next presenter—and ONLY if they are the last presenter or the next presenter already has a photo.
        for (i in anchoredInDomOrder.indices) {
            val anchor = anchoredInDomOrder[i].first
            val curr = anchoredInDomOrder[i].second
            val pIdx = anchor.presenterIndex
            val photos = matchedPhotoByPresenter.getOrPut(pIdx) { mutableListOf() }
            if (photos.isNotEmpty()) continue

            val nextAlreadyHasPhoto = i >= anchoredInDomOrder.lastIndex ||
                matchedPhotoByPresenter[anchoredInDomOrder[i + 1].first.presenterIndex].orEmpty().isNotEmpty()
            if (!nextAlreadyHasPhoto) continue

            val nextStart = if (i < anchoredInDomOrder.lastIndex) {
                anchoredInDomOrder[i + 1].second.startOffset
            } else {
                mainHtml.length
            }
            val forwardStart = curr.endOffset.coerceIn(0, mainHtml.length)
            val forwardEnd = minOf(nextStart, curr.endOffset + 3500).coerceIn(forwardStart, mainHtml.length)
            val afterImg = nonCoverImages
                .filter { img ->
                    img.offset in forwardStart until forwardEnd &&
                        img.offset !in assignedImageOffsets
                }
                .minByOrNull { it.offset }
                ?: allBodyImages
                    .filter { img ->
                        img.offset in forwardStart until forwardEnd &&
                            img.offset !in assignedImageOffsets
                    }
                    .minByOrNull { it.offset }
            if (afterImg != null) {
                photos.add(afterImg.url)
                assignedPhotoBases.add(normalizeWpImageBase(afterImg.url))
                assignedImageOffsets.add(afterImg.offset)
            }
        }

        // Pass 2B (Side-by-Side Photo Header Rule): On some multi-presenter show pages
        // (e.g. [Photo 1 | Photo 2] in a top row above [Name 1 | Name 2] in a bottom row),
        // multiple photos precede the first presenter heading. Pair remaining unconsumed DOM images
        // left-to-right even when multiple columns share the same image URL!
        if (anchoredInDomOrder.size >= 2 &&
            anchoredInDomOrder.any { matchedPhotoByPresenter[it.first.presenterIndex].isNullOrEmpty() }
        ) {
            val firstHeadingStart = anchoredInDomOrder.first().second.startOffset
            val multiPrecedingImgs = allBodyImages
                .filter { img ->
                    img.offset in maxOf(0, firstHeadingStart - 5500) until firstHeadingStart &&
                        img.offset !in assignedImageOffsets
                }

            val missingAnchors = anchoredInDomOrder.map { it.first }.filter {
                matchedPhotoByPresenter[it.presenterIndex].isNullOrEmpty()
            }
            if (multiPrecedingImgs.size >= missingAnchors.size) {
                missingAnchors.forEachIndexed { idx, anchor ->
                    val chosen = multiPrecedingImgs[idx]
                    matchedPhotoByPresenter.getOrPut(anchor.presenterIndex) { mutableListOf() }.add(chosen.url)
                    assignedPhotoBases.add(normalizeWpImageBase(chosen.url))
                    assignedImageOffsets.add(chosen.offset)
                }
            }
        }

        // Pass 3: Single-presenter clean fallback (also allows reusing show cover if it's a solo portrait)
        if (workingPresenters.size == 1 && matchedPhotoByPresenter[0].isNullOrEmpty()) {
            val distinctCandidates = nonCoverImages
                .filter { it.offset !in assignedImageOffsets }
                .distinctBy { normalizeWpImageBase(it.url) }
            val soloAnchorOffset = presenterAnchors.firstOrNull()?.heading?.startOffset
            val bestSoloImg = if (soloAnchorOffset != null) {
                distinctCandidates.filter { it.offset < soloAnchorOffset }.maxByOrNull { it.offset }
                    ?: distinctCandidates.minByOrNull { kotlin.math.abs(it.offset - soloAnchorOffset) }
            } else {
                distinctCandidates.firstOrNull()
            }
            if (bestSoloImg != null) {
                matchedPhotoByPresenter[0] = mutableListOf(bestSoloImg.url)
                assignedPhotoBases.add(normalizeWpImageBase(bestSoloImg.url))
                assignedImageOffsets.add(bestSoloImg.offset)
            } else if (!showNamedAfterSoloPresenter) {
                val soloCoverFallback = allBodyImages
                    .firstOrNull { it.offset !in assignedImageOffsets }
                    ?.url
                    ?: program.imageUrl?.takeIf { !isChromeImageUrl(it) }
                if (!soloCoverFallback.isNullOrBlank()) {
                    matchedPhotoByPresenter[0] = mutableListOf(soloCoverFallback)
                    assignedPhotoBases.add(normalizeWpImageBase(soloCoverFallback))
                }
            }
        }

        // Pass 4: WordPress Media Library search fallback for any presenter STILL missing a portrait
        // (Does NOT exclude `assignedPhotoBases` so shared duo/group portraits in the Media Library match all co-hosts)
        for (idx in workingPresenters.indices) {
            val photos = matchedPhotoByPresenter.getOrPut(idx) { mutableListOf() }
            if (photos.isEmpty()) {
                val mediaUrl = searchWpMediaForPresenter(
                    presenterName = workingPresenters[idx].name,
                    excludedBaseNames = coverBaseNames,
                    showName = program.name
                )
                if (mediaUrl != null) {
                    photos.add(mediaUrl)
                    assignedPhotoBases.add(normalizeWpImageBase(mediaUrl))
                }
            }
        }

        val finalPresenters = deduplicatePresenterProfiles(
            workingPresenters.mapIndexed { idx, presenter ->
                val dedupedPhotos = matchedPhotoByPresenter[idx]
                    .orEmpty()
                    .map { it.trim() }
                    .filter { it.startsWith("http") && !isChromeImageUrl(it) }
                    .distinctBy { normalizeWpImageBase(it) }
                presenter.copy(
                    bio = matchedBioByPresenter[idx].orEmpty().ifBlank { presenter.bio },
                    photoUrl = dedupedPhotos.firstOrNull(),
                    photos = dedupedPhotos
                )
            }
        )

        val metaDesc = extractMetaContent(html, "description")
            ?.let { decodeHtmlEntities(it).trim() }
            .orEmpty()

        val firstPresenterOffset = listOfNotNull(
            anchoredInDomOrder.firstOrNull()?.second?.startOffset,
            leftRightRows.firstOrNull()?.rowStartOffset
        ).minOrNull() ?: mainHtml.length

        val pageShowDescription = extractShowDescriptionFromHtml(
            mainHtml = mainHtml,
            beforeOffset = firstPresenterOffset,
            showName = program.name,
            presenterNames = finalPresenters.map { it.name }
        )

        val fallbackMetaDesc = listOf(ogDesc, metaDesc)
            .map { it.trim() }
            .firstOrNull { candidate ->
                candidate.length >= 20 &&
                    !candidate.equals(program.name, ignoreCase = true) &&
                    !candidate.contains("Your Sound, Your Community", ignoreCase = true)
            }
            .orEmpty()

        val bestDescription = chooseBestShowDescription(
            existing = program.description,
            pageBody = pageShowDescription,
            metaFallback = fallbackMetaDesc
        )

        program.copy(
            url = finalPageUrl,
            imageUrl = program.imageUrl ?: ogImage,
            description = bestDescription,
            presenters = finalPresenters,
            omnyProgramId = resolvedOmnyProgramId,
            omnyShowSlug = resolvedOmnySlug,
            omnyShowUrl = resolvedOmnyUrl,
            detailsFetched = true
        )
    }

    /**
     * Merges MetaRadio guide presenters with webpage presenters:
     * - Upgrades first-name-only or partial guide entries to the full canonical webpage name
     *   (e.g. "Peter" -> "Peter Gangemi", "Andsley" -> "Andsley Dennis", "Luisa Caroca" -> "Luisa Caroca Lucero")
     * - Preserves guide order for matched presenters and appends any extra co-hosts discovered on the webpage
     *   (e.g. "Steve Cahill" on Positive Energy Show, "Adam Staples" on Sunday Sports Roundup).
     */
    /**
     * Merges MetaRadio guide presenters with webpage presenters:
     * - Upgrades first-name-only or partial guide entries to the full canonical webpage name
     *   (e.g. "Peter" -> "Peter Gangemi", "Andsley" -> "Andsley Dennis", "Luisa Caroca" -> "Luisa Caroca Lucero")
     *   and ensures NO duplicate first-name-only entry survives alongside its full name.
     * - Appends any extra co-hosts discovered on the webpage (e.g. "Steve Cahill" on Positive Energy Show).
     */
    private fun reconcileGuideAndWebpagePresenters(
        guidePresenters: List<PresenterInfo>,
        webpagePresenters: List<PresenterInfo>
    ): List<PresenterInfo> {
        if (guidePresenters.isEmpty()) return deduplicatePresenterProfiles(webpagePresenters)
        if (webpagePresenters.isEmpty()) return deduplicatePresenterProfiles(guidePresenters)

        // Filter out any jumbled guide presenter entry that actually packs 2+ webpage presenters into one string
        // (e.g. "Rod Staples Mike Allen Kirsten Groll Phil Lane" without commas) so individual webpage cards win!
        val cleanGuidePresenters = guidePresenters.filter { gp ->
            val gpNorm = ScheduleMatcher.normalizeTitle(gp.name)
            val gpTokens = gpNorm.split(" ").filter { it.length >= 2 }
            if (gpTokens.size >= 4 && webpagePresenters.size >= 2) {
                val containedWebCount = webpagePresenters.count { wp ->
                    val wpTokens = ScheduleMatcher.normalizeTitle(wp.name).split(" ").filter { it.length >= 2 }
                    wpTokens.isNotEmpty() && (
                        wpTokens.all { it in gpTokens } ||
                            (wpTokens.size >= 2 && wpTokens.last() in gpTokens && wpTokens.first().take(3) in gpTokens.map { it.take(3) })
                        )
                }
                containedWebCount < 2
            } else {
                true
            }
        }
        if (cleanGuidePresenters.isEmpty()) return deduplicatePresenterProfiles(webpagePresenters)

        val allNames = (cleanGuidePresenters.map { it.name } + webpagePresenters.map { it.name }).distinct()
        val matchedWebIndices = mutableSetOf<Int>()

        val upgradedGuide = cleanGuidePresenters.map { gp ->
            var bestWebIdx = -1
            var bestScore = 0
            webpagePresenters.forEachIndexed { wIdx, wp ->
                if (wIdx in matchedWebIndices) return@forEachIndexed
                val score = scorePresenterNameMatch(gp.name, wp.name, allNames)
                if (score > bestScore && score >= 60) {
                    bestScore = score
                    bestWebIdx = wIdx
                }
            }
            if (bestWebIdx >= 0) {
                matchedWebIndices.add(bestWebIdx)
                mergeSinglePresenter(gp, webpagePresenters[bestWebIdx], preferIncomingName = true, preferIncomingPhotos = true)
            } else {
                gp
            }
        }

        val additionalWeb = webpagePresenters.filterIndexed { idx, _ -> idx !in matchedWebIndices }
        return deduplicatePresenterProfiles(upgradedGuide + additionalWeb)
    }

    /**
     * Collapses any duplicate or single-word first-name-only presenter entries when a fuller
     * multi-word name for the same person exists in [presenters] (e.g. "Peter" + "Peter Gangemi",
     * or "Brad" + "Brad Perera"), preserving all photos and bios.
     */
    private fun deduplicatePresenterProfiles(presenters: List<PresenterInfo>): List<PresenterInfo> {
        if (presenters.size <= 1) return presenters
        val allNames = presenters.map { it.name }
        val result = mutableListOf<PresenterInfo>()

        for (candidate in presenters) {
            val cClean = candidate.name.trim()
            if (cClean.isBlank()) continue
            val cTokens = ScheduleMatcher.normalizeTitle(cClean).split(" ").filter { it.isNotEmpty() }
            if (cTokens.isEmpty()) continue

            val matchIdx = result.indexOfFirst { existing ->
                val eClean = existing.name.trim()
                val eTokens = ScheduleMatcher.normalizeTitle(eClean).split(" ").filter { it.isNotEmpty() }
                if (eTokens.isEmpty()) return@indexOfFirst false

                // 1. Direct normalized equality or high-confidence name match
                if (ScheduleMatcher.normalizeTitle(eClean) == ScheduleMatcher.normalizeTitle(cClean) ||
                    scorePresenterNameMatch(eClean, cClean, allNames) >= 75
                ) {
                    return@indexOfFirst true
                }

                // 2. Single-token name (e.g. "Peter" or "Kiara") matching the first token of a multi-word
                //    name ("Peter Gangemi" or "Kiara ...") on the same show when no other presenter shares that first name
                val eSingle = eTokens.size == 1 && cTokens.size >= 2 && eTokens[0] == cTokens[0]
                val cSingle = cTokens.size == 1 && eTokens.size >= 2 && cTokens[0] == eTokens[0]
                (eSingle || cSingle) && allNames.count { n ->
                    ScheduleMatcher.normalizeTitle(n).split(" ").firstOrNull() == cTokens[0]
                } <= 1
            }

            if (matchIdx < 0) {
                result.add(candidate)
            } else {
                result[matchIdx] = mergeSinglePresenter(
                    base = result[matchIdx],
                    incoming = candidate,
                    preferIncomingName = true
                )
            }
        }
        return result
    }

    private fun findCbfGrantNoticeOffset(html: String): Int {
        val markers = listOf(
            "Community Broadcasting Foundation",
            "cfb.org.au",
            "cbf.org.au"
        )
        for (marker in markers) {
            val idx = html.indexOf(marker, ignoreCase = true)
            if (idx >= 0) return idx
        }
        return -1
    }

    private fun isCbfOrBannerImage(img: HtmlImageMatch): Boolean {
        val combined = "${img.alt} ${img.url}".lowercase(Locale.ENGLISH)
        return combined.contains("community broadcasting") ||
            combined.contains("community-broadcasting") ||
            combined.contains("community_broadcasting") ||
            combined.contains("cfb.org") ||
            combined.contains("cbf.org") ||
            Regex("\\bcbf\\b").containsMatchIn(ScheduleMatcher.normalizeTitle(combined))
    }

    private data class PresenterAnchor(
        val presenterIndex: Int,
        val presenter: PresenterInfo,
        val headingIndex: Int,
        val heading: HtmlHeadingMatch?
    )

    private data class LeftRightPresenterRow(
        val photoUrl: String,
        val nameText: String,
        val bioText: String,
        val rowStartOffset: Int,
        val rowEndOffset: Int
    )

    private data class HtmlBlockSlice(
        val tagName: String,
        val openTag: String,
        val innerHtml: String,
        val startOffset: Int,
        val endOffset: Int
    )

    private fun extractLeftPhotoRightBioRows(
        html: String,
        showName: String,
        cbfNoticeOffset: Int = -1
    ): List<LeftRightPresenterRow> {
        val normShow = ScheduleMatcher.normalizeTitle(showName)
        val rowCandidateRegex = Regex(
            "(?is)<(div|section|article|tr|li)\\b[^>]*(?:class=[\"'][^\"']*(?:wp-block-media-text|wp-block-columns|wp-block-group|elementor-inner-section|elementor-row|elementor-image-box-wrapper|e-con|et_pb_row|kt-row-layout|brxe-|vc_row|gb-grid-wrapper|presenter|team|host|bio|profile|member|speaker|card|media|row|grid|flex)[^\"']*[\"']|(?<=<tr)\\b)[^>]*>"
        )
        val seenKeys = mutableSetOf<String>()
        val results = mutableListOf<LeftRightPresenterRow>()

        for (m in rowCandidateRegex.findAll(html)) {
            val tagName = m.groupValues[1].lowercase(Locale.ENGLISH)
            val block = extractBalancedTagAt(html, tagName, m.range.first) ?: continue
            if (block.innerHtml.length > 35_000) continue
            if (block.innerHtml.contains("Community Broadcasting Foundation", ignoreCase = true)) continue

            var cols = extractDirectChildBlocks(block.innerHtml).filter { child ->
                val txt = child.innerHtml.replace(Regex("<[^>]*>"), "").trim()
                txt.isNotEmpty() || child.innerHtml.contains("<img", ignoreCase = true) ||
                    child.innerHtml.contains("background-image", ignoreCase = true)
            }
            var unwrapDepth = 0
            while (cols.size == 1 && unwrapDepth < 4) {
                val nested = extractDirectChildBlocks(cols[0].innerHtml).filter { child ->
                    val txt = child.innerHtml.replace(Regex("<[^>]*>"), "").trim()
                    txt.isNotEmpty() || child.innerHtml.contains("<img", ignoreCase = true) ||
                        child.innerHtml.contains("background-image", ignoreCase = true)
                }
                if (nested.isEmpty()) break
                cols = nested
                unwrapDepth++
            }
            if (cols.size !in 2..3) continue

            val leftCol = cols[0]
            val rightCol = if (cols.size == 2) {
                cols[1]
            } else {
                // If there is a 3rd column (e.g. spacer or social links), pick whichever sibling has the heading/bio
                cols.drop(1).firstOrNull {
                    extractCandidateHeadings(it.innerHtml).isNotEmpty() ||
                        it.innerHtml.contains("<p", ignoreCase = true)
                } ?: cols[1]
            }

            val leftImages = extractAllImagesWithPositions(leftCol.innerHtml)
                .filter { img ->
                    !isChromeImageUrl(img.url) &&
                        !isCbfOrBannerImage(img) &&
                        (cbfNoticeOffset < 0 || kotlin.math.abs(block.startOffset + leftCol.startOffset + img.offset - cbfNoticeOffset) > 450)
                }
            if (leftImages.isEmpty()) continue

            val leftPlainText = decodeHtmlEntities(leftCol.innerHtml.replace(Regex("<[^>]*>"), " "))
                .replace(Regex("\\s+"), " ")
                .trim()
            if (leftPlainText.length > 140) continue

            val rightHeading = extractCandidateHeadings(rightCol.innerHtml).firstOrNull()?.text
                ?: Regex("(?is)<(strong|b)\\b[^>]*>(.*?)</\\1>").find(rightCol.innerHtml)
                    ?.groupValues?.getOrNull(2)
                    ?.let { decodeHtmlEntities(it.replace(Regex("<[^>]*>"), " ")).replace(Regex("\\s+"), " ").trim() }
                    ?.takeIf { it.length in 2..65 }
                ?: continue

            val normName = ScheduleMatcher.normalizeTitle(rightHeading)
            if (normName.isEmpty() || normName == normShow || rightHeading.any { it.isDigit() }) continue

            val rightBio = extractFirstParagraphBio(rightCol.innerHtml, rightHeading)
            val rightPlainText = decodeHtmlEntities(rightCol.innerHtml.replace(Regex("<[^>]*>"), " "))
                .replace(Regex("\\s+"), " ")
                .trim()
            if (rightBio.isBlank() && rightPlainText.length < rightHeading.length + 12) continue

            val photoUrl = leftImages.first().url
            val dedupeKey = "$normName|${normalizeWpImageBase(photoUrl)}"
            if (seenKeys.add(dedupeKey)) {
                results.add(
                    LeftRightPresenterRow(
                        photoUrl = photoUrl,
                        nameText = rightHeading,
                        bioText = rightBio,
                        rowStartOffset = block.startOffset,
                        rowEndOffset = block.endOffset
                    )
                )
            }
        }
        // If both an outer container and an inner presenter card matched the same presenter,
        // keep the innermost (smallest) card so an outer wrapper never shadows the presenter row.
        val bestByPresenter = linkedMapOf<String, LeftRightPresenterRow>()
        for (row in results) {
            val key = ScheduleMatcher.normalizeTitle(row.nameText)
            val prev = bestByPresenter[key]
            if (prev == null || (row.rowEndOffset - row.rowStartOffset) < (prev.rowEndOffset - prev.rowStartOffset)) {
                bestByPresenter[key] = row
            }
        }
        return bestByPresenter.values.sortedBy { it.rowStartOffset }
    }

    private fun extractBalancedTagAt(html: String, tagName: String, startOffset: Int): HtmlBlockSlice? {
        val openEnd = html.indexOf('>', startOffset)
        if (openEnd < 0) return null
        val openTag = html.substring(startOffset, openEnd + 1)
        if (openTag.endsWith("/>")) {
            return HtmlBlockSlice(tagName, openTag, "", startOffset, openEnd + 1)
        }
        val tagRegex = Regex("(?is)<(/?)$tagName\\b[^>]*>")
        var depth = 1
        val cursor = openEnd + 1
        for (m in tagRegex.findAll(html, cursor)) {
            val isClosing = m.groupValues[1] == "/"
            val selfClosing = !isClosing && m.value.endsWith("/>")
            if (isClosing) {
                depth--
                if (depth == 0) {
                    val inner = html.substring(openEnd + 1, m.range.first)
                    return HtmlBlockSlice(tagName, openTag, inner, startOffset, m.range.last + 1)
                }
            } else if (!selfClosing) {
                depth++
            }
        }
        return null
    }

    private fun extractDirectChildBlocks(containerHtml: String): List<HtmlBlockSlice> {
        val blocks = mutableListOf<HtmlBlockSlice>()
        val openRegex = Regex("(?is)<(div|figure|section|article|td|th|aside|span)\\b[^>]*>")
        var pos = 0
        while (pos < containerHtml.length) {
            val m = openRegex.find(containerHtml, pos) ?: break
            val tagName = m.groupValues[1].lowercase(Locale.ENGLISH)
            val slice = extractBalancedTagAt(containerHtml, tagName, m.range.first)
            if (slice != null) {
                blocks.add(slice)
                pos = slice.endOffset
            } else {
                pos = m.range.last + 1
            }
        }
        return blocks
    }

    private fun findBestRowIndexForPresenter(
        presenterName: String,
        rows: List<LeftRightPresenterRow>,
        usedIndices: Set<Int>,
        allPresenterNames: List<String>
    ): Int {
        if (rows.isEmpty()) return -1
        var bestIdx = -1
        var bestScore = 0
        rows.forEachIndexed { idx, row ->
            if (idx in usedIndices) return@forEachIndexed
            val score = scorePresenterNameMatch(presenterName, row.nameText, allPresenterNames)
            if (score > bestScore && score >= 60) {
                bestScore = score
                bestIdx = idx
            }
        }
        return bestIdx
    }

    private fun scorePresenterNameMatch(
        presenterName: String,
        candidateText: String,
        allPresenterNames: List<String>
    ): Int {
        val aliases = buildList {
            val strippedParen = presenterName.replace(Regex("\\([^)]*\\)"), " ").trim()
            if (strippedParen.isNotBlank()) add(strippedParen)
            Regex("\\(([^)]+)\\)").findAll(presenterName).forEach { m ->
                val inside = m.groupValues[1].trim()
                if (inside.length >= 2) add(inside)
            }
            if (presenterName.contains("–") || presenterName.contains(" - ")) {
                presenterName.split(Regex("\\s*[–—-]\\s*")).forEach { part ->
                    if (part.trim().length >= 2) add(part.trim())
                }
            }
        }.map { ScheduleMatcher.normalizeTitle(it) }.filter { it.isNotEmpty() }.distinct()

        val normCand = ScheduleMatcher.normalizeTitle(candidateText)
        if (normCand.isEmpty() || aliases.isEmpty()) return 0
        val candTokens = normCand.split(" ").filter { it.length >= 2 }
        if (candTokens.isEmpty() || candTokens.size > 6) return 0

        var bestScore = 0
        for (normPresenter in aliases) {
            if (normCand == normPresenter) return 120
            val pTokens = normPresenter.split(" ").filter { it.length >= 2 }
            if (pTokens.isEmpty()) continue

            var score = 0
            val pSet = pTokens.toSet()
            val cSet = candTokens.toSet()
            if (kotlin.math.abs(pTokens.size - candTokens.size) <= 2 &&
                (pSet.all { it in cSet } || cSet.all { it in pSet })
            ) {
                val firstShared = pTokens.size == 1 && allPresenterNames.count {
                    ScheduleMatcher.normalizeTitle(it).split(" ").firstOrNull() == pTokens[0]
                } > 1
                if (!firstShared) {
                    score = maxOf(score, 85)
                }
            }

            if (pTokens.size >= 2 && candTokens.size >= 2) {
                val pFirst = pTokens.first()
                val pLast = pTokens.last()
                val cFirst = candTokens.first()
                val cLast = candTokens.last()
                if (pLast == cLast && pLast.length >= 3) {
                    val surnameShared = allPresenterNames.count {
                        ScheduleMatcher.normalizeTitle(it).split(" ").lastOrNull() == pLast
                    } > 1
                    var s = 0
                    if (!surnameShared) s += 65 else if (firstNamesClose(pFirst, cFirst)) s += 75
                    if (firstNamesClose(pFirst, cFirst)) s += 30
                    score = maxOf(score, s)
                }
            } else if (pTokens.size == 1 && candTokens.isNotEmpty()) {
                if (firstNamesClose(pTokens[0], candTokens.first())) {
                    val firstShared = allPresenterNames.count {
                        ScheduleMatcher.normalizeTitle(it).split(" ").firstOrNull() == pTokens[0]
                    } > 1
                    if (!firstShared) score = maxOf(score, 75)
                }
            }
            if (score > bestScore) bestScore = score
        }
        return bestScore
    }


    private fun extractShowBodyHtml(html: String): String {
        var cleaned = html
            .replace(Regex("(?is)</?noscript[^>]*>"), " ")
            .replace(Regex("(?is)<script[^>]*>.*?</script>"), " ")
            .replace(Regex("(?is)<style[^>]*>.*?</style>"), " ")
            .replace(Regex("(?is)<svg[^>]*>.*?</svg>"), " ")
            .replace(Regex("(?is)<nav[^>]*>.*?</nav>"), " ")
            .replace(Regex("(?is)<footer[^>]*>.*?</footer>"), " ")
            .replace(Regex("(?is)<aside[^>]*>.*?</aside>"), " ")

        val mainMatch = Regex("(?is)<main[^>]*>(.*?)</main>").find(cleaned)
        cleaned = if (mainMatch != null) {
            mainMatch.groupValues[1]
        } else {
            cleaned.replaceFirst(Regex("(?is)<header[^>]*>.*?</header>"), " ")
        }

        val cutoffMarkers = listOf(
            "Listen Again",
            "Subscribe to our newsletter",
            "ACKNOWLEDGEMENT OF COUNTRY",
            "AFFILIATED WITH",
            "Up next in ",
            "Related Shows"
        )
        var earliestCutoff = cleaned.length
        for (marker in cutoffMarkers) {
            val idx = cleaned.indexOf(marker, ignoreCase = true)
            if (idx in 201 until earliestCutoff) {
                earliestCutoff = idx
            }
        }
        return cleaned.substring(0, earliestCutoff)
    }


    private fun findBestHeadingIndexForPresenter(
        presenterName: String,
        headings: List<HtmlHeadingMatch>,
        usedIndices: Set<Int>,
        allPresenterNames: List<String>
    ): Int {
        var bestIdx = -1
        var bestScore = 0
        headings.forEachIndexed { idx, h ->
            if (idx in usedIndices) return@forEachIndexed
            val score = scorePresenterNameMatch(presenterName, h.text, allPresenterNames)
            if (score > bestScore && score >= 60) {
                bestScore = score
                bestIdx = idx
            }
        }
        return bestIdx
    }

    private fun firstNamesClose(a: String, b: String): Boolean {
        if (a == b) return true
        val nicknameGroups = listOf(
            setOf("mike", "michael", "micheal", "mick"),
            setOf("kirsten", "kirstin", "kerstin"),
            setOf("dave", "david"),
            setOf("rob", "bob", "robert", "robbie"),
            setOf("steve", "stephen", "steven"),
            setOf("phil", "philip", "phillip"),
            setOf("joe", "joseph", "joey"),
            setOf("pete", "peter"),
            setOf("chris", "christopher"),
            setOf("andy", "andrew"),
            setOf("tom", "thomas"),
            setOf("dan", "daniel", "danny"),
            setOf("matt", "matthew"),
            setOf("ben", "benjamin"),
            setOf("sam", "samuel"),
            setOf("nick", "nicholas"),
            setOf("greg", "gregory"),
            setOf("tony", "anthony"),
            setOf("jim", "james", "jimmy"),
            setOf("bill", "will", "william"),
            setOf("jp", "john", "johnpaul")
        )
        if (nicknameGroups.any { a in it && b in it } ||
            (a.length >= 3 && b.length >= 3 && (a.startsWith(b.take(3)) || b.startsWith(a.take(3))))
        ) {
            return true
        }
        if (kotlin.math.abs(a.length - b.length) > 2) return false
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + cost)
                prev = temp
            }
        }
        return dp[b.length] <= 2
    }

    private fun findExactNamedImageForPresenter(
        presenterName: String,
        images: List<HtmlImageMatch>,
        usedBases: Set<String>
    ): HtmlImageMatch? {
        val cleanName = ScheduleMatcher.normalizeTitle(
            presenterName.replace(Regex("\\([^)]*\\)"), " ")
        )
        val tokens = cleanName.split(" ").filter { it.length >= 3 }
        if (tokens.isEmpty()) return null

        return images.firstOrNull { img ->
            if (normalizeWpImageBase(img.url) in usedBases) return@firstOrNull false
            val filePart = normalizeWpImageBase(img.url)
            val haystack = ScheduleMatcher.normalizeTitle("${img.alt} $filePart")
            val hayWords = haystack.split(" ").toSet()
            when {
                tokens.size >= 2 -> {
                    val matched = tokens.count { t -> t in hayWords || haystack.contains(t) }
                    matched >= 2
                }
                else -> tokens[0] in hayWords
            }
        }
    }


    private fun extractFirstParagraphBio(htmlAfterName: String, presenterName: String): String {
        val pRegex = Regex("(?is)<p[^>]*>(.*?)</p>")
        for (m in pRegex.findAll(htmlAfterName)) {
            val text = decodeHtmlEntities(m.groupValues[1].replace(Regex("<[^>]*>"), " "))
                .replace(Regex("\\s+"), " ")
                .trim()
            if (text.length >= 25 && !text.equals(presenterName, ignoreCase = true)) {
                return text
            }
        }
        return ""
    }

    private fun extractShowDescriptionFromHtml(
        mainHtml: String,
        beforeOffset: Int,
        showName: String,
        presenterNames: List<String>
    ): String {
        val safeEnd = beforeOffset.coerceIn(0, mainHtml.length)
        val introHtml = mainHtml.substring(0, safeEnd)
        if (introHtml.isBlank()) return ""

        val normShow = ScheduleMatcher.normalizeTitle(showName)
        val normPresenters = presenterNames.map { ScheduleMatcher.normalizeTitle(it) }.toSet()
        val timeOnlyRegex = Regex(
            "(?i)^(?:mon(?:day)?|tue(?:sday)?|wed(?:nesday)?|thu(?:rsday)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?|daily|weekdays?)?\\s*\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?\\s*[-–—to]+\\s*\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?\\.?$"
        )
        val noisePhrases = listOf(
            "listen again",
            "subscribe to our newsletter",
            "acknowledgement of country",
            "enter your email",
            "traditional owners of country",
            "affiliated with",
            "program guide",
            "ways to listen",
            "become a sponsor",
            "how to volunteer",
            "community broadcasting foundation",
            "cfb.org.au",
            "cbf.org.au"
        )

        val paragraphs = mutableListOf<String>()
        val pRegex = Regex("(?is)<p[^>]*>(.*?)</p>")
        for (m in pRegex.findAll(introHtml)) {
            val rawText = m.groupValues[1]
                .replace(Regex("(?i)<br\\s*/?>"), "\n")
                .replace(Regex("<[^>]*>"), " ")
            val cleaned = decodeHtmlEntities(rawText)
                .lines()
                .map { it.replace(Regex("\\s+"), " ").trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n")
                .replace(Regex("\\s+\\.\\s*$"), ".")
                .trim()

            if (cleaned.length < 25) continue
            val normLine = ScheduleMatcher.normalizeTitle(cleaned)
            if (normLine == normShow || normLine in normPresenters) continue
            if (timeOnlyRegex.matches(cleaned)) continue
            val lower = cleaned.lowercase(Locale.ENGLISH)
            if (noisePhrases.any { lower.contains(it) }) continue
            if (paragraphs.none { it.equals(cleaned, ignoreCase = true) }) {
                paragraphs.add(cleaned)
            }
            if (paragraphs.size >= 4) break
        }

        return paragraphs.joinToString("\n\n").trim()
    }

    private fun chooseBestShowDescription(
        existing: String,
        pageBody: String,
        metaFallback: String
    ): String {
        val cleanExisting = existing.trim()
        val existingTruncated = cleanExisting.endsWith("...") || cleanExisting.endsWith("…")

        return when {
            pageBody.isNotBlank() && (cleanExisting.isBlank() || existingTruncated || pageBody.length > cleanExisting.length) ->
                pageBody
            cleanExisting.isNotBlank() -> cleanExisting
            metaFallback.isNotBlank() -> metaFallback
            else -> ""
        }
    }

    private fun extractPresentersFromHeadings(
        mainHtml: String,
        headings: List<HtmlHeadingMatch>,
        contentImages: List<HtmlImageMatch>,
        showName: String,
        wpPresenters: Map<String, PresenterInfo> = emptyMap()
    ): List<PresenterInfo> {
        val normShow = ScheduleMatcher.normalizeTitle(showName)
        val skipWords = setOf(
            "listen again", "playlists", "latest from", "schedule", "about", "related",
            "episodes", "subscribe", "contact", "program", "podcast", "sponsors", "acknowledgement",
            "community broadcasting", "ways to listen", "program guide", "membership", "our history"
        )
        return buildList {
            for ((text, startOffset, endOffset) in headings) {
                val lower = text.lowercase(Locale.ENGLISH)
                val normHeading = ScheduleMatcher.normalizeTitle(text)
                if (normHeading.isEmpty() ||
                    normHeading == normShow ||
                    text.length !in 3..45 ||
                    text.split(" ").size !in 1..5 ||
                    skipWords.any { lower.contains(it) } ||
                    text.any { it.isDigit() }
                ) {
                    continue
                }

                val bio = extractFirstParagraphBio(
                    mainHtml.substring(endOffset, (endOffset + 1200).coerceAtMost(mainHtml.length)),
                    text
                )
                val hasNearbyImage = contentImages.any {
                    it.offset in maxOf(0, startOffset - 3500) until startOffset ||
                        kotlin.math.abs(it.offset - startOffset) <= 900
                }
                val wpMatch = findPresenterMatch(text, wpPresenters)
                if (bio.isNotBlank() || hasNearbyImage || wpMatch != null) {
                    // Defer webpage photo pairing to the strictly bounded Pass 0-4 pipeline so
                    // adjacent presenters never grab duplicate or cross-card portraits.
                    val base = PresenterInfo(
                        id = normHeading,
                        name = text,
                        bio = bio
                    )
                    add(if (wpMatch != null) mergeSinglePresenter(base, wpMatch) else base)
                }
            }
        }.distinctBy { it.id }.take(8)
    }

    private fun extractPresenterNamesFromShowText(
        mainHtml: String,
        showName: String
    ): List<String> {
        val plain = decodeHtmlEntities(mainHtml.replace(Regex("<[^>]*>"), " "))
            .replace(Regex("\\s+"), " ")
            .trim()
        if (plain.isBlank()) return emptyList()

        val normShow = ScheduleMatcher.normalizeTitle(showName)
        val patterns = listOf(
            Regex("\\b(?:hosted|presented)\\s+by\\s+(?:host\\s+|presenter\\s+)?([A-Z][a-zA-Z'’-]+(?:\\s+[A-Z][a-zA-Z'’-]+){0,3})"),
            Regex("\\byour\\s+(?:host|presenter)s?[,:\\s]+([A-Z][a-zA-Z'’-]+(?:\\s+[A-Z][a-zA-Z'’-]+){0,3})", RegexOption.IGNORE_CASE)
        )
        val stopWords = setOf("and", "on", "at", "every", "each", "from", "with", "who", "is", "brings", "plays", "features", "the", "alive")

        val found = mutableListOf<String>()
        for (rx in patterns) {
            for (m in rx.findAll(plain)) {
                val rawCapture = m.groupValues[1].trim()
                val cleanedTokens = rawCapture.split(" ").takeWhile { tok ->
                    tok.lowercase(Locale.ENGLISH) !in stopWords
                }
                val candidate = cleanedTokens.joinToString(" ").trim(' ', ',', '.', ';', ':')
                val normCand = ScheduleMatcher.normalizeTitle(candidate)
                if (candidate.length in 3..42 && normCand != normShow && !normCand.contains("alive")) {
                    found.add(candidate)
                }
            }
        }
        return found.distinctBy { ScheduleMatcher.normalizeTitle(it) }.take(4)
    }

    private fun chooseFullerPresenterName(first: String, second: String): String {
        val a = first.trim()
        val b = second.trim()
        if (a.isBlank()) return b
        if (b.isBlank()) return a
        val aWords = a.split(Regex("\\s+")).size
        val bWords = b.split(Regex("\\s+")).size
        val aAccented = a.count { it.code > 127 && it.isLetter() }
        val bAccented = b.count { it.code > 127 && it.isLetter() }
        return when {
            bWords > aWords -> b
            aWords > bWords -> a
            bAccented > aAccented -> b
            aAccented > bAccented -> a
            b.length > a.length -> b
            else -> a
        }
    }

    fun mergePresenterLists(
        primary: List<PresenterInfo>,
        secondary: List<PresenterInfo>
    ): List<PresenterInfo> {
        val merged = mutableListOf<PresenterInfo>()
        val allNames = (primary.map { it.name } + secondary.map { it.name }).distinct()

        for (candidate in primary + secondary) {
            val normCand = ScheduleMatcher.normalizeTitle(candidate.name)
            if (normCand.isEmpty()) continue
            val existingIdx = merged.indexOfFirst { existing ->
                ScheduleMatcher.normalizeTitle(existing.name) == normCand ||
                    scorePresenterNameMatch(existing.name, candidate.name, allNames) >= 75
            }
            if (existingIdx < 0) {
                merged.add(candidate)
            } else {
                merged[existingIdx] = mergeSinglePresenter(
                    base = merged[existingIdx],
                    incoming = candidate,
                    preferIncomingName = true
                )
            }
        }
        return merged
    }

    private fun mergeSinglePresenter(
        base: PresenterInfo,
        incoming: PresenterInfo,
        preferIncomingName: Boolean = false,
        preferIncomingPhotos: Boolean = false
    ): PresenterInfo {
        val ordered = if (preferIncomingPhotos) {
            incoming.allPhotos + base.allPhotos
        } else {
            base.allPhotos + incoming.allPhotos
        }
        val photos = ordered
            .map { it.trim() }
            .filter { it.startsWith("http") && !isChromeImageUrl(it) }
            .distinctBy { normalizeWpImageBase(it) }
        val resolvedName = if (preferIncomingName) {
            chooseFullerPresenterName(base.name, incoming.name)
        } else {
            base.name
        }
        return base.copy(
            id = ScheduleMatcher.normalizeTitle(resolvedName).ifBlank { base.id.ifBlank { incoming.id } },
            name = resolvedName,
            bio = if (preferIncomingPhotos && incoming.bio.isNotBlank()) incoming.bio else base.bio.ifBlank { incoming.bio },
            photoUrl = photos.firstOrNull(),
            photos = photos
        )
    }

    private fun findPresenterMatch(
        presenterName: String,
        directory: Map<String, PresenterInfo>
    ): PresenterInfo? {
        if (directory.isEmpty()) return null
        val norm = ScheduleMatcher.normalizeTitle(presenterName)
        directory[norm]?.let { return it }

        // Never fuzzy-match a 1-word first name (e.g. "Peter") against a global directory entry
        val pTokens = norm.split(" ").filter { it.length >= 2 }
        if (pTokens.size < 2) return null

        var bestMatch: PresenterInfo? = null
        var bestScore = 0
        val selfList = listOf(presenterName)
        for (info in directory.values) {
            val score = scorePresenterNameMatch(presenterName, info.name, selfList)
            if (score > bestScore && score >= 80) {
                bestScore = score
                bestMatch = info
            }
        }
        return bestMatch
    }


    private fun findFallbackNameAnchorInHtml(
        html: String,
        presenterName: String,
        bodyImages: List<HtmlImageMatch> = emptyList()
    ): HtmlHeadingMatch? {
        val cleanName = presenterName.replace(Regex("\\([^)]*\\)"), "").trim()
        if (cleanName.length < 2) return null

        // Check standalone <strong>, <b>, <figcaption>, <p>, <span>, <div> name labels first,
        // strongly preferring one that has a presenter photo preceding it (on the left)
        val inlineRegex = Regex("(?is)<(strong|b|figcaption|p|span|div)\\b[^>]*>([^<]{2,70})</\\1>")
        val candidates = mutableListOf<Pair<HtmlHeadingMatch, Int>>()
        for (m in inlineRegex.findAll(html)) {
            val text = decodeHtmlEntities(m.groupValues[2]).replace(Regex("\\s+"), " ").trim()
            if (text.length !in 2..65) continue
            val matchScore = scorePresenterNameMatch(presenterName, text, listOf(presenterName))
            if (matchScore >= 70) {
                val hasLeftImage = bodyImages.any { it.offset in maxOf(0, m.range.first - 4500) until m.range.first }
                val totalScore = matchScore + (if (hasLeftImage) 40 else 0)
                candidates.add(
                    HtmlHeadingMatch(text = text, startOffset = m.range.first, endOffset = m.range.last + 1) to totalScore
                )
            }
        }
        candidates.maxByOrNull { it.second }?.first?.let { return it }

        // Last resort: search all case-insensitive occurrences and prefer the one preceded by an image
        // (avoids matching a casual mention in the show's intro paragraph at the top of the page)
        val occurrences = mutableListOf<HtmlHeadingMatch>()
        var searchFrom = 0
        while (searchFrom < html.length) {
            val idx = html.indexOf(cleanName, startIndex = searchFrom, ignoreCase = true)
            if (idx < 0) break
            occurrences.add(HtmlHeadingMatch(text = cleanName, startOffset = idx, endOffset = idx + cleanName.length))
            searchFrom = idx + cleanName.length
        }
        if (occurrences.isEmpty()) return null
        return occurrences.firstOrNull { occ ->
            bodyImages.any { it.offset in maxOf(0, occ.startOffset - 4500) until occ.startOffset }
        } ?: occurrences.last()
    }

}
