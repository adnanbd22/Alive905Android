package au.com.alive905.radio

import au.com.alive905.radio.data.MetaRadioRepository
import au.com.alive905.radio.data.OmnyClipTitleFormatter
import au.com.alive905.radio.data.OmnyShowSummary
import au.com.alive905.radio.data.ProgramCatalogItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OmnyClipTitleFormatterTest {

    @Test
    fun preservesEpisodeTitleWhileStrippingDatesAndFileExtensions() {
        assertEquals(
            "Monday Drive Show",
            OmnyClipTitleFormatter.format("Monday Drive Show -23 -11- 2026", "Monday Drive")
        )
        assertEquals(
            "Voices @ Alive",
            OmnyClipTitleFormatter.format("Voices @ Alive Podcast - 2026-10-16", "Voices @ Alive")
        )
        assertEquals(
            "Australian Spectrum Show Mick Kidd & David Blight",
            OmnyClipTitleFormatter.format(
                "Australian Spectrum Show 8-12-26 Mick Kidd & David Blight",
                "The Australian Spectrum Show"
            )
        )
        assertEquals(
            "Positive Energy Show - Guest Jane Doe",
            OmnyClipTitleFormatter.format(
                "Positive Energy Show (Sat 5th Dec 2026) - Guest Jane Doe",
                "Positive Energy Show"
            )
        )
        assertEquals(
            "Sunday Sports Roundup",
            OmnyClipTitleFormatter.format("2026-12-06_SundaySportsRoundup.mp3", "Sunday Sports Roundup")
        )
        assertEquals(
            "6 O'Clock Swill - Episode 42",
            OmnyClipTitleFormatter.format("6 O'Clock Swill - 14 Dec 2026 - Episode 42", "6 O'Clock Swill")
        )
    }

    @Test
    fun fallsBackToShowNameWhenTitleIsOnlyDate() {
        assertEquals(
            "Monday Drive",
            OmnyClipTitleFormatter.format("2026-12-14", "Monday Drive")
        )
        assertEquals(
            "Sunday Sports Roundup",
            OmnyClipTitleFormatter.format("Sunday 13th December 2026", "Sunday Sports Roundup")
        )
    }

    @Test
    fun cleansRawFilenameWhenShowNameIsBlank() {
        assertEquals(
            "Sunday Sports Roundup",
            OmnyClipTitleFormatter.format("2026-12-06_Sunday_Sports_Roundup.mp3", "")
        )
        assertEquals(
            "Voices @ Alive",
            OmnyClipTitleFormatter.format("Voices @ Alive Podcast - 2026-10-16", "   ")
        )
    }

    @Test
    fun filtersOutDescriptionsContainingOnlyShowNameAndDate() {
        assertNull(
            OmnyClipTitleFormatter.meaningfulDescriptionOrNull(
                rawDescription = "Monday Drive - 23 November 2026",
                showName = "Monday Drive"
            )
        )
        assertNull(
            OmnyClipTitleFormatter.meaningfulDescriptionOrNull(
                rawDescription = "Monday Drive Show 23/11/2026 on Alive 90.5FM. See omnystudio.com/listener for privacy information.",
                showName = "Monday Drive"
            )
        )
        assertNull(
            OmnyClipTitleFormatter.meaningfulDescriptionOrNull(
                rawDescription = "Saturday 5th Dec 2026 4:00 PM",
                showName = "Positive Energy Show"
            )
        )
        assertEquals(
            "This week Mick Kidd & David Blight join us in studio to play live blues tracks.",
            OmnyClipTitleFormatter.meaningfulDescriptionOrNull(
                rawDescription = "This week Mick Kidd & David Blight join us in studio to play live blues tracks. See omnystudio.com/listener for privacy information.",
                showName = "The Australian Spectrum Show"
            )
        )
        assertEquals(
            "Monday Drive - 23 Nov 2026. Local council updates and weekend sport.",
            OmnyClipTitleFormatter.meaningfulDescriptionOrNull(
                rawDescription = "Monday Drive - 23 Nov 2026. Local council updates and weekend sport.",
                showName = "Monday Drive"
            )
        )
    }

    @Test
    fun omnyTokenOverlapRejectsWeakMatchesBelowHalfThreshold() {
        val repo = MetaRadioRepository()
        val orgPrograms = listOf(
            OmnyShowSummary(
                id = "wrong-id",
                slug = "sydney-community-talk",
                name = "Sydney Community Talk",
                publishedUrl = "https://omny.fm/shows/sydney-community-talk"
            )
        )
        // 5 tokens ("sydney", "community", "music", "festival", "special"); only 2 overlap (< 50%)
        val program = ProgramCatalogItem(
            id = "p1",
            name = "Sydney Community Music Festival Special"
        )
        assertNull(repo.resolveOmnyShowForProgram(program, orgPrograms))
    }
}
