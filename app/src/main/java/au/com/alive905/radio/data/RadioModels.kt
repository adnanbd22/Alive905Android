package au.com.alive905.radio.data

import java.text.Normalizer
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

object RadioEndpoints {
    const val STREAM_URL =
        "https://playerservices.streamtheworld.com/api/livestream-redirect/2CCRAAC.aac?dist=2ccrwebsite"
    const val STATION_NOW_URL =
        "https://www.alive905.com.au/wp-json/metaradio/v1/stationnow?station=alive-905"
    const val STATION_GUIDE_URL =
        "https://www.alive905.com.au/wp-json/metaradio/v1/stationguide?station=alive-905"
    const val WP_API_BASE = "https://www.alive905.com.au/wp-json/wp/v2"
    const val SITE_HOME_URL = "https://www.alive905.com.au/"
    const val SHOWS_DIRECTORY_URL = "https://www.alive905.com.au/alive-905fm-shows/"
    const val SONG_HISTORY_URL = "https://www.alive905.com.au/song-history-alive-90-5fm/"
    const val SPONSORS_PAGE_URL = "https://www.alive905.com.au/sponsor/"
    const val SOCIAL_MEDIA_URL = "https://www.alive905.com.au/about/socialmedia/"
    const val VOLUNTEER_URL = "https://www.alive905.com.au/get-involved/volunteer-with-alive905/"
    const val DONATE_URL = "https://www.alive905.com.au/donate/donate-fallback/"
    const val PROCEDURE_POLICY_URL = "https://www.alive905.com.au/about/policies-procedures/"
    const val PRIVACY_STATEMENT_URL = "https://www.alive905.com.au/about/privacy/"
    const val TERMS_OF_SERVICE_URL = "https://www.alive905.com.au/about/terms/"
    const val OMNY_ORG_ID = "915d7711-3423-491a-a27b-aced00878912"
    const val OMNY_API_ROOT = "https://api.omny.fm"
    const val OMNY_API_BASE = "$OMNY_API_ROOT/orgs/$OMNY_ORG_ID"
    const val AUDIOMETA_API_BASE = "https://api.audiometa.io/v1"
}

enum class BroadcastMode {
    SONG_PLAYING,
    PRESENTER_TALKING
}

data class TrackInfo(
    val title: String,
    val artist: String,
    val album: String = "",
    val time: String = "",
    val rawTime: String = "",
    val token: String = "",
    val artworkUrl: String? = null,
    val startInstantEpochMs: Long? = null,
    val durationMs: Long? = null
)

data class DiagnosticsReport(
    val checkedAtEpochMs: Long,
    val httpCode: Int?,
    val latencyMs: Long,
    val cloudflareMitigated: Boolean,
    val metaRadioOutageSuspected: Boolean,
    val statusSummary: String,
    val cloudflareDetail: String,
    val parsedShowName: String,
    val parsedTrackSummary: String,
    val playerState: String,
    val lastPlayerError: String? = null,
    val cachedImageCount: Int = 0,
    val downloadedEpisodeCount: Int = 0,
    val downloadedBytes: Long = 0L,
    val audioStreamReachability: String = "Not tested"
)

data class QueuedEpisodeItem(
    val clip: OmnyClipInfo,
    val showId: String,
    val showName: String,
    val addedAtEpochMs: Long = System.currentTimeMillis()
)

data class SavedSongEntry(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val artworkUrl: String? = null,
    val showName: String = "",
    val savedAtEpochMs: Long = System.currentTimeMillis()
) {
    companion object {
        fun keyFor(title: String, artist: String): String {
            val t = ScheduleMatcher.normalizeTitle(title)
            val a = ScheduleMatcher.normalizeTitle(artist)
            return "$a|$t"
        }
    }
}


data class ListeningStats(
    val totalListeningSeconds: Long = 0L,
    val liveListeningSeconds: Long = 0L,
    val onDemandListeningSeconds: Long = 0L,
    val showListeningSeconds: Map<String, Long> = emptyMap(),
    val completedEpisodesCount: Int = 0
) {
    fun formattedDuration(seconds: Long = totalListeningSeconds): String {
        val safe = seconds.coerceAtLeast(0L)
        val hours = safe / 3600L
        val mins = (safe % 3600L) / 60L
        return when {
            hours > 0L && mins > 0L -> "${hours}h ${mins}m"
            hours > 0L -> "${hours}h"
            mins > 0L -> "${mins}m"
            safe > 0L -> "< 1m"
            else -> "0m"
        }
    }

    fun topShows(limit: Int = 5): List<Pair<String, Long>> =
        showListeningSeconds.entries
            .filter { it.key.isNotBlank() && it.value > 0L }
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key to it.value }
}

data class WakeUpAlarmConfig(
    val enabled: Boolean = false,
    val hour: Int = 7,
    val minute: Int = 0,
    val daysOfWeek: Set<Int> = setOf(1, 2, 3, 4, 5), // ISO 1=Mon..7=Sun
    val label: String = "Wake Up to Alive 90.5FM",
    val snoozeMinutes: Int = 9
) {
    fun formattedTime(): String {
        val h12 = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        val amPm = if (hour < 12) "AM" else "PM"
        return String.format(Locale.ENGLISH, "%d:%02d %s", h12, minute, amPm)
    }

    fun formattedDaysSummary(): String {
        val sorted = daysOfWeek.filter { it in 1..7 }.sorted()
        return when {
            sorted.isEmpty() -> "Once (next occurrence)"
            sorted == listOf(1, 2, 3, 4, 5, 6, 7) -> "Every day"
            sorted == listOf(1, 2, 3, 4, 5) -> "Weekdays"
            sorted == listOf(6, 7) -> "Weekends"
            else -> {
                val labels = mapOf(1 to "Mon", 2 to "Tue", 3 to "Wed", 4 to "Thu", 5 to "Fri", 6 to "Sat", 7 to "Sun")
                sorted.mapNotNull { labels[it] }.joinToString(", ")
            }
        }
    }
}

enum class ShowCategoryGroup {
    MUSIC,
    BREAKFAST,
    DRIVE,
    CULTURAL,
    TALK,
    WELLBEING,
    YOUTH,
    SPORTS,
    COMMUNITY
}

data class PresenterInfo(
    val id: String = "",
    val name: String,
    val bio: String = "",
    val photoUrl: String? = null,
    val photos: List<String> = emptyList()
) {
    val allPhotos: List<String>
        get() = (listOfNotNull(photoUrl) + photos)
            .map { it.trim() }
            .filter { it.startsWith("http") }
            .distinct()
}

data class ShowScheduleSlot(
    val day: String,
    val startTime: String = "",
    val endTime: String = ""
) {
    fun formattedLabel(): String {
        val start = ScheduleMatcher.formatTo12HourTime(startTime).ifBlank { startTime }
        val end = ScheduleMatcher.formatTo12HourTime(endTime).ifBlank { endTime }
        val timeRange = listOf(start, end).filter { it.isNotBlank() }.joinToString(" – ")
        return if (timeRange.isNotBlank()) "${day.take(3)} • $timeRange" else day
    }
}

data class GroupedScheduleSlot(
    val dayRangeLabel: String,
    val daysOfWeek: List<DayOfWeek> = emptyList(),
    val startTime: String = "",
    val endTime: String = ""
) {
    fun formattedLabel(): String {
        val start = ScheduleMatcher.formatTo12HourTime(startTime).ifBlank { startTime.trim() }
        val end = ScheduleMatcher.formatTo12HourTime(endTime).ifBlank { endTime.trim() }
        val timeRange = listOf(start, end).filter { it.isNotBlank() }.joinToString(" – ")
        return when {
            dayRangeLabel.isNotBlank() && timeRange.isNotBlank() -> "$dayRangeLabel • $timeRange"
            dayRangeLabel.isNotBlank() -> dayRangeLabel
            else -> timeRange
        }
    }
}

data class OmnyShowSummary(
    val id: String,
    val slug: String,
    val name: String,
    val publishedUrl: String,
    val artworkUrl: String? = null
)

data class OmnyClipInfo(
    val id: String,
    val title: String,
    val description: String = "",
    val audioUrl: String,
    val imageUrl: String? = null,
    val publishedUtc: String = "",
    val durationSeconds: Double = 0.0,
    val clipUrl: String? = null
) {
    fun displayTitleForShow(showName: String): String =
        OmnyClipTitleFormatter.format(rawTitle = title, showName = showName)

    fun meaningfulDescriptionForShow(showName: String): String? =
        OmnyClipTitleFormatter.meaningfulDescriptionOrNull(
            rawDescription = description,
            showName = showName
        )
}

object OmnyClipTitleFormatter {

    private const val MONTHS_PATTERN =
        "(?:jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|" +
            "jul(?:y)?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)"
    private const val OPTIONAL_WEEKDAY =
        "(?:\\b(?:mon|tue(?:s)?|wed(?:nes)?|thu(?:rs)?|fri|sat(?:ur)?|sun)(?:day)?\\.?,?\\s+)?"

    private val AUDIO_EXT_REGEX = Regex("(?i)\\.(?:mp3|m4a|aac|wav|ogg|flac|mp4)$")
    private val DATE_REGEXES = listOf(
        Regex("(?i)$OPTIONAL_WEEKDAY(?<!\\d)(?:19|20)\\d{2}\\s*[-/.]\\s*\\d{1,2}\\s*[-/.]\\s*\\d{1,2}(?!\\d)"),
        Regex("(?i)$OPTIONAL_WEEKDAY(?<!\\d)\\d{1,2}\\s*[-/.]\\s*\\d{1,2}\\s*[-/.]\\s*(?:(?:19|20)\\d{2}|\\d{2})(?!\\d)"),
        Regex("(?<!\\d)(?:(?:19|20)\\d{2}(?:0[1-9]|1[0-2])(?:0[1-9]|[12]\\d|3[01])|(?:0[1-9]|[12]\\d|3[01])(?:0[1-9]|1[0-2])(?:19|20)\\d{2})(?!\\d)"),
        Regex("(?i)$OPTIONAL_WEEKDAY\\b\\d{1,2}(?:st|nd|rd|th)?(?:\\s+of)?\\s+$MONTHS_PATTERN\\.?(?:,?\\s+(?:(?:19|20)\\d{2}|\\d{2}))?\\b"),
        Regex("(?i)$OPTIONAL_WEEKDAY\\b$MONTHS_PATTERN\\.?\\s+\\d{1,2}(?:st|nd|rd|th)?(?:,?\\s+(?:(?:19|20)\\d{2}|\\d{2}))?\\b"),
        Regex("(?i)$OPTIONAL_WEEKDAY\\b$MONTHS_PATTERN\\.?,?\\s+(?:19|20)\\d{2}\\b")
    )
    private val TIME_STAMP_REGEX = Regex("(?i)(?<!\\d)\\d{1,2}:\\d{2}(?::\\d{2})?(?:\\s*[ap]m)?\\b")
    private val EMPTY_PARENS_REGEX = Regex("\\(\\s*[-–—:,/|]*\\s*\\)")
    private val EMPTY_BRACKETS_REGEX = Regex("\\[\\s*[-–—:,/|]*\\s*]")
    private val REPEATED_SEP_REGEX = Regex("\\s*[-–—:|/]\\s*(?:[-–—:|/]\\s*)+")
    private val LEADING_GENERIC_REGEX = Regex("(?i)^(?:podcast|alive\\s*90\\.?5\\s*(?:fm)?)\\s*[-–—:|/,]*\\s*")
    private val TRAILING_GENERIC_REGEX = Regex("(?i)\\s*[-–—:|/,]*\\s*(?:podcast|alive\\s*90\\.?5\\s*(?:fm)?)$")
    private val OMNY_PRIVACY_FOOTER_REGEX = Regex("(?i)\\s*see\\s+omnystudio\\.com/listener\\s+for\\s+privacy\\s+information\\.?\\s*")
    private val HTML_TAG_REGEX = Regex("<[^>]*>")
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9]")
    private val MULTI_SPACE_REGEX = Regex("\\s+")
    private const val TRIM_EDGE_CHARS = " -–—:|/,."

    private val GENERIC_DESC_STOPWORDS = setOf(
        "show", "podcast", "episode", "ep", "clip", "broadcast", "live",
        "on", "at", "with", "for", "from", "the", "a", "an", "and", "of", "in", "by",
        "mon", "monday", "tue", "tues", "tuesday", "wed", "wednesday",
        "thu", "thur", "thurs", "thursday", "fri", "friday", "sat", "saturday", "sun", "sunday"
    )

    private val STATION_BOILERPLATE_PHRASES = listOf(
        "your sound your community",
        "alive 90 5fm",
        "alive 90 5 fm",
        "alive 90 5",
        "alive 905fm",
        "alive 905",
        "community radio"
    )

    /**
     * Cleans an Omny Studio clip title by stripping audio file extensions, embedded dates,
     * timestamps, and leftover empty punctuation while keeping the episode's actual title intact.
     * Falls back to [showName] only when nothing meaningful remains (or when the cleaned title
     * is an unspaced concatenation of [showName], e.g. `SundaySportsRoundup`).
     */
    fun format(rawTitle: String, showName: String): String {
        val cleanShow = showName.trim()
        var working = AUDIO_EXT_REGEX.replace(rawTitle.trim(), "").replace('_', ' ')
        for (rx in DATE_REGEXES) {
            working = rx.replace(working, " ")
        }
        working = TIME_STAMP_REGEX.replace(working, " ")
        working = EMPTY_PARENS_REGEX.replace(working, " ")
        working = EMPTY_BRACKETS_REGEX.replace(working, " ")
        working = REPEATED_SEP_REGEX.replace(working, " - ")
        working = MULTI_SPACE_REGEX.replace(working, " ").trim { it in TRIM_EDGE_CHARS }
        working = LEADING_GENERIC_REGEX.replace(working, "")
        working = TRAILING_GENERIC_REGEX.replace(working, "")
        working = MULTI_SPACE_REGEX.replace(working, " ").trim { it in TRIM_EDGE_CHARS }

        if (working.isBlank()) {
            return cleanShow.ifBlank { rawTitle.trim() }
        }
        if (cleanShow.isNotEmpty()) {
            val compactWorking = NON_ALNUM_REGEX.replace(working.lowercase(Locale.ENGLISH), "")
            val compactShow = NON_ALNUM_REGEX.replace(cleanShow.lowercase(Locale.ENGLISH), "")
            if (compactWorking.isNotEmpty() && compactWorking == compactShow && !working.contains(' ') && cleanShow.contains(' ')) {
                return cleanShow
            }
        }
        return working
    }

    /**
     * Returns a cleaned episode description only when [rawDescription] contains real content
     * beyond the show name, broadcast date/time, station boilerplate, and Omny privacy footer.
     * Returns `null` when the description is blank or just repeats the show name and date.
     */
    fun meaningfulDescriptionOrNull(rawDescription: String, showName: String): String? {
        val strippedFooter = OMNY_PRIVACY_FOOTER_REGEX.replace(
            HTML_TAG_REGEX.replace(rawDescription, " "),
            " "
        )
        val cleaned = MULTI_SPACE_REGEX.replace(strippedFooter, " ").trim()
        if (cleaned.isEmpty()) return null

        var test = cleaned
        for (rx in DATE_REGEXES) {
            test = rx.replace(test, " ")
        }
        test = TIME_STAMP_REGEX.replace(test, " ")
        test = EMPTY_PARENS_REGEX.replace(test, " ")
        test = EMPTY_BRACKETS_REGEX.replace(test, " ")

        var normTest = ScheduleMatcher.normalizeTitle(test)
        val showNorm = ScheduleMatcher.normalizeTitle(showName)
        val showCore = showNorm.removePrefix("the ").removeSuffix(" show").trim()
        if (showNorm.isNotEmpty()) {
            normTest = normTest.replace(showNorm, " ")
        }
        if (showCore.length >= 3 && showCore != showNorm) {
            normTest = normTest.replace(showCore, " ")
        }
        for (phrase in STATION_BOILERPLATE_PHRASES) {
            normTest = normTest.replace(phrase, " ")
        }

        val meaningfulTokens = normTest
            .split(" ")
            .filter { token ->
                token.isNotBlank() &&
                    token !in GENERIC_DESC_STOPWORDS &&
                    !(token.length == 4 && (token.startsWith("19") || token.startsWith("20")) && token.all { it.isDigit() }) &&
                    !(token.length <= 2 && token.all { it.isDigit() })
            }

        val remainingChars = meaningfulTokens.sumOf { it.length }
        return if (meaningfulTokens.isEmpty() || remainingChars < 3) null else cleaned
    }
}

data class ResolvedOmnyShow(
    val programId: String? = null,
    val slug: String,
    val publishedUrl: String
)

data class OmnyShowClipsResult(
    val showSlug: String,
    val omnyPageUrl: String,
    val clips: List<OmnyClipInfo>,
    val programId: String? = null,
    val nextCursor: String? = null,
    val totalCount: Int? = null,
    val hasMore: Boolean = false
)

enum class SocialPlatform {
    FACEBOOK,
    INSTAGRAM,
    YOUTUBE,
    TIKTOK,
    LINKEDIN,
    TWITTER_X
}

data class SocialLinkItem(
    val platform: SocialPlatform,
    val label: String,
    val url: String
)

data class SponsorItem(
    val name: String,
    val url: String? = null,
    val logoUrl: String? = null,
    val logoAspectRatio: Float? = null
)

data class StationExtrasData(
    val socialLinks: List<SocialLinkItem>,
    val sponsors: List<SponsorItem>
)

data class ProgramCatalogItem(
    val id: String,
    val programId: String = "",
    val name: String,
    val showType: String = "",
    val hasFeedShowType: Boolean = false,
    val description: String = "",
    val imageUrl: String? = null,
    val url: String? = null,
    val scheduleSlots: List<ShowScheduleSlot> = emptyList(),
    val presenters: List<PresenterInfo> = emptyList(),
    val omnyProgramId: String? = null,
    val omnyShowSlug: String? = null,
    val omnyShowUrl: String? = null,
    val detailsFetched: Boolean = false
)

data class ProgramInfo(
    val programId: String = "",
    val name: String,
    val showType: String = "",
    val hasFeedShowType: Boolean = false,
    val presenter: String = "",
    val presenters: List<PresenterInfo> = emptyList(),
    val startTime: String = "",
    val endTime: String = "",
    val description: String = "",
    val imageUrl: String? = null,
    val url: String? = null
)

object ShowTypeResolver {

    // Known Alive 90.5FM weekly show types (fallback when MetaRadio feed omits genre/category)
    private val knownShowTypes: Map<String, String> = mapOf(
        "music overnight" to "Music • 70s to Now",
        "your sound your community" to "Community Mix",
        "monday breakfast show" to "Breakfast",
        "tuesday breakfast show" to "Breakfast",
        "wednesday breakfast show" to "Breakfast",
        "thursday breakfast show" to "Breakfast",
        "friday breakfast show" to "Breakfast",
        "monday drive" to "Drive",
        "tuesday drive" to "Drive",
        "wednesday drive" to "Drive",
        "thursday drive" to "Drive",
        "friday drive" to "Drive",
        "be u" to "Talk & Community",
        "speak your truth" to "Talk & Community",
        "healing and guidance" to "Wellbeing & Lifestyle",
        "ubuntu ngatikurukure" to "Cultural • Tshona",
        "rock n roll smorgasbord" to "Music • Rock 'n Roll",
        "psychics on radio angels on air" to "Lifestyle",
        "psychics on radio" to "Lifestyle",
        "your attention please" to "Talk & Community",
        "conversando con luisa" to "Cultural & Talk",
        "the radio show with biagio" to "Talk",
        "pick n mix" to "Music & Variety",
        "disco nights" to "Music • Disco",
        "6 o clock swill" to "Music • Pop & Rock",
        "the australian spectrum show" to "Music • Australian",
        "australian blues roots showcase" to "Music • Blues & Roots",
        "australian blues and roots showcase" to "Music • Blues & Roots",
        "journeys" to "Wellbeing",
        "journeys the road to wholeness from inside and out" to "Wellbeing",
        "pinoy ako" to "Cultural • Tagalog",
        "over the hump" to "Talk",
        "the music diaries" to "Youth",
        "savinudi" to "Cultural & Community",
        "hit mix" to "Music",
        "the urban kick off" to "Music • R&B & Hip-Hop",
        "australian music is bloody great" to "Music • Australian",
        "doof nights" to "Music • House & Techno",
        "chinese songs aussie stories" to "Cultural • Cantonese & Mandarin",
        "out of africa" to "Cultural & Music",
        "we get around show" to "Talk & Lifestyle",
        "it s now time australia" to "Talk & Community",
        "its now time australia" to "Talk & Community",
        "love knots" to "Talk",
        "propbiz show" to "Talk • Property & Business",
        "the real life edit" to "Talk & Lifestyle",
        "the busy mums radio show" to "Talk",
        "joeun achimimnida" to "Cultural • Korean",
        "the rv show" to "Talk",
        "voices alive" to "Talk",
        "the pass" to "Music • Pop & Rock",
        "air kokooo" to "Cultural • Cook Island Maori",
        "thank god it s friday" to "Music • Jazz",
        "thank god its friday" to "Music • Jazz",
        "jukebox jive" to "Music • Retro",
        "early am attitude" to "Music • Smooth Jazz",
        "positive energy show" to "Talk & Music",
        "teenage dream" to "Youth",
        "the turning point" to "Wellbeing",
        "lankan fusion" to "Cultural • Sri Lankan",
        "india connect" to "Cultural • Indian",
        "the australian echo for the forgotten samoans" to "Cultural • Samoan",
        "afghanistan australia radio" to "Cultural • Afghan",
        "hrvati zajedno" to "Cultural • Croatian",
        "night moves" to "Music • Jazz",
        "hora latina" to "Cultural • Latin",
        "beyond the pit" to "Music • Heavy Metal",
        "one story" to "Talk",
        "the brad kiara show" to "Talk",
        "the brad and kiara show" to "Talk",
        "youth vision" to "Youth",
        "vietaus rhythms" to "Cultural • Vietnamese",
        "un tocco d italia" to "Cultural • Italian",
        "keeping jazz alive" to "Music • Jazz",
        "sunday sports roundup" to "Sports",
        "the small picture" to "Talk & Community",
        "parenting growthcast" to "Talk",
        "discovering your multiple intelligences" to "Cultural • Cantonese & Mandarin",
        "the vybin lounge" to "Music • R&B & Hip-Hop",
        "the good report" to "Talk & Community"
    )

    fun resolve(name: String, description: String = "", rawFeedType: String = ""): String {
        val cleanedFeed = cleanFeedType(rawFeedType)
        if (cleanedFeed.isNotEmpty()) return cleanedFeed

        val normName = ScheduleMatcher.normalizeTitle(name)
        knownShowTypes[normName]?.let { return it }

        // Partial match against known show catalog (handles minor punctuation/subtitle differences)
        if (normName.length >= 5) {
            knownShowTypes.entries.firstOrNull { entry ->
                entry.key.length >= 5 && (normName.contains(entry.key) || entry.key.contains(normName))
            }?.let { return it.value }
        }

        // Keyword classification across show title and description
        val combined = "$normName ${ScheduleMatcher.normalizeTitle(description)}"
        return when {
            combined.contains("breakfast") -> "Breakfast"
            combined.contains("drive") -> "Drive"
            combined.contains("sport") || combined.contains("football") || combined.contains("rugby") ||
                combined.contains("cricket") -> "Sports"
            combined.contains("youth") || combined.contains("teen") -> "Youth"
            combined.contains("heavy metal") || combined.contains("metal") -> "Music • Heavy Metal"
            combined.contains("smooth jazz") -> "Music • Smooth Jazz"
            combined.contains("jazz") -> "Music • Jazz"
            combined.contains("blues") || combined.contains("roots") -> "Music • Blues & Roots"
            combined.contains("rock n roll") || combined.contains("rockabilly") -> "Music • Rock 'n Roll"
            combined.contains("hip hop") || combined.contains("r b") || combined.contains("rnb") ||
                combined.contains("urban") -> "Music • R&B & Hip-Hop"
            combined.contains("house") || combined.contains("techno") || combined.contains("edm") ->
                "Music • House & Techno"
            combined.contains("disco") -> "Music • Disco"
            combined.contains("country music") -> "Music • Country"
            combined.contains("australian music") || combined.contains("aussie music") ->
                "Music • Australian"
            combined.contains("pop") || combined.contains("rock") || combined.contains("hits") ||
                combined.contains("jukebox") || combined.contains("retro") -> "Music"
            combined.contains("wellbeing") || combined.contains("wellness") ||
                combined.contains("healing") || combined.contains("mindfulness") -> "Wellbeing"
            combined.contains("multicultural") || combined.contains("cultural") ||
                combined.contains("mandarin") || combined.contains("cantonese") ||
                combined.contains("tagalog") || combined.contains("italian") ||
                combined.contains("croatian") || combined.contains("korean") ||
                combined.contains("vietnamese") || combined.contains("hindi") ||
                combined.contains("indian") || combined.contains("samoan") ||
                combined.contains("latin") || combined.contains("african") -> "Cultural"
            combined.contains("business") || combined.contains("property") -> "Talk • Business"
            combined.contains("talk") || combined.contains("interview") ||
                combined.contains("discussion") || combined.contains("community news") -> "Talk & Community"
            combined.contains("music") || combined.contains("songs") -> "Music"
            else -> "Community Radio"
        }
    }

    fun categoryGroup(showType: String): ShowCategoryGroup {
        val lower = showType.lowercase(Locale.ENGLISH)
        return when {
            lower.contains("breakfast") -> ShowCategoryGroup.BREAKFAST
            lower.contains("drive") -> ShowCategoryGroup.DRIVE
            lower.contains("sport") -> ShowCategoryGroup.SPORTS
            lower.contains("youth") -> ShowCategoryGroup.YOUTH
            lower.contains("cultural") || lower.contains("multicultural") ||
                lower.contains("language") -> ShowCategoryGroup.CULTURAL
            lower.contains("wellbeing") || lower.contains("wellness") ||
                lower.contains("lifestyle") -> ShowCategoryGroup.WELLBEING
            lower.contains("music") || lower.contains("jazz") || lower.contains("rock") ||
                lower.contains("disco") || lower.contains("metal") || lower.contains("blues") ||
                lower.contains("hip-hop") || lower.contains("techno") ||
                lower.contains("retro") -> ShowCategoryGroup.MUSIC
            lower.contains("talk") || lower.contains("business") -> ShowCategoryGroup.TALK
            else -> ShowCategoryGroup.COMMUNITY
        }
    }

    private fun cleanFeedType(raw: String): String {
        val stripped = raw
            .replace(Regex("<[^>]*>"), "")
            .replace("&amp;", "&")
            .replace("&#038;", "&")
            .replace("&#8217;", "'")
            .replace("&apos;", "'")
            .trim()
        if (stripped.isEmpty()) return ""
        val lower = stripped.lowercase(Locale.ENGLISH)
        if (lower in setOf("program", "show", "default", "general", "uncategorized", "none", "null", "false")) {
            return ""
        }
        return stripped
    }
}

data class StationNowData(
    val nowTrack: TrackInfo?,
    val recentTracks: List<TrackInfo>,
    val currentProgram: ProgramInfo?,
    val nextProgram: ProgramInfo?
)

internal data class TrackMetadataLookupResult(
    val artworkUrl: String?,
    val albumName: String?,
    val durationMs: Long?
)

object ScheduleMatcher {

    val sydneyZone: ZoneId = ZoneId.of("Australia/Sydney")

    fun currentSydneyDayName(): String =
        LocalDate.now(sydneyZone).dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

    fun findScheduledOnAirShow(
        guideByDay: Map<String, List<ProgramInfo>>,
        nowSydney: ZonedDateTime = ZonedDateTime.now(sydneyZone)
    ): ProgramInfo? {
        if (guideByDay.isEmpty()) return null
        val today = nowSydney.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        val nowTime = nowSydney.toLocalTime()
        val shows = guideByDay[today].orEmpty()
        if (shows.isNotEmpty()) {
            shows.firstOrNull { show ->
                val start = parseLocalTime(show.startTime)
                val end = parseLocalTime(show.endTime)
                start != null && end != null && isTimeInRange(nowTime, start, end)
            }?.let { return it }

            val parsedStarts = shows.map { parseLocalTime(it.startTime) }
            for (i in shows.indices) {
                val start = parsedStarts[i] ?: continue
                val nextStart = parsedStarts.getOrNull(i + 1) ?: LocalTime.MIDNIGHT
                if (isTimeInRange(nowTime, start, nextStart)) {
                    return shows[i]
                }
            }
        }

        // Midnight-wrap fallback: check yesterday's late-night shows extending past 00:00 (e.g. 22:00 - 01:00)
        val yesterday = nowSydney.minusDays(1).dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        val yesterdayShows = guideByDay[yesterday].orEmpty()
        yesterdayShows.firstOrNull { show ->
            val start = parseLocalTime(show.startTime)
            val end = parseLocalTime(show.endTime)
            start != null && end != null && start != end && !end.isAfter(start) && nowTime.isBefore(end)
        }?.let { return it }

        return null
    }

    /**
     * Finds the index of the currently On-Air show in [shows] for [selectedDay].
     * Returns -1 if [selectedDay] is not today (Sydney time) or no show matches.
     */
    fun findOnAirShowIndex(
        selectedDay: String,
        shows: List<ProgramInfo>,
        currentProgram: ProgramInfo?
    ): Int {
        if (shows.isEmpty()) return -1
        if (!selectedDay.equals(currentSydneyDayName(), ignoreCase = true)) return -1

        // 1. Exact programId match from MetaRadio stationnow -> program_now
        val liveId = currentProgram?.programId?.trim().orEmpty()
        if (liveId.isNotEmpty()) {
            val byId = shows.indexOfFirst {
                it.programId.isNotEmpty() && it.programId.equals(liveId, ignoreCase = true)
            }
            if (byId >= 0) return byId
        }

        // 2. Normalized show title match from MetaRadio program_now
        val liveNameNorm = normalizeTitle(currentProgram?.name.orEmpty())
        if (liveNameNorm.isNotEmpty()) {
            val exactName = shows.indexOfFirst { normalizeTitle(it.name) == liveNameNorm }
            if (exactName >= 0) return exactName

            val partialName = shows.indexOfFirst { show ->
                val showNorm = normalizeTitle(show.name)
                showNorm.isNotEmpty() &&
                    minOf(showNorm.length, liveNameNorm.length) >= 5 && (
                    showNorm.contains(liveNameNorm) || liveNameNorm.contains(showNorm)
                )
            }
            if (partialName >= 0) return partialName
        }

        // 3. Fallback: match by Sydney broadcast time window (startTime to endTime)
        val nowTime = LocalTime.now(sydneyZone)
        shows.forEachIndexed { index, show ->
            val start = parseLocalTime(show.startTime)
            val end = parseLocalTime(show.endTime)
            if (start != null && end != null && isTimeInRange(nowTime, start, end)) {
                return index
            }
        }

        // 4. Secondary time fallback: if endTime is omitted, infer end from next show's startTime
        val parsedStarts = shows.map { parseLocalTime(it.startTime) }
        for (i in shows.indices) {
            val start = parsedStarts[i] ?: continue
            val nextStart = parsedStarts.getOrNull(i + 1) ?: LocalTime.MIDNIGHT
            if (isTimeInRange(nowTime, start, nextStart)) {
                return i
            }
        }

        return -1
    }

    fun stripDiacritics(raw: String): String {
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    }

    fun normalizeTitle(raw: String): String =
        stripDiacritics(raw)
            .lowercase(Locale.ENGLISH)
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    private fun isTimeInRange(now: LocalTime, start: LocalTime, end: LocalTime): Boolean =
        start != end && if (end.isAfter(start)) {
            !now.isBefore(start) && now.isBefore(end)
        } else {
            // Wraps past midnight (e.g. 22:00 - 00:00 or 21:00 - 01:00)
            !now.isBefore(start) || now.isBefore(end)
        }

    private val timeFormatters = listOf(
        DateTimeFormatter.ofPattern("H:mm:ss", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("H:mm", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("h:mm:ss a", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("h:mma", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("h a", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("ha", Locale.ENGLISH)
    )

    private fun parseLocalTime(raw: String): LocalTime? {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return null

        // Handle ISO-8601 date-times (e.g. 2026-12-10T16:00:00+11:00)
        try {
            return ZonedDateTime.parse(cleaned).withZoneSameInstant(sydneyZone).toLocalTime()
        } catch (_: Throwable) {
        }

        // Handle "YYYY-MM-DD HH:mm:ss" by extracting time part
        val timeCandidate = if (cleaned.contains(" ") && cleaned.first().isDigit() && cleaned.contains("-")) {
            cleaned.substringAfter(" ").trim()
        } else {
            cleaned
        }.uppercase(Locale.ENGLISH)

        for (formatter in timeFormatters) {
            try {
                return LocalTime.parse(timeCandidate, formatter)
            } catch (_: Throwable) {
            }
        }
        return null
    }

    private val twelveHourFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    private val dateTimeFormatters = listOf(
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd/MM/yyyy h:mm:ss a", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd/MM/yyyy h:mm a", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("yyyy-MM-dd h:mm:ss a", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("yyyy-MM-dd h:mm a", Locale.ENGLISH)
    )

    private val extractedTimeRegex = Regex("\\b(\\d{1,2}):(\\d{2})(?::\\d{2})?\\s*([AaPp][Mm])?\\b")

    /**
     * Parses a MetaRadio timestamp into epoch milliseconds using Australia/Sydney timezone
     * when no timezone offset is included in the payload.
     */
    fun parseToInstantEpochMs(raw: String): Long? {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return null

        // 1. Unix epoch seconds or milliseconds
        if (cleaned.all { it.isDigit() }) {
            return when (cleaned.length) {
                10 -> cleaned.toLongOrNull()?.times(1000L)
                13 -> cleaned.toLongOrNull()
                else -> null
            }
        }

        // 2. ISO-8601 with zone / offset / Z
        try {
            return ZonedDateTime.parse(cleaned).toInstant().toEpochMilli()
        } catch (_: Throwable) {
        }
        try {
            return OffsetDateTime.parse(cleaned).toInstant().toEpochMilli()
        } catch (_: Throwable) {
        }
        try {
            return Instant.parse(cleaned).toEpochMilli()
        } catch (_: Throwable) {
        }

        // 3. Date + time without explicit timezone (MetaRadio stores times in station timezone)
        for (formatter in dateTimeFormatters) {
            try {
                val ldt = LocalDateTime.parse(cleaned.uppercase(Locale.ENGLISH), formatter)
                return ldt.atZone(sydneyZone).toInstant().toEpochMilli()
            } catch (_: Throwable) {
            }
        }

        // 4. Bare clock time (attach Sydney date, handling midnight wrap-around)
        parseLocalTime(cleaned)?.let { parsedTime ->
            val nowZoned = ZonedDateTime.now(sydneyZone)
            var candidate = ZonedDateTime.of(nowZoned.toLocalDate(), parsedTime, sydneyZone)
            // If candidate appears > 12h in the future (e.g. 23:58 track seen at 00:02), move to yesterday
            if (candidate.toInstant().toEpochMilli() - nowZoned.toInstant().toEpochMilli() > 12L * 3600L * 1000L) {
                candidate = candidate.minusDays(1)
            }
            return candidate.toInstant().toEpochMilli()
        }

        return null
    }

    /**
     * Parses any MetaRadio timestamp (ISO-8601, SQL date-time, Unix epoch, 24-hour or 12-hour time)
     * and returns ONLY the 12-hour clock time (e.g. "2:35 PM") with no date component.
     */
    fun formatTo12HourTime(raw: String): String {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return ""

        // 1. Unix epoch timestamp (seconds or milliseconds)
        if (cleaned.all { it.isDigit() }) {
            val epochTime = when (cleaned.length) {
                10 -> runCatching {
                    Instant.ofEpochSecond(cleaned.toLong()).atZone(sydneyZone).toLocalTime()
                }.getOrNull()
                13 -> runCatching {
                    Instant.ofEpochMilli(cleaned.toLong()).atZone(sydneyZone).toLocalTime()
                }.getOrNull()
                else -> null
            }
            if (epochTime != null) return epochTime.format(twelveHourFormatter)
        }

        // 2. ISO-8601 with timezone / offset / UTC Z
        try {
            return ZonedDateTime.parse(cleaned).withZoneSameInstant(sydneyZone)
                .toLocalTime().format(twelveHourFormatter)
        } catch (_: Throwable) {
        }
        try {
            return OffsetDateTime.parse(cleaned).atZoneSameInstant(sydneyZone)
                .toLocalTime().format(twelveHourFormatter)
        } catch (_: Throwable) {
        }
        try {
            return Instant.parse(cleaned).atZone(sydneyZone)
                .toLocalTime().format(twelveHourFormatter)
        } catch (_: Throwable) {
        }

        // 3. Common date + time patterns (strips date, keeps time)
        for (formatter in dateTimeFormatters) {
            try {
                return LocalDateTime.parse(cleaned.uppercase(Locale.ENGLISH), formatter)
                    .toLocalTime().format(twelveHourFormatter)
            } catch (_: Throwable) {
            }
        }

        // 4. Bare 24-hour or 12-hour time string
        parseLocalTime(cleaned)?.let {
            return it.format(twelveHourFormatter)
        }

        // 5. Fallback: extract any embedded time token (e.g. "10 Dec 2026 14:35:00" -> "2:35 PM")
        val match = extractedTimeRegex.find(cleaned)
        if (match != null) {
            val hour = match.groupValues[1].toIntOrNull()
            val minute = match.groupValues[2].toIntOrNull()
            val amPm = match.groupValues[3].uppercase(Locale.ENGLISH)
            if (hour != null && minute != null && minute in 0..59) {
                val hour24 = when {
                    amPm == "AM" && hour in 1..12 -> if (hour == 12) 0 else hour
                    amPm == "PM" && hour in 1..12 -> if (hour == 12) 12 else hour + 12
                    amPm.isEmpty() && hour in 0..23 -> hour
                    else -> null
                }
                if (hour24 != null) {
                    return LocalTime.of(hour24, minute).format(twelveHourFormatter)
                }
            }
        }

        return ""
    }

    private fun parseDayOfWeek(dayName: String): DayOfWeek? {
        return when (dayName.trim().lowercase(Locale.ENGLISH).take(3)) {
            "mon" -> DayOfWeek.MONDAY
            "tue" -> DayOfWeek.TUESDAY
            "wed" -> DayOfWeek.WEDNESDAY
            "thu" -> DayOfWeek.THURSDAY
            "fri" -> DayOfWeek.FRIDAY
            "sat" -> DayOfWeek.SATURDAY
            "sun" -> DayOfWeek.SUNDAY
            else -> null
        }
    }

    /**
     * Returns true when the device's local timezone currently matches Australia/Sydney's UTC offset.
     */

    /**
     * When a listener is outside Australia/Sydney's UTC offset, converts a Sydney weekly slot
     * (e.g. Sunday 4:00 PM – 6:00 PM) into the device's local timezone for display alongside Sydney time.
     * Returns null when already in Sydney's timezone offset.
     */
    fun formatLocalTimeRangeEquivalent(
        dayName: String,
        startTime: String,
        endTime: String = "",
        deviceZone: ZoneId = ZoneId.systemDefault(),
        referenceSydneyDate: LocalDate = LocalDate.now(sydneyZone)
    ): String? {
        val dow = parseDayOfWeek(dayName) ?: return null
        val startLocal = parseLocalTime(startTime) ?: return null
        val endLocal = parseLocalTime(endTime)

        val sydneyRefDate = referenceSydneyDate
            .with(TemporalAdjusters.nextOrSame(dow))
        val sydneyStart = ZonedDateTime.of(sydneyRefDate, startLocal, sydneyZone)
        val slotInstant = sydneyStart.toInstant()
        // Compare offsets at the actual slot instant so upcoming DST transitions stay accurate
        if (deviceZone.rules.getOffset(slotInstant) == sydneyZone.rules.getOffset(slotInstant)) {
            return null
        }
        val localStart = sydneyStart.withZoneSameInstant(deviceZone)
        val startStr = localStart.toLocalTime().format(twelveHourFormatter)

        val endStr = if (endLocal != null) {
            val endDate = if (!endLocal.isAfter(startLocal)) sydneyRefDate.plusDays(1) else sydneyRefDate
            val sydneyEnd = ZonedDateTime.of(endDate, endLocal, sydneyZone)
            sydneyEnd.withZoneSameInstant(deviceZone).toLocalTime().format(twelveHourFormatter)
        } else {
            ""
        }

        val dayPrefix = if (localStart.dayOfWeek != dow) {
            "${localStart.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} "
        } else {
            ""
        }
        val range = listOf(startStr, endStr).filter { it.isNotBlank() }.joinToString(" – ")
        return "Your time: $dayPrefix$range"
    }

    /**
     * Groups [ShowScheduleSlot] entries that share identical start and end times across multiple
     * days into compact labels such as "Mon–Fri", "Daily", or "Mon–Wed, Fri".
     */
    fun groupScheduleSlots(slots: List<ShowScheduleSlot>): List<GroupedScheduleSlot> {
        if (slots.isEmpty()) return emptyList()

        val byTimeKey = linkedMapOf<Pair<String, String>, MutableList<Pair<DayOfWeek, ShowScheduleSlot>>>()
        val unparsed = mutableListOf<GroupedScheduleSlot>()

        for (slot in slots) {
            val normStart = formatTo12HourTime(slot.startTime).ifBlank { slot.startTime.trim() }
            val normEnd = formatTo12HourTime(slot.endTime).ifBlank { slot.endTime.trim() }
            val dow = parseDayOfWeek(slot.day)
            if (dow != null) {
                byTimeKey.getOrPut(normStart to normEnd) { mutableListOf() }.add(dow to slot)
            } else {
                val fallback = GroupedScheduleSlot(
                    dayRangeLabel = slot.day.trim(),
                    daysOfWeek = emptyList(),
                    startTime = slot.startTime,
                    endTime = slot.endTime
                )
                if (fallback !in unparsed) {
                    unparsed.add(fallback)
                }
            }
        }

        val grouped = byTimeKey.values.map { entries ->
            val uniqueDays = entries.map { it.first }.distinct().sortedBy { it.value }
            val representative = entries.minBy { it.first.value }.second
            GroupedScheduleSlot(
                dayRangeLabel = formatDayRangeLabel(uniqueDays, sortCalendarOrder = true),
                daysOfWeek = uniqueDays,
                startTime = representative.startTime,
                endTime = representative.endTime
            )
        }.sortedWith(
            compareBy<GroupedScheduleSlot> { it.daysOfWeek.firstOrNull()?.value ?: Int.MAX_VALUE }
                .thenBy { parseLocalTime(it.startTime) ?: LocalTime.MAX }
        )

        return grouped + unparsed
    }

    /**
     * Formats a list of days into a compact range string (e.g. "Daily", "Mon–Fri", "Mon–Wed, Fri",
     * or "Sat, Sun"). Consecutive runs of 3+ days collapse with an en-dash.
     */
    fun formatDayRangeLabel(
        days: List<DayOfWeek>,
        sortCalendarOrder: Boolean = true
    ): String {
        val ordered = if (sortCalendarOrder) {
            days.distinct().sortedBy { it.value }
        } else {
            days.distinct()
        }
        if (ordered.isEmpty()) return ""
        if (ordered.size == 7) return "Daily"

        val runs = mutableListOf<MutableList<DayOfWeek>>()
        for (day in ordered) {
            val currentRun = runs.lastOrNull()
            if (currentRun != null && currentRun.last().plus(1L) == day) {
                currentRun.add(day)
            } else {
                runs.add(mutableListOf(day))
            }
        }

        return runs.joinToString(", ") { run ->
            val firstShort = run.first().getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
            val lastShort = run.last().getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
            when {
                run.size >= 3 -> "$firstShort–$lastShort"
                run.size == 2 -> "$firstShort, $lastShort"
                else -> firstShort
            }
        }
    }

    /**
     * Timezone equivalent for a [GroupedScheduleSlot], shifting day ranges cleanly when a
     * listener's timezone crosses midnight relative to Australia/Sydney (e.g. Mon–Fri -> Sun–Thu).
     */
    fun formatLocalTimeRangeEquivalent(
        group: GroupedScheduleSlot,
        deviceZone: ZoneId = ZoneId.systemDefault(),
        referenceSydneyDate: LocalDate = LocalDate.now(sydneyZone)
    ): String? {
        val firstDow = group.daysOfWeek.firstOrNull() ?: return null
        val startLocal = parseLocalTime(group.startTime) ?: return null
        val endLocal = parseLocalTime(group.endTime)

        val sydneyRefDate = referenceSydneyDate
            .with(TemporalAdjusters.nextOrSame(firstDow))
        val sydneyStart = ZonedDateTime.of(sydneyRefDate, startLocal, sydneyZone)
        val slotInstant = sydneyStart.toInstant()
        if (deviceZone.rules.getOffset(slotInstant) == sydneyZone.rules.getOffset(slotInstant)) {
            return null
        }
        val localStart = sydneyStart.withZoneSameInstant(deviceZone)
        val startStr = localStart.toLocalTime().format(twelveHourFormatter)

        val endStr = if (endLocal != null) {
            val endDate = if (!endLocal.isAfter(startLocal)) sydneyRefDate.plusDays(1) else sydneyRefDate
            val sydneyEnd = ZonedDateTime.of(endDate, endLocal, sydneyZone)
            sydneyEnd.withZoneSameInstant(deviceZone).toLocalTime().format(twelveHourFormatter)
        } else {
            ""
        }

        val dayDelta = localStart.toLocalDate().toEpochDay() - sydneyRefDate.toEpochDay()
        val dayPrefix = if (dayDelta != 0L && group.daysOfWeek.size < 7) {
            val shiftedDays = group.daysOfWeek.map { it.plus(dayDelta) }
            "${formatDayRangeLabel(shiftedDays, sortCalendarOrder = false)} "
        } else {
            ""
        }
        val range = listOf(startStr, endStr).filter { it.isNotBlank() }.joinToString(" – ")
        return "Your time: $dayPrefix$range"
    }

    /**
     * Computes seconds remaining until [endTime] in Australia/Sydney (used by "End of current show" sleep timer).
     */
    fun secondsUntilSydneyTime(endTime: String): Long? {
        val parsedEnd = parseLocalTime(endTime) ?: return null
        val nowSydney = ZonedDateTime.now(sydneyZone)
        var target = ZonedDateTime.of(nowSydney.toLocalDate(), parsedEnd, sydneyZone)
        if (!target.isAfter(nowSydney.plusSeconds(30))) {
            target = target.plusDays(1)
        }
        val secs = Duration.between(nowSydney, target).seconds
        return secs.takeIf { it in 30L..(12L * 3600L) }
    }

    /**
     * Computes seconds remaining until an upcoming show's [rawStartTime] in Australia/Sydney time
     * for live countdown display on the Listen screen's Up Next card.
     * Returns `0L` during the brief 60-second rollover window right as the show begins so the UI
     * reads "Starting now" instead of jumping ahead 24 hours before the next feed poll.
     */
    fun secondsUntilUpcomingSydneyTime(
        rawStartTime: String,
        nowSydney: ZonedDateTime = ZonedDateTime.now(sydneyZone)
    ): Long? {
        val cleaned = rawStartTime.trim()
        if (cleaned.isEmpty()) return null

        val explicitInstant: Instant? = when {
            cleaned.all { it.isDigit() } && cleaned.length == 10 ->
                cleaned.toLongOrNull()?.let { Instant.ofEpochSecond(it) }
            cleaned.all { it.isDigit() } && cleaned.length == 13 ->
                cleaned.toLongOrNull()?.let { Instant.ofEpochMilli(it) }
            else -> {
                runCatching { ZonedDateTime.parse(cleaned).toInstant() }.getOrNull()
                    ?: runCatching { OffsetDateTime.parse(cleaned).toInstant() }.getOrNull()
                    ?: runCatching { Instant.parse(cleaned) }.getOrNull()
                    ?: run {
                        var parsed: Instant? = null
                        val upper = cleaned.uppercase(Locale.ENGLISH)
                        for (formatter in dateTimeFormatters) {
                            try {
                                parsed = LocalDateTime.parse(upper, formatter).atZone(sydneyZone).toInstant()
                                break
                            } catch (_: Throwable) {
                            }
                        }
                        parsed
                    }
            }
        }

        if (explicitInstant != null) {
            val diffSec = Duration.between(nowSydney.toInstant(), explicitInstant).seconds
            return when {
                diffSec in -60L..0L -> 0L
                diffSec in 1L..(24L * 3600L) -> diffSec
                else -> null
            }
        }

        val parsedStart = parseLocalTime(cleaned) ?: return null
        var target = ZonedDateTime.of(nowSydney.toLocalDate(), parsedStart, sydneyZone)
        var diffSec = Duration.between(nowSydney, target).seconds
        if (diffSec in -60L..0L) return 0L
        if (diffSec < -60L) {
            target = target.plusDays(1)
            diffSec = Duration.between(nowSydney, target).seconds
        }
        return diffSec.takeIf { it in 0L..(24L * 3600L) }
    }

    /**
     * Formats remaining seconds into a live countdown label (e.g. "Starts in 1h 05m 12s",
     * "Starts in 14m 09s", "Starts in 42s", or "Starting now").
     */
    fun formatCountdownTimer(totalSeconds: Long): String {
        if (totalSeconds <= 0L) return "Starting now"
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return when {
            hours > 0L -> String.format(Locale.ENGLISH, "Starts in %dh %02dm %02ds", hours, minutes, seconds)
            minutes > 0L -> String.format(Locale.ENGLISH, "Starts in %dm %02ds", minutes, seconds)
            else -> String.format(Locale.ENGLISH, "Starts in %ds", seconds)
        }
    }

    /**
     * Computes the next upcoming epoch millisecond timestamp (leadMinutes before start)
     * for a weekly show broadcast in Australia/Sydney time.
     */
    fun nextWeeklyTriggerEpochMs(
        dayName: String,
        startTime: String,
        leadMinutes: Long = 10L
    ): Long? {
        val dow = parseDayOfWeek(dayName) ?: return null
        val parsedStart = parseLocalTime(startTime) ?: return null
        val nowSydney = ZonedDateTime.now(sydneyZone)
        var showDate = nowSydney.toLocalDate().with(TemporalAdjusters.nextOrSame(dow))
        var trigger = ZonedDateTime.of(showDate, parsedStart, sydneyZone).minusMinutes(leadMinutes)
        if (!trigger.isAfter(nowSydney.plusSeconds(15))) {
            showDate = showDate.plusWeeks(1)
            trigger = ZonedDateTime.of(showDate, parsedStart, sydneyZone).minusMinutes(leadMinutes)
        }
        return trigger.toInstant().toEpochMilli()
    }
}

data class EpisodeBookmark(
    val id: String,
    val clipId: String,
    val showId: String,
    val showName: String,
    val episodeTitle: String,
    val positionMs: Long,
    val note: String,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

data class EpisodeSkipTarget(
    val clip: OmnyClipInfo,
    val showId: String,
    val showName: String,
    val fromQueue: Boolean = false
)

data class AdjacentOnDemandEpisodes(
    val previous: EpisodeSkipTarget? = null,
    val next: EpisodeSkipTarget? = null
)

object OnDemandEpisodeNavigator {

    /**
     * Resolves the Previous and Next playable episodes relative to [activeClip] using the
     * active show's episode order (respecting [reverseOrder] and [isOffline] availability),
     * falling back to same-show downloaded episodes when offline/unloaded, and to [onDemandQueue]
     * for Next when already on the last episode of the show.
     */
    fun resolveAdjacent(
        activeClip: OmnyClipInfo,
        activeShowId: String,
        activeShowName: String,
        showClips: List<OmnyClipInfo>,
        reverseOrder: Boolean = false,
        isOffline: Boolean = false,
        downloadedEpisodes: Map<String, DownloadedEpisodeRecord> = emptyMap(),
        onDemandQueue: List<QueuedEpisodeItem> = emptyList()
    ): AdjacentOnDemandEpisodes {
        val showMatchesActive = showClips.any { it.id == activeClip.id }
        val playableList: List<EpisodeSkipTarget> = when {
            showMatchesActive -> {
                val ordered = if (reverseOrder) showClips.reversed() else showClips
                val filtered = if (isOffline) {
                    ordered.filter { it.id == activeClip.id || it.id in downloadedEpisodes }
                } else {
                    ordered
                }
                filtered.map { clip ->
                    EpisodeSkipTarget(clip = clip, showId = activeShowId, showName = activeShowName)
                }
            }
            activeClip.id in downloadedEpisodes -> {
                val sameShow = downloadedEpisodes.values
                    .filter { it.showId == activeShowId }
                    .sortedByDescending { it.publishedUtc }
                val orderedSameShow = if (reverseOrder) sameShow.reversed() else sameShow
                if (orderedSameShow.size > 1 && orderedSameShow.any { it.clipId == activeClip.id }) {
                    orderedSameShow.map { rec ->
                        EpisodeSkipTarget(
                            clip = rec.toOmnyClipInfo(),
                            showId = rec.showId,
                            showName = rec.showName
                        )
                    }
                } else {
                    val allDownloads = downloadedEpisodes.values
                        .sortedByDescending { it.downloadedAtEpochMs }
                    val orderedAll = if (reverseOrder) allDownloads.reversed() else allDownloads
                    if (orderedAll.size > 1 && orderedAll.any { it.clipId == activeClip.id }) {
                        orderedAll.map { rec ->
                            EpisodeSkipTarget(
                                clip = rec.toOmnyClipInfo(),
                                showId = rec.showId,
                                showName = rec.showName
                            )
                        }
                    } else {
                        emptyList()
                    }
                }
            }
            else -> emptyList()
        }

        val currentIdx = playableList.indexOfFirst { it.clip.id == activeClip.id }
        val prevTarget = if (currentIdx > 0) playableList[currentIdx - 1] else null
        val nextInList = if (currentIdx >= 0 && currentIdx < playableList.lastIndex) {
            playableList[currentIdx + 1]
        } else {
            null
        }
        val nextTarget = nextInList ?: onDemandQueue
            .firstOrNull { item ->
                item.clip.id != activeClip.id && (!isOffline || item.clip.id in downloadedEpisodes)
            }
            ?.let { queued ->
                EpisodeSkipTarget(
                    clip = queued.clip,
                    showId = queued.showId,
                    showName = queued.showName,
                    fromQueue = true
                )
            }

        return AdjacentOnDemandEpisodes(
            previous = prevTarget,
            next = nextTarget
        )
    }
}

