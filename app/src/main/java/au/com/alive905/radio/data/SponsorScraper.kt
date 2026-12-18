package au.com.alive905.radio.data

import au.com.alive905.radio.data.HtmlParsingUtils.decodeHtmlEntities
import au.com.alive905.radio.data.HtmlParsingUtils.extractAllImagesWithPositions
import au.com.alive905.radio.data.HtmlParsingUtils.extractCandidateHeadings
import au.com.alive905.radio.data.HtmlParsingUtils.extractMetaContent
import au.com.alive905.radio.data.HtmlParsingUtils.normalizeImageUrl
import au.com.alive905.radio.data.HtmlParsingUtils.normalizePageUrl
import au.com.alive905.radio.data.HtmlParsingUtils.normalizeWpImageBase
import au.com.alive905.radio.data.HtmlParsingUtils.optStringFirst
import au.com.alive905.radio.security.SecurityPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

internal class SponsorScraper(
    private val httpClient: OkHttpClient
) {
    /**
     * Built-in verified Alive 90.5FM social media links & sponsors list (sourced from alive905.com.au),
     * used for instant display and enriched live from the station homepage when online.
     */
    fun defaultStationExtras(): StationExtrasData = StationExtrasData(
        socialLinks = listOf(
            SocialLinkItem(SocialPlatform.FACEBOOK, "Facebook", "https://www.facebook.com/Alivefm90.5/"),
            SocialLinkItem(SocialPlatform.INSTAGRAM, "Instagram", "https://www.instagram.com/alive905fm/"),
            SocialLinkItem(SocialPlatform.YOUTUBE, "YouTube", "https://www.youtube.com/channel/UCQvywoS0JpdJAK1PBKGuLYg"),
            SocialLinkItem(SocialPlatform.TIKTOK, "TikTok", "https://www.tiktok.com/@alive905fm"),
            SocialLinkItem(SocialPlatform.LINKEDIN, "LinkedIn", "https://www.linkedin.com/company/alive-90-5fm/"),
            SocialLinkItem(SocialPlatform.TWITTER_X, "X (Twitter)", "https://x.com/alive905fm")
        ),
        sponsors = listOf(
            SponsorItem("Cultural Perspectives", "https://www.culper.com.au/"),
            SponsorItem("Hills to Hawkesbury Community News", "https://www.hillstohawkesbury.com.au/"),
            SponsorItem("CBAA", "https://www.cbaa.org.au/"),
            SponsorItem("Event Cinemas", "https://www.eventcinemas.com.au/"),
            SponsorItem("Hrvatski Vjesnik Croatian Herald", "https://croatianherald.com.au/"),
            SponsorItem("Education Centre of Australia", "https://www.eca.edu.au/"),
            SponsorItem("HR Images"),
            SponsorItem("TravelManagers", "https://www.travelmanagers.com.au/"),
            SponsorItem("Lyn's Fine Needlework", "https://www.lynsfineneedlework.com.au/"),
            SponsorItem("Barcode Datalink", "https://www.barcodedatalink.com/"),
            SponsorItem("Parra Leagues", "https://www.parraleagues.com.au/"),
            SponsorItem("Property Services Agency"),
            SponsorItem("Leba"),
            SponsorItem("Palms Pacific"),
            SponsorItem("Independent Multicultural Media Australia"),
            SponsorItem("NSW Multicultural Communities Association Inc."),
            SponsorItem("Western Sydney University", "https://www.westernsydney.edu.au/"),
            SponsorItem("Parra News", "https://parranews.com.au/"),
            SponsorItem("The Smelly Cheesecake", "https://thesmellycheesecake.com.au/"),
            SponsorItem("The Hills Shire Council", "https://www.thehills.nsw.gov.au/"),
            SponsorItem("OZ Arab Media", "https://ozarab.media/"),
            SponsorItem("Wexpo", "https://wexpo.com.au/"),
            SponsorItem("Heartwood Timber and Floors"),
            SponsorItem("Psychics on Radio, Angels on Air"),
            SponsorItem("Tensegrity Pilates Teacher Training"),
            SponsorItem("Sydney Group Transfer Bus Charter and Coach Hire"),
            SponsorItem("Mountain View Window Cleaning Services")
        )
    )

    /**
     * Fetches live social media links and scrapes ONLY verified station sponsors (logo + website link).
     * Strategy prevents random site/news/show photos from ever leaking into the Sponsors card:
     * 1. Authoritative WordPress REST API `sponsor` custom post type (featured media / ACF logo only).
     * 2. Only if WP REST API yields < 3 sponsor logos, strictly scrape `/sponsor/` archive cards that
     *    explicitly link to `/sponsor/{slug}/` detail pages.
     * 3. Only as a last resort, parse strictly inside `<h[1-6]>Our Sponsors</h[1-6]>` on the homepage,
     *    accepting only linked sponsor tiles (never standalone unlinked `<img>` tags).
     */
    suspend fun fetchStationExtras(): StationExtrasData = withContext(Dispatchers.IO) {
        val defaults = defaultStationExtras()
        // Fetch homepage, social page, and WP sponsors concurrently
        val extrasFetch = coroutineScope {
            val homeDeferred = async { runCatchingCancellable { HtmlParsingUtils.getRawText(httpClient, RadioEndpoints.SITE_HOME_URL) }.getOrNull().orEmpty() }
            val socialDeferred = async { runCatchingCancellable { HtmlParsingUtils.getRawText(httpClient, RadioEndpoints.SOCIAL_MEDIA_URL) }.getOrNull().orEmpty() }
            val wpSponsorsDeferred = async { discoverWpSponsors() }
            Triple(homeDeferred.await(), socialDeferred.await(), wpSponsorsDeferred.await())
        }
        val homeHtml = extrasFetch.first
        val socialHtml = extrasFetch.second
        val wpSponsors = extrasFetch.third
        val combinedForSocial = "$socialHtml\n$homeHtml"

        // 1. Parse live social media URLs
        val liveSocialByPlatform = linkedMapOf<SocialPlatform, String>()
        val anchorRegex = Regex("(?is)<a\\b[^>]+href=[\"'](https?://[^\"']+)[\"'][^>]*>(.*?)</a>")
        for (m in anchorRegex.findAll(combinedForSocial)) {
            val href = decodeHtmlEntities(m.groupValues[1]).trim()
            val lower = href.lowercase(Locale.ENGLISH)
            when {
                lower.contains("facebook.com/") && !lower.contains("sharer") ->
                    liveSocialByPlatform.putIfAbsent(SocialPlatform.FACEBOOK, href)
                lower.contains("instagram.com/") ->
                    liveSocialByPlatform.putIfAbsent(SocialPlatform.INSTAGRAM, href)
                (lower.contains("youtube.com/") || lower.contains("youtu.be/")) && !lower.contains("/watch") ->
                    liveSocialByPlatform.putIfAbsent(SocialPlatform.YOUTUBE, href)
                lower.contains("tiktok.com/") ->
                    liveSocialByPlatform.putIfAbsent(SocialPlatform.TIKTOK, href)
                lower.contains("linkedin.com/") && !lower.contains("shareArticle") ->
                    liveSocialByPlatform.putIfAbsent(SocialPlatform.LINKEDIN, href)
                (lower.contains("twitter.com/") || lower.contains("x.com/")) && !lower.contains("intent/") ->
                    liveSocialByPlatform.putIfAbsent(SocialPlatform.TWITTER_X, href)
            }
        }
        val mergedSocials = defaults.socialLinks.map { item ->
            val liveUrl = liveSocialByPlatform[item.platform]
            if (!liveUrl.isNullOrBlank()) item.copy(url = liveUrl) else item
        }

        // 2. Use authoritative sponsor posts from WordPress REST API first
        val primaryScraped: List<SponsorItem> = if (wpSponsors.count { !it.logoUrl.isNullOrBlank() } >= 3) {
            wpSponsors
        } else {
            val archiveSponsors = scrapeSponsorsArchivePage()
            val combinedWpArchive = mergeSponsorsLists(scraped = wpSponsors, defaults = archiveSponsors)
            if (combinedWpArchive.count { !it.logoUrl.isNullOrBlank() } >= 3) {
                combinedWpArchive
            } else {
                val homepageSponsors = parseSponsorsFromHomepage(homeHtml)
                mergeSponsorsLists(scraped = combinedWpArchive, defaults = homepageSponsors)
            }
        }

        // 3. Resolve external website URLs & missing logos from `/sponsor/{slug}/` detail pages politely
        val detailSemaphore = Semaphore(permits = 3)
        val enrichedScraped = coroutineScope {
            primaryScraped.mapIndexed { idx, sp ->
                val isDetailPage = sp.url?.contains("alive905.com.au/sponsor/", ignoreCase = true) == true
                if (idx < 30 && isDetailPage) {
                    async {
                        detailSemaphore.withPermit {
                            val result = enrichSponsorFromDetailPage(sp)
                            delay(100L.milliseconds)
                            result
                        }
                    }
                } else {
                    async { sp }
                }
            }.awaitAll()
        }

        // 4. Attach known external website URLs from defaults ONLY to matching scraped sponsors
        //    (do not inject unverified or random images; deduplicate by normalized image base)
        val withDefaultLinks = enrichMatchedSponsorLinks(
            scraped = enrichedScraped,
            defaultLinks = defaults.sponsors
        )
        val verifiedWithLogos = withDefaultLinks
            .filter { !it.logoUrl.isNullOrBlank() && !isSponsorChromeImageUrl(it.logoUrl) }
            .distinctBy { normalizeWpImageBase(it.logoUrl.orEmpty()) }
            .sortedBy { it.name.lowercase(Locale.ENGLISH) }

        StationExtrasData(
            socialLinks = mergedSocials,
            sponsors = verifiedWithLogos.ifEmpty { defaults.sponsors }
        )
    }

    /**
     * Strict chrome filter for sponsor logos: preserves `/wp-content/uploads/` sponsor logos while
     * blocking site logos, YouTube video thumbnails, CBF badges, newsletter graphics, OB van/news photos, and icons.
     */
    private fun isSponsorChromeImageUrl(url: String): Boolean {
        val lower = url.substringBefore("?").lowercase(Locale.ENGLISH)
        val fileName = lower.substringAfterLast("/")
        return lower.endsWith(".svg") ||
            lower.endsWith(".gif") ||
            lower.contains("alive-905-primary") ||
            lower.contains("alive905-logo") ||
            lower.contains("alive-logo") ||
            lower.contains("ytimg.com") ||
            lower.contains("youtube.com") ||
            lower.contains("vimeo.com") ||
            lower.contains("metaradio") ||
            lower.contains("favicon") ||
            lower.contains("site-icon") ||
            lower.contains("gravatar.com") ||
            lower.contains("emoji") ||
            lower.contains("wp-includes/") ||
            lower.contains("community-broadcasting") ||
            lower.contains("community_broadcasting") ||
            Regex("(^|[-_/])cbf([-_/.]|$)").containsMatchIn(lower) ||
            lower.contains("newsletter") ||
            lower.contains("donate") ||
            lower.contains("default_100") ||
            lower.contains("default_600") ||
            lower.contains("placeholder") ||
            fileName.contains("1x1")
    }

    private fun discoverWpSponsors(): List<SponsorItem> {
        val discovered = mutableListOf<SponsorItem>()
        val restBases = mutableListOf<String>()

        try {
            val typesJson = HtmlParsingUtils.getJsonString(httpClient, "${RadioEndpoints.WP_API_BASE}/types")
            val typesRoot = JSONObject(typesJson)
            val keys = typesRoot.keys()
            while (keys.hasNext()) {
                val slug = keys.next()
                val obj = typesRoot.optJSONObject(slug) ?: continue
                val restBase = obj.optString("rest_base", "").trim()
                val lower = "$slug $restBase".lowercase(Locale.ENGLISH)
                if (restBase.isNotBlank() && (lower.contains("sponsor") || lower.contains("partner"))) {
                    restBases.add(restBase)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
        }
        if ("sponsor" !in restBases) restBases.add("sponsor")
        if ("sponsors" !in restBases) restBases.add("sponsors")

        for (restBase in restBases.distinct().take(3)) {
            var foundForBase = false
            for (page in 1..2) {
                val itemsJson = runCatchingCancellable {
                    HtmlParsingUtils.getJsonString(httpClient, "${RadioEndpoints.WP_API_BASE}/$restBase?per_page=100&page=$page&_embed")
                }.getOrNull() ?: break
                val arr = runCatching { JSONArray(itemsJson) }.getOrNull() ?: break
                if (arr.length() == 0) break
                foundForBase = true

                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val status = item.optString("status", "publish")
                    if (status != "publish" && status.isNotBlank()) continue

                    val rawTitle = item.optJSONObject("title")?.optString("rendered", "")
                        ?: item.optString("name", "")
                    val name = cleanSponsorName(
                        decodeHtmlEntities(rawTitle.replace(Regex("<[^>]*>"), " "))
                    )
                    if (name.length < 2) continue

                    val contentHtml = item.optJSONObject("content")?.optString("rendered", "").orEmpty()
                    val excerptHtml = item.optJSONObject("excerpt")?.optString("rendered", "").orEmpty()
                    val permalink = normalizePageUrl(item.optString("link", ""))

                    // 1. Extract ONLY official sponsor logo media + natural aspect ratio (featured media -> ACF -> Yoast)
                    fun extractRatio(obj: JSONObject?): Float? {
                        if (obj == null) return null
                        val w = obj.optInt("width", 0)
                        val h = obj.optInt("height", 0)
                        return if (w > 0 && h > 0) w.toFloat() / h.toFloat() else null
                    }

                    val featuredMedia = item.optJSONObject("_embedded")
                        ?.optJSONArray("wp:featuredmedia")
                        ?.optJSONObject(0)
                    val mediaDetails = featuredMedia?.optJSONObject("media_details")
                    val sizes = mediaDetails?.optJSONObject("sizes")
                    val logoCandidates = mutableListOf<Pair<String, Float?>>()
                    featuredMedia?.optString("source_url", "")
                        ?.let { normalizeImageUrl(it) }
                        ?.takeIf { !isSponsorChromeImageUrl(it) }
                        ?.let { logoCandidates.add(it to extractRatio(mediaDetails)) }
                    listOf("medium_large", "large", "full", "medium").forEach { sizeKey ->
                        val sizeObj = sizes?.optJSONObject(sizeKey)
                        sizeObj?.optString("source_url", "")
                            ?.let { normalizeImageUrl(it) }
                            ?.takeIf { !isSponsorChromeImageUrl(it) }
                            ?.let { logoCandidates.add(it to (extractRatio(sizeObj) ?: extractRatio(mediaDetails))) }
                    }

                    val acf = item.optJSONObject("acf")
                    if (acf != null) {
                        listOf("logo", "sponsor_logo", "image", "sponsor_image", "photo", "banner").forEach { k ->
                            when (val v = acf.opt(k)) {
                                is String -> normalizeImageUrl(v)
                                    ?.takeIf { !isSponsorChromeImageUrl(it) }
                                    ?.let { logoCandidates.add(it to null) }
                                is JSONObject -> normalizeImageUrl(v.optStringFirst("url", "source_url"))
                                    ?.takeIf { !isSponsorChromeImageUrl(it) }
                                    ?.let { logoCandidates.add(it to extractRatio(v)) }
                            }
                        }
                    }

                    val ogImgObj = item.optJSONObject("yoast_head_json")
                        ?.optJSONArray("og_image")
                        ?.optJSONObject(0)
                    ogImgObj?.optString("url", "")
                        ?.let { normalizeImageUrl(it) }
                        ?.takeIf { !isSponsorChromeImageUrl(it) }
                        ?.let { logoCandidates.add(it to extractRatio(ogImgObj)) }

                    if (logoCandidates.isEmpty() && contentHtml.isNotBlank()) {
                        extractAllImagesWithPositions(contentHtml)
                            .map { it.url }
                            .firstOrNull { !isSponsorChromeImageUrl(it) }
                            ?.let { logoCandidates.add(it to null) }
                    }

                    // 2. Extract sponsor's external website URL (ACF -> content/excerpt external link -> permalink)
                    var externalUrl: String? = null
                    if (acf != null) {
                        for (k in listOf("website", "website_url", "sponsor_website", "sponsor_url", "url", "link")) {
                            val candidate = acf.optString(k, "").trim()
                            if (isValidExternalSponsorUrl(candidate)) {
                                externalUrl = candidate
                                break
                            }
                        }
                    }
                    if (externalUrl == null) {
                        externalUrl = extractExternalSponsorUrl("$contentHtml\n$excerptHtml")
                    }

                    val bestLogo = logoCandidates.firstOrNull()
                    discovered.add(
                        SponsorItem(
                            name = name,
                            url = externalUrl ?: permalink,
                            logoUrl = bestLogo?.first,
                            logoAspectRatio = bestLogo?.second
                        )
                    )
                }
                if (arr.length() < 100) break
            }
            if (foundForBase) break
        }
        return discovered
    }

    /**
     * Strictly scrapes `/sponsor/` archive pages: accepts ONLY cards/anchors that link to
     * `/sponsor/{slug}/` detail posts so header/menu/sidebar/player images are never picked up.
     */
    private fun scrapeSponsorsArchivePage(): List<SponsorItem> {
        val found = mutableListOf<SponsorItem>()
        val seenKeys = mutableSetOf<String>()

        for (page in 1..2) {
            val pageUrl = if (page == 1) RadioEndpoints.SPONSORS_PAGE_URL else "${RadioEndpoints.SPONSORS_PAGE_URL}page/$page/"
            val html = runCatchingCancellable { HtmlParsingUtils.getRawText(httpClient, pageUrl) }.getOrNull() ?: break
            val body = stripSiteChromeForSponsors(html)
            if (body.isBlank()) break

            val pageItems = parseStrictSponsorLinksFromHtml(body, requireSponsorDetailLink = true)
            if (pageItems.isEmpty()) break
            for (sp in pageItems) {
                val key = ScheduleMatcher.normalizeTitle(sp.name)
                if (key.isNotEmpty() && seenKeys.add(key)) {
                    found.add(sp)
                }
            }
            if (!html.contains("/sponsor/page/${page + 1}", ignoreCase = true)) break
        }
        return found
    }

    private fun enrichSponsorFromDetailPage(sponsor: SponsorItem): SponsorItem {
        val detailUrl = sponsor.url ?: return sponsor
        val html = runCatchingCancellable { HtmlParsingUtils.getRawText(httpClient, detailUrl) }.getOrNull() ?: return sponsor
        val body = stripSiteChromeForSponsors(html)

        val externalUrl = extractExternalSponsorUrl(body)
        val foundLogo = sponsor.logoUrl ?: run {
            val ogLogo = extractMetaContent(html, "og:image")
                ?.let { normalizeImageUrl(it) }
                ?.takeIf { !isSponsorChromeImageUrl(it) }
            ogLogo ?: extractAllImagesWithPositions(body)
                .map { it.url }
                .firstOrNull { !isSponsorChromeImageUrl(it) }
        }

        return sponsor.copy(
            url = externalUrl ?: sponsor.url,
            logoUrl = foundLogo
        )
    }

    private fun stripSiteChromeForSponsors(html: String): String {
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

        // Stop before footer/player sections (do NOT cut at "Subscribe to our newsletter"
        // at the very top of the homepage).
        val endMarkers = listOf(
            "AFFILIATED WITH",
            "ACKNOWLEDGEMENT OF COUNTRY",
            "Station Alive 90.5",
            "Alive 90.5FM Explore"
        )
        var earliestEnd = cleaned.length
        for (marker in endMarkers) {
            val idx = cleaned.indexOf(marker, ignoreCase = true)
            if (idx in 250 until earliestEnd) earliestEnd = idx
        }
        return cleaned.substring(0, earliestEnd)
    }

    /**
     * Parses ONLY explicit sponsor link cards (`<article>`/`<li>`/`<a>`) that carry a verified
     * sponsor link (`/sponsor/{slug}/` or external website inside the "Our Sponsors" section).
     * NEVER grabs standalone unlinked `<img>` tags from random page sections.
     */
    private fun parseStrictSponsorLinksFromHtml(
        sectionHtml: String,
        requireSponsorDetailLink: Boolean
    ): List<SponsorItem> {
        val found = mutableListOf<SponsorItem>()
        val seenKeys = mutableSetOf<String>()

        // 1. Check structured <article> / <figure> / <li> cards
        val cardRegex = Regex("(?is)<(article|figure|li)\\b[^>]*>(.*?)</\\1>")
        for (m in cardRegex.findAll(sectionHtml)) {
            val inner = m.groupValues[2]
            if (inner.length > 8_000) continue

            val linkMatches = Regex("(?is)<a\\b[^>]+href=[\"']([^\"']+)[\"'][^>]*>(.*?)</a>")
                .findAll(inner)
                .toList()
            val sponsorDetailHref = linkMatches
                .mapNotNull { normalizePageUrl(it.groupValues[1]) }
                .firstOrNull { isSponsorDetailPageUrl(it) }
            val externalHref = linkMatches
                .mapNotNull { normalizePageUrl(it.groupValues[1]) }
                .firstOrNull { isValidExternalSponsorUrl(it) }

            if (requireSponsorDetailLink && sponsorDetailHref == null) continue
            if (sponsorDetailHref == null && externalHref == null) continue

            val logoUrl = extractAllImagesWithPositions(inner)
                .map { it.url }
                .firstOrNull { !isSponsorChromeImageUrl(it) }
                ?: continue

            val headingName = extractCandidateHeadings(inner).firstOrNull()?.text.orEmpty()
            val linkText = linkMatches.map {
                decodeHtmlEntities(it.groupValues[2].replace(Regex("<[^>]*>"), " "))
                    .replace(Regex("\\s+"), " ")
                    .trim()
            }.firstOrNull { it.length in 2..80 && !it.equals("Read more", ignoreCase = true) }.orEmpty()
            val imgAlt = Regex("(?is)<img\\b[^>]*\\balt=[\"']([^\"']+)[\"']").find(inner)
                ?.groupValues?.getOrNull(1)
                ?.let { decodeHtmlEntities(it).trim() }
                .orEmpty()
            val name = cleanSponsorName(headingName.ifBlank { linkText }.ifBlank { imgAlt }.ifBlank { nameFromImageUrl(logoUrl) })
            if (name.length >= 2) {
                val key = ScheduleMatcher.normalizeTitle(name)
                if (key.isNotEmpty() && seenKeys.add(key)) {
                    found.add(
                        SponsorItem(
                            name = name,
                            url = externalHref ?: sponsorDetailHref,
                            logoUrl = logoUrl
                        )
                    )
                }
            }
        }

        // 2. Capture linked sponsor logo anchors (<a href="..."><img .../></a>)
        val linkRegex = Regex("(?is)<a\\b[^>]+href=[\"']([^\"']+)[\"'][^>]*>(.*?)</a>")
        for (m in linkRegex.findAll(sectionHtml)) {
            val href = normalizePageUrl(m.groupValues[1]) ?: continue
            val isDetail = isSponsorDetailPageUrl(href)
            val isExternal = isValidExternalSponsorUrl(href)
            if (requireSponsorDetailLink && !isDetail) continue
            if (!isDetail && !isExternal) continue

            val inner = m.groupValues[2]
            val logoUrl = extractAllImagesWithPositions(inner)
                .map { it.url }
                .firstOrNull { !isSponsorChromeImageUrl(it) }
                ?: continue

            val imgAlt = Regex("(?is)\\balt=[\"']([^\"']+)[\"']").find(inner)
                ?.groupValues?.getOrNull(1)
                ?.let { decodeHtmlEntities(it).trim() }
                .orEmpty()
            val linkText = decodeHtmlEntities(inner.replace(Regex("<[^>]*>"), " "))
                .replace(Regex("\\s+"), " ")
                .trim()
            val name = cleanSponsorName(linkText.ifBlank { imgAlt }.ifBlank { nameFromImageUrl(logoUrl) })
            if (name.length >= 2) {
                val key = ScheduleMatcher.normalizeTitle(name)
                if (key.isNotEmpty() && seenKeys.add(key)) {
                    found.add(SponsorItem(name = name, url = href, logoUrl = logoUrl))
                }
            }
        }

        return found
    }

    private fun parseSponsorsFromHomepage(html: String): List<SponsorItem> {
        if (html.isBlank()) return emptyList()
        val body = stripSiteChromeForSponsors(html)
        if (body.isBlank()) return emptyList()

        // Require an actual heading tag for "Our Sponsors" (never match nav/menu text links!)
        val headingMatch = Regex("(?is)<h[1-6]\\b[^>]*>\\s*Our Sponsors\\s*</h[1-6]>").find(body)
            ?: return emptyList()
        val afterHeading = body.substring(headingMatch.range.last + 1)

        val sectionEndMarkers = listOf(
            "Alive 90.5FM Explore",
            "AFFILIATED WITH",
            "ACKNOWLEDGEMENT OF COUNTRY",
            "Subscribe to our newsletter",
            "Station Alive 90.5",
            "<footer"
        )
        var endIdx = afterHeading.length.coerceAtMost(24_000)
        for (marker in sectionEndMarkers) {
            val idx = afterHeading.indexOf(marker, ignoreCase = true)
            if (idx in 50 until endIdx) endIdx = idx
        }
        val section = afterHeading.substring(0, endIdx)
        return parseStrictSponsorLinksFromHtml(section, requireSponsorDetailLink = false)
    }

    private fun isSponsorDetailPageUrl(url: String): Boolean {
        val clean = url.trim().lowercase(Locale.ENGLISH).substringBefore("?").substringBefore("#")
        return clean.contains("alive905.com.au/sponsor/") &&
            !clean.endsWith("/sponsor/") &&
            !clean.contains("/sponsor/page/")
    }

    private fun isValidExternalSponsorUrl(url: String): Boolean {
        val clean = url.trim()
        val lower = clean.lowercase(Locale.ENGLISH)
        return SecurityPolicy.isSafeExternalWebUrl(clean) &&
            !lower.contains("alive905.com.au") &&
            !lower.contains("facebook.com/") &&
            !lower.contains("instagram.com/") &&
            !lower.contains("youtube.com/") &&
            !lower.contains("youtu.be/") &&
            !lower.contains("tiktok.com/") &&
            !lower.contains("linkedin.com/") &&
            !lower.contains("twitter.com/") &&
            !lower.contains("x.com/") &&
            !lower.contains("omny.fm")
    }

    private fun extractExternalSponsorUrl(html: String): String? {
        val anchorRegex = Regex("(?is)<a\\b[^>]+href=[\"'](https?://[^\"']+)[\"']")
        for (m in anchorRegex.findAll(html)) {
            val href = decodeHtmlEntities(m.groupValues[1]).trim()
            if (isValidExternalSponsorUrl(href)) return href
        }
        val plainUrlRegex = Regex("(?i)Website\\s*:\\s*(https?://[^\\s<\"']+)")
        plainUrlRegex.find(html)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { isValidExternalSponsorUrl(it) }
            ?.let { return it }
        return null
    }

    private fun cleanSponsorName(raw: String): String {
        val cleaned = raw
            .replace(Regex("\\s+"), " ")
            .trim(' ', '-', '–', '—', '|', '.')
        val lower = cleaned.lowercase(Locale.ENGLISH)
        if (lower in setOf("our sponsors", "sponsors", "sponsor", "become a sponsor", "alive 90.5fm", "alive 90.5", "read more", "learn more", "visit website")) {
            return ""
        }
        return cleaned
    }

    private fun nameFromImageUrl(url: String): String {
        val base = normalizeWpImageBase(url)
            .replace(Regex("[-_]+"), " ")
            .replace(Regex("\\b(logo|banner|sponsor|web|final|new|copy|rgb|cmyk|png|jpg)\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (base.length < 3 || base.all { it.isDigit() || it == ' ' }) return ""
        return base.split(" ").joinToString(" ") { w ->
            w.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ENGLISH) else it.toString() }
        }
    }

    private fun enrichMatchedSponsorLinks(
        scraped: List<SponsorItem>,
        defaultLinks: List<SponsorItem>
    ): List<SponsorItem> {
        if (scraped.isEmpty()) return emptyList()
        val defaultsByKey = defaultLinks.associateBy { ScheduleMatcher.normalizeTitle(it.name) }
        return scraped.map { sp ->
            if (sp.url != null && isValidExternalSponsorUrl(sp.url)) {
                sp
            } else {
                val key = ScheduleMatcher.normalizeTitle(sp.name)
                val exact = defaultsByKey[key]
                val partial = exact ?: defaultsByKey.entries.firstOrNull { entry ->
                    entry.key.length >= 4 && key.length >= 4 && (entry.key.contains(key) || key.contains(entry.key))
                }?.value
                val bestUrl = pickBetterSponsorUrl(sp.url, partial?.url)
                if (bestUrl != sp.url) sp.copy(url = bestUrl) else sp
            }
        }
    }

    private fun mergeSponsorsLists(
        scraped: List<SponsorItem>,
        defaults: List<SponsorItem>
    ): List<SponsorItem> {
        if (scraped.isEmpty()) return defaults
        val byKey = linkedMapOf<String, SponsorItem>()
        for (s in scraped) {
            val key = ScheduleMatcher.normalizeTitle(s.name)
            if (key.isEmpty()) continue
            val existing = byKey[key]
            byKey[key] = existing?.copy(
                url = pickBetterSponsorUrl(existing.url, s.url),
                logoUrl = existing.logoUrl ?: s.logoUrl,
                logoAspectRatio = existing.logoAspectRatio ?: s.logoAspectRatio
            ) ?: s
        }
        for (d in defaults) {
            val key = ScheduleMatcher.normalizeTitle(d.name)
            if (key.isEmpty()) continue
            val existing = byKey[key]
            if (existing == null) {
                val partialKey = byKey.keys.firstOrNull {
                    it.length >= 4 && key.length >= 4 && (it.contains(key) || key.contains(it))
                }
                val prev = partialKey?.let { byKey[it] }
                if (partialKey != null && prev != null) {
                    byKey[partialKey] = prev.copy(
                        url = pickBetterSponsorUrl(prev.url, d.url),
                        logoUrl = prev.logoUrl ?: d.logoUrl,
                        logoAspectRatio = prev.logoAspectRatio ?: d.logoAspectRatio
                    )
                } else {
                    byKey[key] = d
                }
            } else {
                byKey[key] = existing.copy(
                    url = pickBetterSponsorUrl(existing.url, d.url),
                    logoUrl = existing.logoUrl ?: d.logoUrl,
                    logoAspectRatio = existing.logoAspectRatio ?: d.logoAspectRatio
                )
            }
        }
        return byKey.values.toList()
    }

    private fun pickBetterSponsorUrl(first: String?, second: String?): String? {
        if (first != null && isValidExternalSponsorUrl(first)) return first
        if (second != null && isValidExternalSponsorUrl(second)) return second
        return first ?: second
    }
}
