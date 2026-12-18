package au.com.alive905.radio

import au.com.alive905.radio.data.ShowCategoryGroup
import au.com.alive905.radio.data.ShowTypeResolver
import org.junit.Assert.assertEquals
import org.junit.Test

class ShowTypeResolverTest {

    @Test
    fun resolvesKnownAliveShowsAndGroups() {
        assertEquals("Sports", ShowTypeResolver.resolve("Sunday Sports Roundup"))
        assertEquals(ShowCategoryGroup.SPORTS, ShowTypeResolver.categoryGroup("Sports"))
        assertEquals("Music • Australian", ShowTypeResolver.resolve("The Australian Spectrum Show"))
        assertEquals(ShowCategoryGroup.MUSIC, ShowTypeResolver.categoryGroup("Music • Australian"))
        assertEquals("Cultural • Croatian", ShowTypeResolver.resolve("Hrvati Zajedno"))
        assertEquals(ShowCategoryGroup.CULTURAL, ShowTypeResolver.categoryGroup("Cultural • Croatian"))
    }

    @Test
    fun prefersValidFeedShowTypeOverFallback() {
        assertEquals(
            "Jazz & Soul",
            ShowTypeResolver.resolve("Keeping Jazz Alive", rawFeedType = "Jazz &amp; Soul")
        )
    }
}
