package com.andy.player.plugins

import com.andy.player.lyrics.LrcParser
import org.junit.Assert.*
import org.junit.Test

class LyricsPluginsTest {
    @Test fun qqUnwrapsJsonpAndDecodesNestedEntitiesWithoutEval() {
        assertEquals("0", PluginScriptHarness.evaluate("lyrics_qq.js", "qqParse('MusicJsonCallback({\"code\":0});').code"))
        assertEquals("[00:01]\nHello & \"world\"", PluginScriptHarness.evaluate("lyrics_qq.js", "qqEntities('[00&#58;01]&#10;Hello &amp; &quot;world&quot;')"))
        assertEquals("[00:01]", PluginScriptHarness.evaluate("lyrics_qq.js", "qqEntities('[00&amp;#58;01]')"))
        assertEquals("undefined", PluginScriptHarness.evaluate("lyrics_qq.js", "try{qqParse('cb({\"code\":0});hacked=true')}catch(e){};typeof hacked"))
    }
    @Test fun qqFallbackSearchPairsTranslationAndSupportsBase64() {
        val translation = HostUtilities.base64Encode("[00:01]翻译")
        val text = PluginScriptHarness.evaluate("lyrics_qq.js", "plugin.getLyric({title:'歌曲',artist:'歌手',durationMs:60000})", """
            http.post=function(){return response({code:0,req:{code:2001,data:{}}});};
            http.get=function(url){if(url.indexOf('/client_search_cp')>=0)return response({code:0,data:{song:{list:[{songmid:'mid123',songname:'歌曲',singer:[{name:'歌手'}],interval:60}]}}});
              if(url.indexOf('songmid=mid123')<0)throw new Error('wrong mid');return {status:200,body:'MusicJsonCallback('+JSON.stringify({code:0,lyric:'[00&#58;01]原文',trans:'$translation'})+');'};};
        """.trimIndent())
        val line = LrcParser.parse(text).single()
        assertEquals("原文", line.text)
        assertEquals("翻译", line.translation)
    }
    @Test fun kuwoToleratesQuotedJsonAndRejectsExecutableInput() {
        val literal = PluginJson.gson.toJson("""{'name':'Don\'t','title':'晴天','nested':[true,1,null]}""")
        assertEquals("Don't", PluginScriptHarness.evaluate("lyrics_kuwo.js", "kuwoParse($literal).name"))
        assertEquals("undefined", PluginScriptHarness.evaluate("lyrics_kuwo.js", "try{kuwoParse(\"{'ok':1};hacked=true\")}catch(e){};typeof hacked"))
        assertEquals("a\nb", PluginScriptHarness.evaluate("lyrics_kuwo.js", "kuwoParse(\"{unquoted:'a\\\\nb'}\").unquoted"))
    }
    @Test fun kuwoConvertsLrcListAndUsesWorkingOpenapi() {
        val text = PluginScriptHarness.evaluate("lyrics_kuwo.js", "plugin.getLyric({title:'歌曲',artist:'歌手',durationMs:60000})", """
            http.get=function(url){if(url.indexOf('/r.s?')>=0)return {status:200,body:"{'abslist':[{'MUSICRID':'MUSIC_123','SONGNAME':'歌曲','ARTIST':'歌手','DURATION':'60'}]}"};
              if(url.indexOf('kuwo.cn/openapi/v1/www/lyric/getlyric?musicId=123')<0)throw new Error('unexpected endpoint');return response({code:200,data:{lrclist:[{time:'1.234',lineLyric:'原文\n翻译'},{time:'2.5',lineLyric:'第二行 &amp; 字符'}]}});};
        """.trimIndent())
        val lines = LrcParser.parse(text)
        assertEquals(1234L, lines[0].timeMs)
        assertEquals("翻译", lines[0].translation)
        assertEquals(2500L, lines[1].timeMs)
        assertEquals("第二行 & 字符", lines[1].text)
    }
    @Test fun kuwoFailsClearlyWhenEveryLyricEndpointIsUnavailable() {
        val error = runCatching { PluginScriptHarness.evaluate("lyrics_kuwo.js", "kuwoGetLyric('123')", "http.get=function(){return response({status:301,data:null});};") }.exceptionOrNull()!!
        assertTrue(error.message.orEmpty().contains("当前接口不可用"))
    }
    @Test fun matcherRanksExactArtistVersionAndDuration() {
        val fixture = """
            var wanted={title:'Song!',artist:'甲 / 乙',durationMs:60000};
            var exact={title:'song',artist:'甲、乙',durationMs:60000};
            var live={title:'Song (Live)',artist:'甲 & 乙',durationMs:60000};
            var wrong={title:'Song',artist:'丙',durationMs:60000};
        """.trimIndent()
        assertEquals("true", PluginScriptHarness.evaluate(null, "lyricTools.score(wanted,exact)>lyricTools.score(wanted,live)&&lyricTools.score(wanted,exact)>lyricTools.score(wanted,wrong)", fixture))
        assertEquals("-1", PluginScriptHarness.evaluate(null, "lyricTools.score(wanted,{title:'Song',artist:'甲/乙',durationMs:71001})", fixture))
        assertEquals("甲、乙", PluginScriptHarness.evaluate(null, "lyricTools.best(wanted,[wrong,live,exact]).artist", fixture))
    }
    @Test fun messyTitleMatchesWhenCandidateTitleAndArtistAppearInOriginal() {
        val fixture = """
            var wanted={title:'黄昏',artist:'周传雄',rawTitle:'周传雄 《黄昏》 完整版',rawArtist:'某UP主',durationMs:345000};
            var raw={title:'周传雄 《黄昏》 完整版',artist:'某UP主',rawTitle:'周传雄 《黄昏》 完整版',durationMs:345000};
            var right={title:'黄昏',artist:'周传雄',durationMs:344000};
            var cover={title:'黄昏',artist:'某翻唱',durationMs:345000};
            var tooLong={title:'黄昏',artist:'周传雄',durationMs:400000};
            var single={title:'昏',artist:'周传雄',durationMs:345000};
        """.trimIndent()
        // Cleaned input: exact match.
        assertEquals("周传雄", PluginScriptHarness.evaluate(null, "lyricTools.best(wanted,[cover,right]).artist", fixture))
        // Uncleaned input (third-party caller / raw fallback): containment rule still finds it, prefers the real artist.
        assertEquals("周传雄", PluginScriptHarness.evaluate(null, "lyricTools.best(raw,[cover,right]).artist", fixture))
        // Guards: duration still rejects; 1-char titles never match by containment.
        assertEquals("null", PluginScriptHarness.evaluate(null, "String(lyricTools.best(raw,[tooLong,single]))", fixture))
        // 完整版-style tags on candidates are not treated as a different version.
        assertEquals("true", PluginScriptHarness.evaluate(null, "lyricTools.score(wanted,{title:'黄昏(完整版)',artist:'周传雄',durationMs:345000})>0.95", fixture))
    }
    @Test fun queriesSkipUnknownArtistAndEndWithRawTitle() {
        assertEquals("黄昏 周传雄|黄昏|周传雄 《黄昏》 完整版", PluginScriptHarness.evaluate(null, "lyricTools.queries({title:'黄昏',artist:'周传雄',rawTitle:'周传雄 《黄昏》 完整版'}).join('|')"))
        assertEquals("夜曲", PluginScriptHarness.evaluate(null, "lyricTools.queries({title:'夜曲',artist:'未知歌手',rawTitle:'夜曲'}).join('|')"))
    }
    @Test fun mergingKeepsMainBeforeTranslationAndNormalizesPrecision() {
        val text = PluginScriptHarness.evaluate(null, "lyricTools.merge('[00:01.1]main\\n[00:02]next','[00:01.100]译文\\n[00:02.05]下一行')")
        val parsed = LrcParser.parse(text)
        assertEquals(listOf("main", "next"), parsed.map { it.text })
        assertEquals(listOf("译文", "下一行"), parsed.map { it.translation })
    }
}
