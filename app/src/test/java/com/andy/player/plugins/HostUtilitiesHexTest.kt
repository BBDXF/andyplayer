package com.andy.player.plugins

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HostUtilitiesHexTest {
    @Test fun hexEncodeDecodeRoundTrips() {
        assertEquals("616263", HostUtilities.hexEncode("abc"))
        assertEquals("e99fb3e4b990", HostUtilities.hexEncode("音乐"))
        assertEquals("abc", HostUtilities.hexDecode("616263"))
        assertEquals("音乐", HostUtilities.hexDecode("e99fb3e4b990"))
    }
    @Test fun hexDecodeRejectsMalformed() {
        assertTrue(runCatching { HostUtilities.hexDecode("abc") }.isFailure) // odd length
        assertTrue(runCatching { HostUtilities.hexDecode("zz") }.isFailure)   // invalid digit
    }
    @Test fun bytesToHexHandlesLeadingZeroes() {
        assertEquals("0001ff", HostUtilities.bytesToHex(byteArrayOf(0, 1, 0xff.toByte())))
    }
}
