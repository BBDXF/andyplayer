package com.andy.player.plugins

import java.util.Base64

object HostUtilities {
    fun base64Encode(text: String): String = Base64.getEncoder().encodeToString(text.toByteArray(Charsets.UTF_8))
    fun base64Decode(text: String): String = Base64.getDecoder().decode(text.filterNot(Char::isWhitespace)).toString(Charsets.UTF_8)
}
