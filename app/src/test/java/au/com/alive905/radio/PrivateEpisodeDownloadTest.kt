package au.com.alive905.radio

import au.com.alive905.radio.data.DownloadedEpisodeRecord
import au.com.alive905.radio.data.PrivateEpisodeDownloadManager
import au.com.alive905.radio.security.SecurityPolicy
import au.com.alive905.radio.ui.screens.formatStorageBytes
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class PrivateEpisodeDownloadTest {

    @Test
    fun xorTransformRoundTripRestoresOriginalAudioBytes() {
        val original = "Alive 90.5FM Omny Studio Private Audio Frame 0123456789ABCDEF".toByteArray(Charsets.UTF_8)
        val key = ByteArray(32) { idx -> ((idx * 37 + 11) and 0xFF).toByte() }

        val buffer = original.copyOf()
        PrivateEpisodeDownloadManager.xorTransformInPlace(buffer, buffer.size, key, fileOffset = 1024L)
        assertFalse(buffer.contentEquals(original))

        PrivateEpisodeDownloadManager.xorTransformInPlace(buffer, buffer.size, key, fileOffset = 1024L)
        assertArrayEquals(original, buffer)
    }

    @Test
    fun obscuredFileNameHidesOriginalClipIdAndUsesBinExtension() {
        val nameA = PrivateEpisodeDownloadManager.obscuredFileNameFor("clip-12345")
        val nameB = PrivateEpisodeDownloadManager.obscuredFileNameFor("clip-67890")
        assertTrue(nameA.endsWith(".bin"))
        assertFalse(nameA.contains("clip-12345"))
        assertNotEquals(nameA, nameB)
        assertEquals(28, nameA.length)
    }

    @Test
    fun securityPolicyAllowsOnlySandboxedTempPlaybackFiles() {
        val rootTmp = Files.createTempDirectory("alive905_test_cache").toFile()
        try {
            val allowedDir = File(rootTmp, "omny_play_tmp").apply { mkdirs() }
            val insideFile = File(allowedDir, "abc123.bin.tmp.m4a").apply { writeText("audio") }
            val outsideFile = File(rootTmp, "outside.m4a").apply { writeText("audio") }

            assertTrue(SecurityPolicy.isWithinDirectory(allowedDir, insideFile))
            assertFalse(SecurityPolicy.isWithinDirectory(allowedDir, outsideFile))
            assertFalse(SecurityPolicy.isAllowedMediaUri("file://${outsideFile.absolutePath}"))
        } finally {
            rootTmp.deleteRecursively()
        }
    }

    @Test
    fun formatsStorageByteSizesReadably() {
        assertEquals("0 B", formatStorageBytes(0L))
        assertEquals("512 B", formatStorageBytes(512L))
        assertEquals("1.5 KB", formatStorageBytes(1536L))
        assertEquals("2.0 MB", formatStorageBytes(2L * 1024L * 1024L))
    }

    @Test
    fun downloadedRecordPreservesDescriptionInOmnyClipInfo() {
        val rec = DownloadedEpisodeRecord(
            clipId = "clip-desc-1",
            title = "Guest Interview",
            showId = "show-1",
            showName = "Monday Drive",
            audioUrl = "https://traffic.omny.fm/ep.mp3",
            localFileName = "abc.bin",
            sizeBytes = 1024L,
            description = "Deep dive with local artists."
        )
        assertEquals("Deep dive with local artists.", rec.toOmnyClipInfo().description)
    }
}
