package au.com.alive905.radio

import au.com.alive905.radio.data.DownloadedEpisodeRecord
import au.com.alive905.radio.data.ListeningStats
import au.com.alive905.radio.data.OmnyClipInfo
import au.com.alive905.radio.data.OnDemandEpisodeNavigator
import au.com.alive905.radio.data.QueuedEpisodeItem
import au.com.alive905.radio.data.SavedSongEntry
import au.com.alive905.radio.data.WakeUpAlarmConfig
import au.com.alive905.radio.player.LiveStreamMetadataBus
import au.com.alive905.radio.reminders.WakeUpAlarmManager
import au.com.alive905.radio.ui.PlaybackSessionController
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class CommunityAndQueueTest {

    @After
    fun tearDownBus() {
        LiveStreamMetadataBus.setReconnecting(false)
        LiveStreamMetadataBus.setAudioConnecting(false)
        LiveStreamMetadataBus.setAudioActivelyStreaming(false)
    }

    @Test
    fun savedSongDeduplicationKey_normalizesArtistAndTitleCaseAndWhitespace() {
        val k1 = SavedSongEntry.keyFor(title = "  Mr. Brightside  ", artist = "  The Killers ")
        val k2 = SavedSongEntry.keyFor(title = "mr brightside", artist = "the killers")
        assertEquals(k1, k2)
    }

    @Test
    fun wakeUpAlarmNextTrigger_picksNextScheduledWeekday() {
        val zone = ZoneId.of("Australia/Sydney")
        // Friday 08:30 AM Sydney -> next weekday alarm at 07:00 AM should be Monday 07:00 AM
        val fridayMorning = LocalDateTime.of(2026, 12, 11, 8, 30).atZone(zone)
        val cfg = WakeUpAlarmConfig(
            enabled = true,
            hour = 7,
            minute = 0,
            daysOfWeek = setOf(1, 2, 3, 4, 5)
        )
        val nextMs = WakeUpAlarmManager.computeNextTriggerEpochMs(cfg, now = fridayMorning)
        val nextDt = Instant.ofEpochMilli(nextMs).atZone(zone).toLocalDateTime()
        assertEquals(DayOfWeek.MONDAY, nextDt.dayOfWeek)
        assertEquals(7, nextDt.hour)
        assertEquals(0, nextDt.minute)
    }

    @Test
    fun resumePositionNormalization_clearsNearEndOrTinyPositions() {
        // Clip 10 minutes (600,000 ms): < 3s is cleared, within last 15s (586,000 ms) is cleared
        assertNull(PlaybackSessionController.normalizeSavedResumePositionMs(1_500L, 600_000L))
        assertNull(PlaybackSessionController.normalizeSavedResumePositionMs(586_000L, 600_000L))
        assertEquals(120_000L, PlaybackSessionController.normalizeSavedResumePositionMs(120_000L, 600_000L))

        // Short clip 90 seconds (90,000 ms): 10% = 9,000 ms tail guard (clamped to 4s..15s)
        assertNull(PlaybackSessionController.normalizeSavedResumePositionMs(82_000L, 90_000L))
        assertEquals(30_000L, PlaybackSessionController.normalizeSavedResumePositionMs(30_000L, 90_000L))
    }

    @Test
    fun listeningStats_formatsTotalsAndRanksTopShows() {
        val stats = ListeningStats(
            totalListeningSeconds = 5_400L,
            liveListeningSeconds = 3_600L,
            onDemandListeningSeconds = 1_800L,
            showListeningSeconds = mapOf(
                "Breakfast Show" to 2_400L,
                "Drive" to 1_200L,
                "Cultural Hour" to 1_800L
            ),
            completedEpisodesCount = 3
        )
        assertEquals("1h 30m", stats.formattedDuration())
        val top = stats.topShows(limit = 2)
        assertEquals(2, top.size)
        assertEquals("Breakfast Show" to 2_400L, top[0])
        assertEquals("Cultural Hour" to 1_800L, top[1])
    }

    @Test
    fun metadataBus_connectingStateClearsWhenActivelyStreamingStarts() {
        LiveStreamMetadataBus.setAudioConnecting(true)
        assertTrue(LiveStreamMetadataBus.isAudioConnecting.value)

        LiveStreamMetadataBus.setAudioActivelyStreaming(true)
        assertTrue(LiveStreamMetadataBus.isAudioActivelyStreaming.value)
        assertFalse(LiveStreamMetadataBus.isAudioConnecting.value)
    }

    @Test
    fun onDemandEpisodeNavigator_resolvesPrevNextAcrossFirstMiddleLastReversedAndOffline() {
        val ep1 = OmnyClipInfo(id = "ep1", title = "Ep 1", audioUrl = "https://traffic.omny.fm/ep1.mp3")
        val ep2 = OmnyClipInfo(id = "ep2", title = "Ep 2", audioUrl = "https://traffic.omny.fm/ep2.mp3")
        val ep3 = OmnyClipInfo(id = "ep3", title = "Ep 3", audioUrl = "https://traffic.omny.fm/ep3.mp3")
        val queued = OmnyClipInfo(id = "q1", title = "Queued Ep", audioUrl = "https://traffic.omny.fm/q1.mp3")
        val clips = listOf(ep1, ep2, ep3)

        // First episode: no previous, next is ep2
        val atFirst = OnDemandEpisodeNavigator.resolveAdjacent(ep1, "show1", "Show One", clips)
        assertNull(atFirst.previous)
        assertEquals("ep2", atFirst.next?.clip?.id)
        assertFalse(atFirst.next?.fromQueue == true)

        // Middle episode: previous is ep1, next is ep3
        val atMid = OnDemandEpisodeNavigator.resolveAdjacent(ep2, "show1", "Show One", clips)
        assertEquals("ep1", atMid.previous?.clip?.id)
        assertEquals("ep3", atMid.next?.clip?.id)

        // Last episode without queue: previous is ep2, no next
        val atLast = OnDemandEpisodeNavigator.resolveAdjacent(ep3, "show1", "Show One", clips)
        assertEquals("ep2", atLast.previous?.clip?.id)
        assertNull(atLast.next)

        // Last episode with queue: next falls back to queue
        val atLastQueued = OnDemandEpisodeNavigator.resolveAdjacent(
            activeClip = ep3,
            activeShowId = "show1",
            activeShowName = "Show One",
            showClips = clips,
            onDemandQueue = listOf(QueuedEpisodeItem(queued, "show2", "Show Two"))
        )
        assertEquals("ep2", atLastQueued.previous?.clip?.id)
        assertEquals("q1", atLastQueued.next?.clip?.id)
        assertTrue(atLastQueued.next?.fromQueue == true)

        // Reversed order: ep3 is first, ep2 is next
        val reversed = OnDemandEpisodeNavigator.resolveAdjacent(
            activeClip = ep3,
            activeShowId = "show1",
            activeShowName = "Show One",
            showClips = clips,
            reverseOrder = true
        )
        assertNull(reversed.previous)
        assertEquals("ep2", reversed.next?.clip?.id)

        // Offline: skips un-downloaded middle episode ep2 and jumps ep1 -> ep3
        val dlMap = mapOf(
            "ep1" to DownloadedEpisodeRecord("ep1", "Ep 1", "show1", "Show One", ep1.audioUrl, localFileName = "a.bin", sizeBytes = 100L),
            "ep3" to DownloadedEpisodeRecord("ep3", "Ep 3", "show1", "Show One", ep3.audioUrl, localFileName = "b.bin", sizeBytes = 100L)
        )
        val offlineNav = OnDemandEpisodeNavigator.resolveAdjacent(
            activeClip = ep1,
            activeShowId = "show1",
            activeShowName = "Show One",
            showClips = clips,
            isOffline = true,
            downloadedEpisodes = dlMap
        )
        assertNull(offlineNav.previous)
        assertEquals("ep3", offlineNav.next?.clip?.id)
    }
}
