package au.com.alive905.radio.security

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import android.util.Log
import au.com.alive905.radio.BuildConfig
import okhttp3.ConnectionSpec
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.Locale

/**
 * Centralized security validation, transport hardening, and resource-bound enforcement
 * for Alive 90.5FM Android App.
 */
object SecurityPolicy {

    const val MAX_URL_LENGTH = 2048
    const val MAX_JSON_RESPONSE_BYTES: Long = 2L * 1024L * 1024L      // 2 MB max API JSON payload
    const val MAX_HTML_RESPONSE_BYTES: Long = 4L * 1024L * 1024L      // 4 MB max scraped HTML page
    const val MAX_IMAGE_DOWNLOAD_BYTES: Long = 8L * 1024L * 1024L     // 8 MB max single image file
    const val MAX_IMAGE_DIMENSION_PX = 8192                           // Prevent pixel-flood OOM bombs
    const val MAX_CACHED_JSON_FILE_BYTES: Long = 10L * 1024L * 1024L  // 10 MB max persisted cache JSON
    const val MAX_IMAGE_CACHE_BYTES: Long = 120L * 1024L * 1024L      // 120 MB max total disk image cache
    const val MAX_CACHED_IMAGE_COUNT = 600

    private val PHONE_ALLOWED_REGEX = Regex("^[0-9+()\\-\\s]{3,24}$")
    private val EMAIL_ALLOWED_REGEX = Regex("^[A-Za-z0-9._%+-]{1,64}@[A-Za-z0-9.-]{1,253}\\.[A-Za-z]{2,24}$")
    private val IPV4_REGEX = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")

    /**
     * Restricts OkHttp connections to Modern TLS (TLS 1.3 and strong AEAD TLS 1.2 cipher suites only).
     */
    fun hardenedTlsSpecs(): List<ConnectionSpec> = listOf(ConnectionSpec.MODERN_TLS)

    /**
     * Validates that [raw] is a syntactically valid, public `https://` URL with no embedded credentials,
     * no control characters, and no private/loopback/link-local SSRF host.
     */
    fun isSafePublicHttpsUrl(raw: String?, maxLength: Int = MAX_URL_LENGTH): Boolean {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty() || clean.length > maxLength) return false
        if (containsControlChars(clean)) return false
        val parsed = clean.toHttpUrlOrNull() ?: return false
        if (!parsed.isHttps) return false
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return false
        return isPublicRoutableHost(parsed.host)
    }

    /**
     * Validates an external web link (allows `https://` or `http://` ONLY for launching the user's
     * external browser, while still blocking credentials, control chars, and private/loopback hosts).
     */
    fun isSafeExternalWebUrl(raw: String?, maxLength: Int = MAX_URL_LENGTH): Boolean {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty() || clean.length > maxLength) return false
        if (containsControlChars(clean)) return false
        val parsed = clean.toHttpUrlOrNull() ?: return false
        if (parsed.scheme != "https" && parsed.scheme != "http") return false
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return false
        return isPublicRoutableHost(parsed.host)
    }

    /**
     * Upgrades an `http://` resource URL to `https://` and verifies it passes [isSafePublicHttpsUrl].
     * Used for in-app image & API fetches so cleartext traffic is never transmitted.
     */
    fun upgradeToSafeHttpsUrl(raw: String?): String? {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty() || clean.length > MAX_URL_LENGTH || containsControlChars(clean)) return null
        val candidate = when {
            clean.startsWith("https://", ignoreCase = true) -> clean
            clean.startsWith("http://", ignoreCase = true) -> "https://" + clean.substring(7)
            else -> return null
        }
        return candidate.takeIf { isSafePublicHttpsUrl(it) }
    }

    /**
     * Validates audio stream & on-demand clip URLs before loading them into ExoPlayer:
     * strictly enforces encrypted public `https://` URIs (blocks `file://`, `content://`, `http://`, and LAN SSRF).
     */
    fun isAllowedMediaUri(raw: String?): Boolean = isSafePublicHttpsUrl(raw)

    /**
     * Validates media URIs for ExoPlayer playback: accepts verified public `https://` URLs
     * as well as app-private temporary playback files strictly inside `cacheDir/omny_play_tmp`.
     */
    fun isAllowedMediaUri(raw: String?, context: Context): Boolean =
        isAllowedMediaUri(raw) || isAllowedPrivateTempMediaUri(raw, File(context.cacheDir, "omny_play_tmp"))

    internal fun isAllowedPrivateTempMediaUri(raw: String?, allowedTempDir: File): Boolean {
        val clean = raw?.trim().orEmpty()
        if (!clean.startsWith("file://")) return false
        val path = try {
            clean.toUri().path
        } catch (_: Throwable) {
            null
        } ?: return false
        val candidate = File(path)
        return isWithinDirectory(allowedTempDir, candidate) && candidate.isFile
    }

    /**
     * Builds a hardened external [Intent] strictly limited to safe schemes (`https`, `http`, `tel`, `sms`,
     * `mailto`, `geo`), preventing intent-injection, `file://`/`content://` leaks, and `javascript:` abuse.
     */
    fun buildSafeExternalIntent(rawUri: String, smsBody: String? = null): Intent? {
        val clean = rawUri.trim()
        if (clean.isEmpty() || clean.length > MAX_URL_LENGTH || containsControlChars(clean)) return null
        val lower = clean.lowercase(Locale.ENGLISH)

        return when {
            lower.startsWith("https://") || lower.startsWith("http://") -> {
                if (!isSafeExternalWebUrl(clean)) return null
                Intent(Intent.ACTION_VIEW, clean.toUri()).apply {
                    addCategory(Intent.CATEGORY_BROWSABLE)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            lower.startsWith("tel:") -> {
                val number = clean.substring(4).trim()
                if (!PHONE_ALLOWED_REGEX.matches(number)) return null
                Intent(Intent.ACTION_DIAL, "tel:$number".toUri()).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            lower.startsWith("sms:") -> {
                val number = clean.substring(4).trim()
                if (!PHONE_ALLOWED_REGEX.matches(number)) return null
                Intent(Intent.ACTION_SENDTO, "smsto:$number".toUri()).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    val safeBody = smsBody
                        ?.replace(Regex("[\\r\\n\\t]+"), " ")
                        ?.filter { it.code >= 0x20 && it.code != 0x7F }
                        ?.trim()
                        ?.take(280)
                    if (!safeBody.isNullOrEmpty()) {
                        putExtra("sms_body", safeBody)
                    }
                }
            }
            lower.startsWith("mailto:") -> {
                val address = clean.substring(7).substringBefore("?").trim()
                if (!EMAIL_ALLOWED_REGEX.matches(address)) return null
                Intent(Intent.ACTION_SENDTO, "mailto:$address".toUri()).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            lower.startsWith("geo:") -> {
                val geoBody = clean.substring(4)
                if (geoBody.isBlank() || geoBody.length > 256) return null
                Intent(Intent.ACTION_VIEW, clean.toUri()).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            else -> null
        }
    }

    /**
     * Reads an HTTP response body into UTF-8 text while enforcing a strict [maxBytes] ceiling
     * to prevent memory exhaustion (OOM / DoS) from oversized or malicious upstream responses.
     */
    fun readBoundedResponseBody(response: Response, maxBytes: Long): String {
        val body = response.body
        val contentLength = body.contentLength()
        if (contentLength > maxBytes) {
            error("Response exceeded safety cap ($contentLength > $maxBytes bytes)")
        }
        body.byteStream().use { input ->
            val out = ByteArrayOutputStream(
                if (contentLength in 1L..maxBytes) contentLength.toInt() else 8192
            )
            val buffer = ByteArray(8192)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    error("Streamed response exceeded safety cap ($maxBytes bytes)")
                }
                out.write(buffer, 0, read)
            }
            return out.toString(Charsets.UTF_8.name())
        }
    }

    /**
     * Copies an [InputStream] to [target] while enforcing [maxBytes] to protect device storage
     * against oversized/malicious payloads. Deletes partial file and returns `false` if exceeded.
     */
    fun copyBoundedToFile(input: InputStream, target: File, maxBytes: Long): Boolean {
        var exceeded = false
        return try {
            target.outputStream().use { output ->
                val buffer = ByteArray(8192)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) {
                        exceeded = true
                        break
                    }
                    output.write(buffer, 0, read)
                }
            }
            if (exceeded) {
                try {
                    target.delete()
                } catch (_: Throwable) {
                }
                false
            } else {
                true
            }
        } catch (_: Throwable) {
            try {
                target.delete()
            } catch (_: Throwable) {
            }
            false
        }
    }

    /**
     * Defense-in-depth canonical path check ensuring [candidate] stays strictly inside [parentDir].
     */
    fun isWithinDirectory(parentDir: File, candidate: File): Boolean {
        return runCatching {
            val basePath = parentDir.canonicalPath
            val targetPath = candidate.canonicalPath
            targetPath.startsWith("$basePath${File.separator}")
        }.getOrDefault(false)
    }

    fun logDebugWarning(tag: String, message: String) {
        if (BuildConfig.DEBUG) {
            Log.w(tag, message)
        }
    }

    fun logDebugError(tag: String, message: String, throwable: Throwable? = null) {
        if (BuildConfig.DEBUG) {
            if (throwable != null) {
                Log.e(tag, message, throwable)
            } else {
                Log.e(tag, message)
            }
        }
    }

    private fun containsControlChars(s: String): Boolean =
        s.any { it.code < 0x20 || it.code == 0x7F }

    private fun isPublicRoutableHost(rawHost: String): Boolean {
        val host = rawHost.trim().lowercase(Locale.ENGLISH).trim('[', ']')
        if (host.isEmpty() || !host.contains('.') && !host.contains(':')) return false
        if (host == "localhost" ||
            host.endsWith(".localhost") ||
            host.endsWith(".local") ||
            host.endsWith(".internal") ||
            host == "::1" ||
            host == "::" ||
            host == "0:0:0:0:0:0:0:1"
        ) {
            return false
        }
        // Reject private/link-local (fe80::/10)/ULA IPv6 ranges and IPv4-mapped IPv6 private ranges
        if (host.contains(':')) {
            if (host.startsWith("fe8") ||
                host.startsWith("fe9") ||
                host.startsWith("fea") ||
                host.startsWith("feb") ||
                host.startsWith("fc") ||
                host.startsWith("fd")
            ) {
                return false
            }
            if (host.startsWith("::ffff:")) {
                val mappedSuffix = host.removePrefix("::ffff:")
                val dotted = if (mappedSuffix.contains(':')) {
                    val parts = mappedSuffix.split(':')
                    if (parts.size == 2) {
                        val hi = parts[0].toIntOrNull(16)
                        val lo = parts[1].toIntOrNull(16)
                        if (hi != null && lo != null) {
                            "${(hi shr 8) and 0xFF}.${hi and 0xFF}.${(lo shr 8) and 0xFF}.${lo and 0xFF}"
                        } else {
                            ""
                        }
                    } else {
                        ""
                    }
                } else {
                    mappedSuffix
                }
                if (isPrivateOrInvalidIpv4(dotted)) return false
            }
        }
        // Reject loopback, RFC1918 private, link-local, and CGNAT IPv4 addresses
        return !(IPV4_REGEX.matches(host) && isPrivateOrInvalidIpv4(host))
    }

    private fun isPrivateOrInvalidIpv4(ipv4Host: String): Boolean {
        val ipv4 = IPV4_REGEX.matchEntire(ipv4Host) ?: return true
        val a = ipv4.groupValues[1].toIntOrNull() ?: return true
        val b = ipv4.groupValues[2].toIntOrNull() ?: return true
        val c = ipv4.groupValues[3].toIntOrNull() ?: return true
        val d = ipv4.groupValues[4].toIntOrNull() ?: return true
        return a !in 0..255 || b !in 0..255 || c !in 0..255 || d !in 0..255 || a == 0 ||
                a == 10 ||
                a == 127 ||
                (a == 169 && b == 254) ||
                (a == 172 && b in 16..31) ||
                (a == 192 && b == 168) ||
                (a == 100 && b in 64..127) ||
                a >= 224
    }
}
