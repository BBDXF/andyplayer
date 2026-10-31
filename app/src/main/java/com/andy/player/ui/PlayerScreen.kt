@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.andy.player.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.andy.player.data.Song
import com.andy.player.lyrics.LrcLine
import com.andy.player.lyrics.LrcParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.andy.player.plugins.PluginJson

@Composable
fun MiniPlayer(vm: AppViewModel, open: () -> Unit) {
    val song by vm.container.player.current.collectAsStateWithLifecycle()
    val playing by vm.container.player.isPlaying.collectAsStateWithLifecycle()
    val position by vm.container.player.position.collectAsStateWithLifecycle()
    val duration by vm.container.player.duration.collectAsStateWithLifecycle()
    song?.let { current ->
        Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth().clickable(onClick = open)) {
            Column {
                Row(Modifier.padding(start = 16.dp, end = 8.dp).height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Album, null, Modifier.size(36.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(current.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                        Text(current.artist + if (PluginJson.isLive(current)) " · 直播" else "", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { vm.container.player.togglePlay() }) { Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (playing) "暂停" else "播放") }
                    IconButton(onClick = { vm.container.player.next() }) { Icon(Icons.Default.SkipNext, "下一首") }
                }
                if (!PluginJson.isLive(current)) LinearProgressIndicator(progress = { if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f }, modifier = Modifier.fillMaxWidth().height(2.dp))
            }
        }
    }
}

@Composable
fun FullPlayerScreen(vm: AppViewModel, back: () -> Unit) {
    val player = vm.container.player
    val song by player.current.collectAsStateWithLifecycle()
    val live = song?.let(PluginJson::isLive) == true
    val playing by player.isPlaying.collectAsStateWithLifecycle()
    val position by player.position.collectAsStateWithLifecycle()
    val duration by player.duration.collectAsStateWithLifecycle()
    val shuffle by player.shuffle.collectAsStateWithLifecycle()
    val repeat by player.repeat.collectAsStateWithLifecycle()
    val queue by player.queue.collectAsStateWithLifecycle()
    val quality by player.quality.collectAsStateWithLifecycle()
    val preview by player.preview.collectAsStateWithLifecycle()
    val showTranslation by vm.container.lyricsSettings.showTranslation.collectAsStateWithLifecycle()
    var showQuality by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var menuSong by remember { mutableStateOf<Song?>(null) }
    var showLyrics by remember { mutableStateOf(false) }
    var lyricsVersion by remember(song?.id) { mutableIntStateOf(0) }
    var lyricSearching by remember { mutableStateOf(false) }
    var dragging by remember(song?.id) { mutableStateOf<Float?>(null) }
    val lyrics by produceState<List<LrcLine>>(emptyList(), song?.id, lyricsVersion) {
        value = emptyList()
        lyricSearching = true
        try { song?.let { value = vm.container.lyrics.load(it, force = lyricsVersion > 0) } }
        finally { lyricSearching = false }
    }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("正在播放") }, navigationIcon = { IconButton(onClick = back) { Icon(Icons.Default.KeyboardArrowDown, "返回") } }, actions = {
            if (!live) TextButton(onClick = { showLyrics = !showLyrics }) { Text(if (showLyrics) "封面" else "歌词") }
            if (!live) IconButton(onClick = { lyricsVersion++; showLyrics = true }, enabled = !lyricSearching) { Icon(Icons.Default.Refresh, "重新搜索歌词") }
            IconButton(onClick = { showQueue = true }) { Icon(Icons.AutoMirrored.Filled.QueueMusic, "播放队列") }
            IconButton(onClick = { menuSong = song }, enabled = song != null) { Icon(Icons.Default.MoreVert, "歌曲操作") }
        })
        val current = song
        if (current == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { EmptyHint("还没有正在播放的歌曲") }
        } else {
            Box(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
                if (live) CoverArt(current)
                else if (showLyrics && lyricSearching) CircularProgressIndicator()
                else if (showLyrics) LyricsView(lyrics, position, showTranslation) { player.seek(it) }
                else CoverArt(current)
            }
            Column(Modifier.padding(horizontal = 24.dp)) {
                Text(current.title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(current.artist + if (current.album.isBlank()) "" else " · ${current.album}", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (live) AssistChip(onClick = {}, label = { Text("直播") }, leadingIcon = { Icon(Icons.Default.Radio, null, Modifier.size(18.dp)) })
                else if (current.pluginId != null) TextButton(onClick = { showQuality = true }, enabled = vm.container.plugins.supports(current.pluginId, "getQualities"), contentPadding = PaddingValues(0.dp)) {
                    Text("音质：${quality?.label ?: "解析中 / 默认"}" + if (preview) " · 仅试听片段" else "", style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.height(16.dp))
                if (!live) {
                Slider(value = dragging ?: position.toFloat().coerceIn(0f, duration.coerceAtLeast(1).toFloat()), onValueChange = { dragging = it },
                    valueRange = 0f..duration.coerceAtLeast(1).toFloat(), enabled = duration > 0,
                    onValueChangeFinished = { dragging?.let { player.seek(it.toLong()) }; dragging = null })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatTime(dragging?.toLong() ?: position), style = MaterialTheme.typography.labelSmall)
                    Text(if (duration > 0) formatTime(duration) else "未知时长", style = MaterialTheme.typography.labelSmall)
                }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    IconToggleButton(checked = shuffle, onCheckedChange = { player.toggleShuffle() }) { Icon(Icons.Default.Shuffle, if (shuffle) "关闭随机播放" else "开启随机播放") }
                    IconButton(onClick = { player.previous() }) { Icon(Icons.Default.SkipPrevious, "上一首", Modifier.size(36.dp)) }
                    FilledIconButton(onClick = { player.togglePlay() }, modifier = Modifier.size(64.dp)) { Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (playing) "暂停" else "播放", Modifier.size(40.dp)) }
                    IconButton(onClick = { player.next() }) { Icon(Icons.Default.SkipNext, "下一首", Modifier.size(36.dp)) }
                    IconButton(onClick = { player.cycleRepeat() }) { Icon(if (repeat == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat, when (repeat) { Player.REPEAT_MODE_ONE -> "单曲循环"; Player.REPEAT_MODE_ALL -> "列表循环"; else -> "循环关闭" }, tint = if (repeat == Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary) }
                }
                Text(when (repeat) { Player.REPEAT_MODE_ONE -> "单曲循环"; Player.REPEAT_MODE_ALL -> "列表循环"; else -> "顺序播放" } + if (shuffle) " · 随机" else "", modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    if (showQuality && !live) song?.let { current -> current.pluginId?.let { id -> QualityDialog(vm, current, id) { showQuality = false } } }
    if (showQueue) ModalBottomSheet(onDismissRequest = { showQueue = false }) {
        Text("播放队列 · ${queue.size} 首", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(24.dp))
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 480.dp)) {
            itemsIndexed(queue) { index, item ->
                ListItem(headlineContent = { Text(item.title, color = if (item.id == song?.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) }, supportingContent = { Text(item.artist) },
                    leadingContent = { Text("${index + 1}") }, trailingContent = { IconButton(onClick = { showQueue = false; menuSong = item }) { Icon(Icons.Default.MoreVert, "歌曲操作") } }, modifier = Modifier.clickable { player.select(index); showQueue = false })
            }
        }
        Spacer(Modifier.height(24.dp))
    }
    menuSong?.let { SongActions(vm, it, null) { menuSong = null } }
}

@Composable
private fun LyricsView(lines: List<LrcLine>, position: Long, showTranslation: Boolean, seek: (Long) -> Unit) {
    if (lines.isEmpty()) { EmptyHint("暂无歌词\n可在音乐同目录放置同名 .lrc 文件"); return }
    val state = rememberLazyListState()
    val current = LrcParser.currentIndex(lines, position)
    LaunchedEffect(current, lines, showTranslation) {
        if (current >= 0 && !state.isScrollInProgress) state.animateScrollToItem((current - 2).coerceAtLeast(0))
    }
    LazyColumn(state = state, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 32.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        itemsIndexed(lines) { index, line ->
            Column(Modifier.fillMaxWidth().clickable { seek(line.timeMs) }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(line.text.ifEmpty { "♪" }, modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium,
                fontWeight = if (index == current) FontWeight.Bold else FontWeight.Normal,
                color = if (index == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            if (showTranslation) line.translation?.let { Text(it, modifier = Modifier.fillMaxWidth().padding(top = 6.dp), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}

@Composable
private fun CoverArt(song: Song) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(null, song.uri) {
        value = null
        if (!song.isOnline) value = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(song.uri))
                retriever.embeddedPicture?.let { bytes ->
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    val options = BitmapFactory.Options().apply {
                        inSampleSize = 1
                        while (maxOf(bounds.outWidth, bounds.outHeight) / inSampleSize > 1024) inSampleSize *= 2
                    }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                }
            } catch (_: Exception) { null } finally { retriever.release() }
        }
    }
    Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp, modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
        val image = bitmap
        if (song.isOnline) Artwork(PluginJson.artwork(song), "专辑封面", Modifier.fillMaxSize())
        else if (image != null) Image(image.asImageBitmap(), "专辑封面", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Album, "暂无封面", Modifier.size(100.dp), tint = MaterialTheme.colorScheme.primary) }
    }
}

private fun formatTime(ms: Long): String = "%d:%02d".format(ms.coerceAtLeast(0) / 60_000, ms.coerceAtLeast(0) / 1000 % 60)
