package au.com.alive905.radio

import au.com.alive905.radio.security.SecurityPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityPolicyTest {

    @Test
    fun allowsVerifiedPublicHttpsUrls() {
        assertTrue(SecurityPolicy.isSafePublicHttpsUrl("https://www.alive905.com.au/wp-json/metaradio/v1/stationnow?station=alive-905"))
        assertTrue(SecurityPolicy.isAllowedMediaUri("https://playerservices.streamtheworld.com/api/livestream-redirect/2CCRAAC.aac?dist=2ccrwebsite"))
        assertTrue(SecurityPolicy.isAllowedMediaUri("https://traffic.omny.fm/d/clips/example/audio.mp3"))
    }

    @Test
    fun blocksCleartextFileAndPrivateSsrfTargets() {
        assertFalse(SecurityPolicy.isSafePublicHttpsUrl("http://www.alive905.com.au/"))
        assertFalse(SecurityPolicy.isAllowedMediaUri("file:///data/data/au.com.alive905.radio/files/test.mp3"))
        assertFalse(SecurityPolicy.isSafePublicHttpsUrl("https://localhost/admin"))
        assertFalse(SecurityPolicy.isSafePublicHttpsUrl("https://127.0.0.1/status"))
        assertFalse(SecurityPolicy.isSafePublicHttpsUrl("https://192.168.1.1/router"))
        assertFalse(SecurityPolicy.isSafePublicHttpsUrl("https://10.0.0.5/internal"))
        assertFalse(SecurityPolicy.isSafePublicHttpsUrl("https://169.254.169.254/latest/meta-data/"))
        assertFalse(SecurityPolicy.isSafePublicHttpsUrl("https://user:pass@www.alive905.com.au/"))
    }

    @Test
    fun upgradesSafeHttpToHttpsAndRejectsUnsafe() {
        assertEquals(
            "https://www.alive905.com.au/img.jpg",
            SecurityPolicy.upgradeToSafeHttpsUrl("http://www.alive905.com.au/img.jpg")
        )
        assertNull(SecurityPolicy.upgradeToSafeHttpsUrl("http://127.0.0.1/img.jpg"))
        assertNull(SecurityPolicy.upgradeToSafeHttpsUrl("javascript:alert(1)"))
    }

    @Test
    fun blocksIpv4MappedIpv6PrivateAddresses() {
        assertFalse(SecurityPolicy.isSafePublicHttpsUrl("https://[::ffff:172.16.0.1]/stream"))
        assertFalse(SecurityPolicy.isSafePublicHttpsUrl("https://[::ffff:100.64.0.1]/stream"))
        assertFalse(SecurityPolicy.isSafePublicHttpsUrl("https://[::ffff:127.0.0.1]/stream"))
        assertFalse(SecurityPolicy.isSafePublicHttpsUrl("https://[::ffff:7f00:1]/stream"))
        assertFalse(SecurityPolicy.isSafePublicHttpsUrl("https://[::ffff:ac10:1]/stream"))
        assertFalse(SecurityPolicy.isSafePublicHttpsUrl("https://[fe80::1]/stream"))
        assertFalse(SecurityPolicy.isSafePublicHttpsUrl("https://[fe90::1]/stream"))
        assertFalse(SecurityPolicy.isSafePublicHttpsUrl("https://[febf::1]/stream"))
        assertFalse(SecurityPolicy.isSafePublicHttpsUrl("https://[fc00::1]/stream"))
        assertFalse(SecurityPolicy.isSafePublicHttpsUrl("https://[fd12:3456::1]/stream"))
    }
}
