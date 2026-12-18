package au.com.alive905.radio.data

import au.com.alive905.radio.security.SecurityPolicy
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

internal data class HtmlHeadingMatch(
    val text: String,
    val startOffset: Int,
    val endOffset: Int
)

internal data class HtmlImageMatch(
    val url: String,
    val alt: String,
    val offset: Int
)

internal inline fun <T> runCatchingCancellable(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (ce: CancellationException) {
    throw ce
} catch (t: Throwable) {
    Result.failure(t)
}

internal object HtmlParsingUtils {

    fun getJsonString(client: OkHttpClient, url: String): String {
        if (!SecurityPolicy.isSafePublicHttpsUrl(url)) error("Blocked unsafe JSON URL")
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "Alive905AndroidApp/1.0")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("HTTP ${response.code} fetching JSON endpoint")
            }
            return SecurityPolicy.readBoundedResponseBody(response, SecurityPolicy.MAX_JSON_RESPONSE_BYTES)
        }
    }

    fun getRawText(client: OkHttpClient, url: String): String {
        val safeUrl = SecurityPolicy.upgradeToSafeHttpsUrl(url) ?: error("Blocked unsafe HTML URL")
        val request = Request.Builder()
            .url(safeUrl)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36")
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("HTTP ${response.code} fetching webpage")
            }
            return SecurityPolicy.readBoundedResponseBody(response, SecurityPolicy.MAX_HTML_RESPONSE_BYTES)
        }
    }

    fun normalizeWpImageBase(url: String): String {
        val noQuery = url.substringBefore("?").substringBefore("#").lowercase(Locale.ENGLISH)
        val fileName = noQuery.substringAfterLast("/")
        val noExt = fileName.substringBeforeLast(".")
        return noExt
            .replace(Regex("-\\d{2,4}x\\d{2,4}$"), "")
            .replace(Regex("-scaled$"), "")
            .replace(Regex("-e\\d{10,}$"), "")
    }


    fun extractCandidateHeadings(html: String): List<HtmlHeadingMatch> {
        val regex = Regex("(?is)<(h[2-6])\\b[^>]*>(.*?)</\\1>")
        return buildList {
            regex.findAll(html).forEach { m ->
                val text = decodeHtmlEntities(m.groupValues[2].replace(Regex("<[^>]*>"), " "))
                    .replace(Regex("\\s+"), " ")
                    .trim()
                if (text.isNotEmpty() && text.length <= 80) {
                    add(
                        HtmlHeadingMatch(
                            text = text,
                            startOffset = m.range.first,
                            endOffset = m.range.last + 1
                        )
                    )
                }
            }
        }
    }


    fun normalizePageUrl(raw: String): String? {
        val decoded = decodeHtmlEntities(raw).trim()
        if (decoded.isEmpty()) return null
        val candidate = when {
            decoded.startsWith("https://", ignoreCase = true) -> decoded
            decoded.startsWith("http://", ignoreCase = true) ->
                if (decoded.contains("alive905.com.au", ignoreCase = true) ||
                    decoded.contains("omny.fm", ignoreCase = true) ||
                    decoded.contains("cbf.org.au", ignoreCase = true)
                ) {
                    "https://" + decoded.substringAfter("://")
                } else {
                    decoded
                }
            decoded.startsWith("//") -> "https:$decoded"
            decoded.startsWith("/") -> "https://www.alive905.com.au$decoded"
            else -> return null
        }
        return candidate.takeIf { SecurityPolicy.isSafeExternalWebUrl(it) }
    }

    fun normalizeImageUrl(raw: String): String? {
        val decoded = decodeHtmlEntities(raw).trim('"', '\'', ' ', '\t', '\n', '\r')
        if (decoded.isEmpty() || decoded.startsWith("data:", ignoreCase = true)) return null
        val absolute = when {
            decoded.startsWith("https://", ignoreCase = true) -> decoded
            decoded.startsWith("http://", ignoreCase = true) -> "https://" + decoded.substringAfter("://")
            decoded.startsWith("//") -> "https:$decoded"
            decoded.startsWith("/") -> "https://www.alive905.com.au$decoded"
            else -> return null
        }
        val encoded = absolute
            .replace(" ", "%20")
            .replace("[", "%5B")
            .replace("]", "%5D")
        return encoded.takeIf { SecurityPolicy.isSafePublicHttpsUrl(it) }
    }

    fun extractAllImagesWithPositions(html: String): List<HtmlImageMatch> {
        val results = mutableListOf<HtmlImageMatch>()
        val imgTagRegex = Regex("(?is)<img\\b[^>]*>")
        val altRegex = Regex("(?is)\\balt=[\"']([^\"']*)[\"']")

        imgTagRegex.findAll(html).forEach { m ->
            val tag = m.value
            val url = extractBestUrlFromImgTag(tag) ?: return@forEach
            val alt = altRegex.find(tag)?.groupValues?.getOrNull(1)
                ?.let { decodeHtmlEntities(it) }
                .orEmpty()
            results.add(HtmlImageMatch(url = url, alt = alt, offset = m.range.first))
        }

        val sourceTagRegex = Regex("(?is)<source\\b[^>]*>")
        sourceTagRegex.findAll(html).forEach { m ->
            val tag = m.value
            val srcsetMatch = Regex("(?is)\\b(?:data-lazy-srcset|data-srcset|srcset)=[\"']([^\"']+)[\"']").find(tag)
            val srcset = srcsetMatch?.groupValues?.getOrNull(1).orEmpty()
            val url = if (srcset.isNotBlank()) pickHighestResFromSrcset(srcset) else null
            if (url != null) {
                results.add(HtmlImageMatch(url = url, alt = "", offset = m.range.first))
            }
        }

        val bgRegex = Regex("(?is)background(?:-image)?\\s*:[^;]*?url\\(\\s*(?:&quot;|&#039;|[\"'])?([^\"')\\s&]+)(?:&quot;|&#039;|[\"'])?\\s*\\)")
        bgRegex.findAll(html).forEach { m ->
            val url = normalizeImageUrl(m.groupValues[1])
            if (url != null) {
                results.add(HtmlImageMatch(url = url, alt = "", offset = m.range.first))
            }
        }
        val dataBgRegex = Regex("(?is)\\bdata-(?:bg|background-image|lazy-bg)=[\"']([^\"']+)[\"']")
        dataBgRegex.findAll(html).forEach { m ->
            val url = normalizeImageUrl(m.groupValues[1])
            if (url != null) {
                results.add(HtmlImageMatch(url = url, alt = "", offset = m.range.first))
            }
        }

        val sorted = results.sortedBy { it.offset }
        val deduped = mutableListOf<HtmlImageMatch>()
        for (item in sorted) {
            val prev = deduped.lastOrNull()
            val isImmediateDuplicateTag = prev != null &&
                normalizeWpImageBase(prev.url) == normalizeWpImageBase(item.url) &&
                (item.offset - prev.offset) < 350
            if (isImmediateDuplicateTag) {
                // Keep whichever tag carried non-empty alt text
                if (prev.alt.isBlank() && item.alt.isNotBlank()) {
                    deduped[deduped.lastIndex] = prev.copy(alt = item.alt)
                }
            } else {
                deduped.add(item)
            }
        }
        return deduped
    }

    private fun extractBestUrlFromImgTag(imgTag: String): String? {
        val tinyThumbRegex = Regex("-\\d{1,3}x\\d{1,3}\\.(?:jpe?g|png|webp)$", RegexOption.IGNORE_CASE)
        val attrOrder = listOf(
            "data-orig-file", "data-large_image", "data-large-file", "data-medium-file",
            "data-full-url", "data-image", "data-src", "data-lazy-src", "data-litespeed-src",
            "data-original", "data-opt-src", "data-perfmatters-src", "data-src-webp", "src"
        )
        var fallbackTinyUrl: String? = null
        for (attr in attrOrder) {
            val m = Regex("(?is)\\b$attr=[\"']([^\"']+)[\"']").find(imgTag)
            val raw = m?.groupValues?.getOrNull(1).orEmpty()
            val candidate = normalizeImageUrl(raw)
            if (candidate != null &&
                !candidate.endsWith(".svg", ignoreCase = true) &&
                !candidate.endsWith(".gif", ignoreCase = true) &&
                !candidate.contains("placeholder", ignoreCase = true) &&
                !candidate.contains("1x1", ignoreCase = true)
            ) {
                val isTiny = tinyThumbRegex.containsMatchIn(candidate.substringBefore("?")) &&
                    (candidate.contains("150x150") || candidate.contains("100x100") || candidate.contains("80x80"))
                if (!isTiny) {
                    return candidate
                } else if (fallbackTinyUrl == null) {
                    fallbackTinyUrl = candidate
                }
            }
        }

        val srcsetMatch = Regex("(?is)\\b(?:data-lazy-srcset|data-srcset|srcset)=[\"']([^\"']+)[\"']").find(imgTag)
        val srcset = srcsetMatch?.groupValues?.getOrNull(1).orEmpty()
        if (srcset.isNotBlank()) {
            val bestFromSrcset = pickHighestResFromSrcset(srcset)
            if (bestFromSrcset != null) return bestFromSrcset
        }
        return fallbackTinyUrl
    }

    private fun pickHighestResFromSrcset(srcset: String): String? {
        val candidates = srcset.split(",").mapNotNull { entry ->
            val parts = entry.trim().split(Regex("\\s+"))
            val url = normalizeImageUrl(parts.firstOrNull().orEmpty()) ?: return@mapNotNull null
            val descriptor = parts.getOrNull(1)?.lowercase(Locale.ENGLISH).orEmpty()
            val widthScore = when {
                descriptor.endsWith("w") -> descriptor.removeSuffix("w").toIntOrNull() ?: 0
                descriptor.endsWith("x") -> ((descriptor.removeSuffix("x").toFloatOrNull() ?: 1f) * 600f).toInt()
                else -> 500
            }
            url to widthScore
        }
        if (candidates.isEmpty()) return null
        val ideal = candidates
            .filter { it.second in 300..1400 }
            .maxByOrNull { it.second }
        return (ideal ?: candidates.maxByOrNull { it.second })?.first
    }

    fun extractMetaContent(html: String, propertyName: String): String? {
        val escaped = Regex.escape(propertyName)
        val p1 = Regex("(?is)<meta[^>]+(?:property|name)=[\"']$escaped[\"'][^>]+content=[\"']([^\"']+)[\"']")
        val p2 = Regex("(?is)<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+(?:property|name)=[\"']$escaped[\"']")
        return (p1.find(html) ?: p2.find(html))?.groupValues?.getOrNull(1)?.trim()
    }

    fun isChromeImageUrl(url: String): Boolean {
        val lower = url.substringBefore("?").lowercase(Locale.ENGLISH)
        val fileName = lower.substringAfterLast("/")
        val isSocialIconFile = (fileName.contains("facebook") || fileName.contains("instagram") ||
            fileName.contains("youtube") || fileName.contains("twitter") || fileName.contains("tiktok") ||
            fileName.contains("spotify") || fileName.contains("omny")) &&
            (fileName.contains("icon") || fileName.contains("logo") || fileName.contains("badge") ||
                fileName.contains("button") || fileName.contains("social") || fileName.endsWith(".svg"))
        return lower.endsWith(".svg") ||
            lower.endsWith(".gif") ||
            lower.contains("alive-905-primary") ||
            lower.contains("alive905-logo") ||
            lower.contains("alive-logo") ||
            fileName.startsWith("logo") ||
            lower.contains("/logo-") ||
            lower.contains("favicon") ||
            lower.contains("site-icon") ||
            lower.contains("gravatar.com") ||
            lower.contains("emoji") ||
            lower.contains("wp-includes/") ||
            lower.contains("sponsor") ||
            lower.contains("donate") ||
            lower.contains("newsletter") ||
            lower.contains("apple-podcast") ||
            lower.contains("facebook.com/") ||
            lower.contains("instagram.com/") ||
            lower.contains("youtube.com/") ||
            isSocialIconFile ||
            Regex("(^|[-_/])cbf([-_/.]|$)").containsMatchIn(lower) ||
            lower.contains("cfb-logo") ||
            lower.contains("cfb_logo") ||
            lower.contains("community-broadcasting") ||
            lower.contains("community_broadcasting") ||
            lower.contains("placeholder") ||
            lower.contains("default_100") ||
            lower.contains("default_600") ||
            fileName.contains("1x1") ||
            Regex("(^|[^a-z0-9])(money|cash|currency|dollar|banknote|coin|piggy)([^a-z0-9]|$)").containsMatchIn(fileName)
    }

    fun decodeHtmlEntities(raw: String): String {
        var decoded = raw
            .replace("&amp;", "&")
            .replace("&#038;", "&")
            .replace("&quot;", "\"")
            .replace("&#8217;", "'")
            .replace("&#8216;", "'")
            .replace("&#8220;", "\"")
            .replace("&#8221;", "\"")
            .replace("&apos;", "'")
            .replace("&#039;", "'")
            .replace("&nbsp;", " ")
            .replace("&ndash;", "–")
            .replace("&mdash;", "—")
        if (decoded.contains("&#")) {
            decoded = Regex("&#(\\d{1,7});").replace(decoded) { m ->
                val cp = m.groupValues[1].toIntOrNull()
                if (cp != null && Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else m.value
            }
            decoded = Regex("&#[xX]([0-9a-fA-F]{1,6});").replace(decoded) { m ->
                val cp = m.groupValues[1].toIntOrNull(16)
                if (cp != null && Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else m.value
            }
        }
        return decoded
    }


    fun JSONObject.optShowType(): String {
        val candidateKeys = listOf(
            "genre", "genres", "category", "categories",
            "show_type", "showType", "program_type", "programType",
            "type", "format", "style", "tags"
        )
        for (key in candidateKeys) {
            if (!has(key) || isNull(key)) continue
            val raw = opt(key) ?: continue
            when (raw) {
                is String -> {
                    val trimmed = raw.trim()
                    if (trimmed.isNotEmpty() && trimmed != "false" && trimmed != "null") {
                        return trimmed
                    }
                }
                is JSONArray -> {
                    val labels = buildList {
                        for (i in 0 until raw.length()) {
                            when (val elem = raw.opt(i)) {
                                is String -> elem.trim().takeIf { it.isNotEmpty() }?.let { add(it) }
                                is JSONObject -> elem.optStringFirst("name", "title", "label", "genre", "category")
                                    .takeIf { it.isNotEmpty() }
                                    ?.let { add(it) }
                            }
                        }
                    }.distinct()
                    if (labels.isNotEmpty()) {
                        return labels.take(2).joinToString(" • ")
                    }
                }
                is JSONObject -> {
                    val label = raw.optStringFirst("name", "title", "label", "genre", "category")
                    if (label.isNotEmpty()) return label
                }
            }
        }
        return ""
    }

    fun JSONObject.optStringFirst(vararg keys: String): String {
        for (key in keys) {
            if (has(key) && !isNull(key)) {
                val value = optString(key, "").trim()
                if (value.isNotEmpty() && value != "false" && value != "null") {
                    return value
                }
            }
        }
        return ""
    }


}
