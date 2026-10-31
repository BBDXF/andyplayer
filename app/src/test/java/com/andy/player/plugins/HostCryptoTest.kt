package com.andy.player.plugins

import org.junit.Assert.assertEquals
import org.junit.Test

class HostCryptoTest {
    @Test fun standardMd5Vectors() {
        assertEquals("d41d8cd98f00b204e9800998ecf8427e", HostCrypto.md5(""))
        assertEquals("900150983cd24fb0d6963f7d28e17f72", HostCrypto.md5("abc"))
    }
    @Test fun utf8UnicodeAndLeadingZeroBytes() {
        assertEquals("a66565e368f920297ff6fbff0c82d56f", HostCrypto.md5("音乐🎵"))
        assertEquals(32, HostCrypto.md5("abc").length)
    }
}
