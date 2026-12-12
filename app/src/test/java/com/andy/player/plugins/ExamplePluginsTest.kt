package com.andy.player.plugins

import org.junit.Assert.*
import org.junit.Test

/** Executes the actual bundled example plugins in Rhino; no network or Android JNI is used. */
class ExamplePluginsTest {
    private fun js(asset: String, expression: String) = PluginScriptHarness.evaluate(asset, expression)

    @Test fun exampleMusicReturnsMimeByStreamFormat() {
        // 普通音频（MP3）返回 audio/mpeg；HLS 流返回 application/x-mpegURL。
        val mp3 = PluginJson.source(js("example_music.js", "JSON.stringify(plugin.getMediaSource({extra:{url:'https://storage.googleapis.com/exoplayer-test-media-0/play.mp3'}}))"))
        assertEquals("audio/mpeg", mp3.mime)
        val hls = PluginJson.source(js("example_music.js", "JSON.stringify(plugin.getMediaSource({extra:{url:'https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8'}}))"))
        assertEquals("application/x-mpegURL", hls.mime)
    }

    @Test fun exampleMusicSearchesByKeyword() {
        val page = PluginJson.page("example.music", js("example_music.js", "JSON.stringify(plugin.search('HLS',1))"))
        assertEquals(1, page.items.size)
        assertEquals("HLS 测试流（不可离线下载）", page.items.single().title)
    }

    @Test fun exampleLyricsExposesSearchAndFetch() {
        assertEquals("function|function|undefined", js("example_lyrics.js", "[typeof plugin.searchLyrics,typeof plugin.getLyricById,typeof plugin.getLyric].join('|')"))
    }
}
