package com.andy.player.lyrics

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.andy.player.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import com.andy.player.plugins.PluginManager
import java.io.File
import java.security.MessageDigest

class LyricsRepository(private val context: Context, private val plugins: PluginManager) {
    private val cache = File(context.filesDir, "lyrics_cache").apply { mkdirs() }
    suspend fun load(song: Song, force: Boolean = false): List<LrcLine> = withContext(Dispatchers.IO) {
        if (com.andy.player.plugins.PluginJson.isLive(song)) return@withContext emptyList()
        if (!force) {
            val local = loadLocal(song)
            if (local.isNotEmpty()) return@withContext local
        }
        val key = MessageDigest.getInstance("SHA-256").digest((song.title + "\u0000" + song.artist).toByteArray()).joinToString("") { "%02x".format(it) }
        val own = song.pluginId?.takeIf { id -> song.isOnline && plugins.supports(id, "getLyric") && plugins.plugins.value.any { it.metadata.id == id && it.enabled } }
        if (own != null) {
            val suffix = MessageDigest.getInstance("SHA-256").digest(own.toByteArray()).joinToString("") { "%02x".format(it) }.take(12)
            val ownFile = File(cache, "$key.$suffix.lrc")
            if (force) ownFile.delete()
            else if (ownFile.exists()) runCatching { LrcParser.parse(ownFile.readText()) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return@withContext it }
            try {
                val text = plugins.lyric(own, song)
                if (text != null) {
                    val lines = LrcParser.parse(text)
                    if (lines.isNotEmpty()) { saveCache(ownFile, text); return@withContext lines }
                }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { plugins.log(own, "警告", "来源插件歌词不可用：${e.localizedMessage}") }
        }
        val file = File(cache, "$key.lrc")
        if (force) file.delete()
        else if (file.exists()) runCatching { LrcParser.parse(file.readText()) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return@withContext it }
        for (plugin in plugins.orderedLyrics()) {
            try {
                val text = plugins.lyric(plugin.metadata.id, song) ?: continue
                val lines = LrcParser.parse(text)
                if (lines.isEmpty()) continue
                saveCache(file, text)
                return@withContext lines
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { plugins.log(plugin.metadata.id, "警告", "歌词搜索失败：${e.localizedMessage}") }
        }
        emptyList()
    }

    private fun saveCache(file: File, text: String) {
        val atomic = android.util.AtomicFile(file)
        val output = atomic.startWrite()
        try { output.write(text.toByteArray(Charsets.UTF_8)); atomic.finishWrite(output) }
        catch (e: Exception) { atomic.failWrite(output); throw e }
    }

    private suspend fun loadLocal(song: Song): List<LrcLine> = withContext(Dispatchers.IO) {
        if (song.isOnline || song.folderUri.isEmpty()) return@withContext emptyList()
        try {
            val tree = Uri.parse(song.folderUri)
            var dirId = DocumentsContract.getTreeDocumentId(tree)
            // Resolve actual provider IDs, not inferred file paths (works with opaque document IDs).
            for (part in song.relativeDir.split('/').filter { it.isNotEmpty() }) {
                dirId = children(tree, dirId).firstOrNull { it.second == part }?.first ?: return@withContext emptyList()
            }
            val expected = song.fileName.substringBeforeLast('.') + ".lrc"
            val id = children(tree, dirId).firstOrNull { it.second.equals(expected, true) }?.first ?: return@withContext emptyList()
            val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext emptyList()
            LrcParser.parse(decode(bytes))
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { emptyList() }
    }

    private fun children(tree: Uri, id: String): List<Pair<String, String>> {
        val result = mutableListOf<Pair<String, String>>()
        context.contentResolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, id), arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        ), null, null, null)?.use { c -> while (c.moveToNext()) result += c.getString(0) to c.getString(1) }
        return result
    }

    companion object {
        fun decode(bytes: ByteArray): String = try {
            Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
        } catch (_: Exception) { bytes.toString(charset("GBK")) }
    }
}
