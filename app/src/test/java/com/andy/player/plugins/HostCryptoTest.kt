package com.andy.player.plugins

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HostCryptoTest {
    @Test fun rfc2202HmacMd5Utf8Vector() {
        assertEquals("750c783e6ab0b503eaa86e310a5db738", HostCrypto.hmacMd5("Jefe", "what do ya want for nothing?"))
        assertEquals(32, HostCrypto.hmacMd5("", "empty-key").length)
    }

    @Test fun standardMd5Vectors() {
        assertEquals("d41d8cd98f00b204e9800998ecf8427e", HostCrypto.md5(""))
        assertEquals("900150983cd24fb0d6963f7d28e17f72", HostCrypto.md5("abc"))
    }

    @Test fun utf8UnicodeAndLeadingZeroBytes() {
        assertEquals("a66565e368f920297ff6fbff0c82d56f", HostCrypto.md5("音乐🎵"))
        assertEquals(32, HostCrypto.md5("abc").length)
    }

    @Test fun shaVectors() {
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", HostCrypto.sha1("abc"))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", HostCrypto.sha256("abc"))
        assertEquals("ddaf35a193617abacc417349ae20413112e6fa4e89a97ea20a9eeee64b55d39a2192992a274fc1a836ba3c23a3feebbd454d4423643ce80e2a9ac94fa54ca49f", HostCrypto.sha512("abc"))
    }

    @Test fun hmacSha256Vector() {
        // RFC 4231 test case 1: key = 0x0b * 20, data = "Hi There"
        val key = String(ByteArray(20) { 0x0b.toByte() })
        assertEquals("b0344c61d8db38535ca8afceaf0bf12b881dc200c9833da726e9376c2e32cff7", HostCrypto.hmacSha256(key, "Hi There"))
        assertEquals(64, HostCrypto.hmacSha256("k", "d").length) // hex length
    }

    @Test fun shaHexVsBase64Output() {
        assertEquals(HostCrypto.sha256("abc"), HostCrypto.sha256("abc", "hex"))
        val b64 = HostCrypto.sha256("abc", "base64")
        assertEquals("ungWv48Bz+pBQUDeXa4iI7ADYaOWF3qctBD/YfIAFa0=", b64)
    }

    private fun aesOpts(vararg kv: String): com.google.gson.JsonObject {
        val obj = com.google.gson.JsonObject()
        var i = 0
        while (i < kv.size) { obj.addProperty(kv[i], kv[i + 1]); i += 2 }
        return obj
    }
    @Test fun aesNistVectors() {
        // SP 800-38A F.1.1 (ECB) and F.2.1 (CBC), padding none, hex in/out.
        assertEquals("e34e76aad075008b88046a40e6da6cda",
            HostCrypto.aesEncrypt("6bc1bee22e409f96e93d7e117393172a", "2b7e151628aed2a6abf7158809cf4f3a",
                aesOpts("mode", "ecb", "padding", "none", "inEnc", "hex", "outEnc", "hex", "keyEnc", "hex")))
        assertEquals("02a640728d8ac4ac6f6164c0649ec42c28b389aa54553126c947d279d6d0e8bc",
            HostCrypto.aesEncrypt("6bc1bee22e409f96e93d7e117393172aae2d8a571e03ac9c9eb76fac45af8e51", "2b7e151628aed2a6abf7158809cf4f3a",
                aesOpts("inEnc", "hex", "outEnc", "hex", "keyEnc", "hex", "padding", "none", "iv", "000102030405060708090a0b0c0d0e0f", "ivEnc", "hex")))
        assertEquals("6bc1bee22e409f96e93d7e117393172a",
            HostCrypto.aesDecrypt("e34e76aad075008b88046a40e6da6cda", "2b7e151628aed2a6abf7158809cf4f3a",
                aesOpts("mode", "ecb", "padding", "none", "inEnc", "hex", "outEnc", "hex", "keyEnc", "hex")))
        assertEquals("6bc1bee22e409f96e93d7e117393172aae2d8a571e03ac9c9eb76fac45af8e51",
            HostCrypto.aesDecrypt("02a640728d8ac4ac6f6164c0649ec42c28b389aa54553126c947d279d6d0e8bc", "2b7e151628aed2a6abf7158809cf4f3a",
                aesOpts("inEnc", "hex", "outEnc", "hex", "keyEnc", "hex", "padding", "none", "iv", "000102030405060708090a0b0c0d0e0f", "ivEnc", "hex")))
    }
    @Test fun aesRejectsBadKeyLength() {
        assertTrue(runCatching { HostCrypto.aesEncrypt("x", "short", null) }.isFailure)
    }
    @Test fun rsaNoPadGoldenAndEdges() {
        val n = "c6a362fbb6f5be52b3083342e2789ad0ee36bcebf645b5eabf890a51b6f77585a3dc150e63a2419a52bba3fc3d5e1bdebcc14f2b5577e700644a8588c5db8b37"
        val golden = "8224382c95c3d62eb581670f978abda05a552d3db964ebcc2ecf93c9526bb54056f8381d9ebc66c756840da58619154265bcd3dc16ed0bf309f7b9b71d878b4c"
        assertEquals(golden, HostCrypto.rsaNoPadEncrypt("1234567890abcdef", n, "10001"))
        assertEquals(golden, HostCrypto.rsaNoPadEncrypt("0x1234567890abcdef", "0x" + n.uppercase(), "0X10001"))
        assertEquals("0".repeat(128), HostCrypto.rsaNoPadEncrypt("0", n, "10001"))
    }
    @Test fun randomHexBoundsAndLength() {
        assertEquals(32, HostCrypto.randomHex(16).length)
        assertTrue(runCatching { HostCrypto.randomHex(0) }.isFailure)
        assertTrue(runCatching { HostCrypto.randomHex(1025) }.isFailure)
    }
}
