package com.andy.player.plugins

import java.security.MessageDigest

object HostCrypto {
    fun md5(text: String): String = MessageDigest.getInstance("MD5").digest(text.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 255) }
}
