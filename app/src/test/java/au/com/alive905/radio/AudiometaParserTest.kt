package au.com.alive905.radio

import au.com.alive905.radio.data.MetaRadioRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudiometaParserTest {

    @Test
    fun parsesTracksItemsAlbumCoverAndDuration() {
        val sampleJson = """
            {
              "tracks": {
                "href": "https://api.audiometa.io/v1/search?q=midnight+sky&type=track&limit=5",
                "items": [
                  {
                    "id": "amtrk_other123",
                    "name": "Midnight Sky (Acoustic)",
                    "artists": [{ "id": "amart_other", "name": "Other Artist" }],
                    "album": {
                      "id": "amalb_other",
                      "name": "Acoustic Sessions",
                      "images": [{ "url": "https://cdn.audiometa.io/covers/other.jpg", "width": 640, "height": 640 }]
                    },
                    "duration_ms": 195000
                  },
                  {
                    "id": "amtrk_exact456",
                    "name": "Midnight Sky",
                    "artists": [{ "id": "amart_miley", "name": "Miley Cyrus" }],
                    "album": {
                      "id": "amalb_plastic",
                      "name": "Plastic Hearts",
                      "images": [
                        { "url": "https://cdn.audiometa.io/covers/plastic_64.jpg", "width": 64, "height": 64 },
                        { "url": "https://cdn.audiometa.io/covers/plastic_640.jpg", "width": 640, "height": 640 }
                      ]
                    },
                    "duration_ms": 223000
                  }
                ],
                "limit": 5,
                "offset": 0,
                "total": 2
              }
            }
        """.trimIndent()

        val repo = MetaRadioRepository()
        val parsed = repo.parseAudiometaTrackSearchResponse(
            json = sampleJson,
            targetTitle = "Midnight Sky",
            targetArtist = "Miley Cyrus"
        )

        assertEquals("https://cdn.audiometa.io/covers/plastic_640.jpg", parsed.artworkUrl)
        assertEquals("Plastic Hearts", parsed.albumName)
        assertEquals(223_000L, parsed.durationMs)
    }

    @Test
    fun returnsNullFieldsWhenNoTracksMatch() {
        val emptyJson = """{ "tracks": { "items": [], "limit": 5, "offset": 0, "total": 0 } }"""
        val repo = MetaRadioRepository()
        val parsed = repo.parseAudiometaTrackSearchResponse(
            json = emptyJson,
            targetTitle = "Unknown Song",
            targetArtist = "Unknown Artist"
        )
        assertNull(parsed.artworkUrl)
        assertNull(parsed.albumName)
        assertNull(parsed.durationMs)
    }
}
