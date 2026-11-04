@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.andy.player.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight as FW
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign as TA
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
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

/** Embedded cover for local files; online songs use their artwork URL. */
@Composable
private fun rememberLocalCover(song: Song?, maxSide: Int): Bitmap? {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(null, song?.uri) {
        value = null
        if (song != null && !song.isOnline) value = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(song.uri))
                retriever.embeddedPicture?.let { bytes ->
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    val options = BitmapFactory.Options().apply {
                        inSampleSize = 1
                        while (maxOf(bounds.outWidth, bounds.outHeight) / inSampleSize > maxSide) inSampleSize *= 2
                    }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                }
            } catch (_: Exception) { null } finally { retriever.release() }
        }
    }
    return bitmap
}

@Composable
private fun SongArt(song: Song, bitmap: Bitmap?, modifier: Modifier, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(12.dp)) {
    if (!song.isOnline && bitmap != null) Image(bitmap.asImageBitmap(), "专辑封面", contentScale = ContentScale.Crop, modifier = modifier.clip(shape))
    else Artwork(if (song.isOnline) PluginJson.artwork(song) else null, "专辑封面", modifier, seed = song.album.ifBlank { song.title }, shape = shape)
}

@Composable
fun MiniPlayer(vm: AppViewModel, open: () -> Unit, modifier: Modifier = Modifier) {
    val song by vm.container.player.current.collectAsStateWithLifecycle()
    val playing by vm.container.player.isPlaying.collectAsStateWithLifecycle()
    val position by vm.container.player.position.collectAsStateWithLifecycle()
    val duration by vm.container.player.duration.collectAsStateWithLifecycle()
    song?.let { current ->
        val live = PluginJson.isLive(current)
        val cover = rememberLocalCover(current, 256)
        val scheme = MaterialTheme.colorScheme
        Surface(shape = RoundedCornerShape(20.dp), color = scheme.surfaceContainerHighest, shadowElevation = 10.dp,
            modifier = Modifier.tvFocus(RoundedCornerShape(20.dp), 1.02f).then(modifier).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).clip(RoundedCornerShape(20.dp)).clickable(onClick = open)) {
            Box {
                Row(Modifier.height(60.dp).padding(start = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    SongArt(current, cover, Modifier.size(44.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(current.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (live) { Badge("直播"); Spacer(Modifier.width(6.dp)) }
                            Text(current.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        }
                    }
                    IconButton(onClick = { vm.container.player.togglePlay() }, Modifier.size(48.dp).clip(CircleShape).background(scheme.primary)) {
                        Icon(if (playing) AppIcons.Pause else Icons.Default.PlayArrow, if (playing) "暂停" else "播放", tint = scheme.onPrimary)
                    }
                    IconButton(onClick = { vm.container.player.next() }) { Icon(AppIcons.SkipNext, "下一首") }
                }
                if (!live) {
                    val fraction = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
                    Box(Modifier.align(Alignment.BottomStart).padding(horizontal = 14.dp).fillMaxWidth().height(2.dp).clip(CircleShape).background(scheme.onSurface.copy(alpha = 0.12f))) {
                        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(scheme.primary))
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerBackdrop(song: Song?, bitmap: Bitmap?) {
    val (a, b) = gradientFor(song?.let { it.album.ifBlank { it.title } } ?: "")
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(a.copy(alpha = 0.9f), b.copy(alpha = 0.9f)))).background(Color.Black.copy(alpha = 0.55f))) {
        if (song != null && android.os.Build.VERSION.SDK_INT >= 31) {
            val m = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.4f; scaleY = 1.4f }.blur(64.dp, BlurredEdgeTreatment.Unbounded)
            val url = if (song.isOnline) PluginJson.artwork(song) else null
            if (bitmap != null) Image(bitmap.asImageBitmap(), null, m, contentScale = ContentScale.Crop)
            else if (!url.isNullOrBlank()) AsyncImage(url, null, m, contentScale = ContentScale.Crop)
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.85f)))))
    }
}

/**
 * The player always draws a dark, cover-tinted backdrop, so force the dark scheme *and* a light content color.
 * MaterialTheme alone doesn't reset LocalContentColor, which otherwise leaks the light theme's near-black
 * onSurface into every Text/Icon without an explicit color (mixed black/white controls in light mode).
 */
@Composable
fun FullPlayerScreen(vm: AppViewModel, back: () -> Unit) = MaterialTheme(colorScheme = AndyDark, typography = AndyTypography, shapes = AndyShapes) {
    CompositionLocalProvider(LocalContentColor provides Color.White) { FullPlayerContent(vm, back) }
}

@Composable
private fun FullPlayerContent(vm: AppViewModel, back: () -> Unit) {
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
    var lyricsVersion by remember(song?.id) { mutableIntStateOf(0) }
    var forceLyrics by remember(song?.id) { mutableStateOf(false) }
    var lyricSearching by remember { mutableStateOf(false) }
    var lyricMenu by remember { mutableStateOf(false) }
    var lyricPicker by remember { mutableStateOf(false) }
    val lyricBinding = remember(song?.id, lyricsVersion) { song?.let(vm.container.lyrics::binding) }
    val reloadLyrics = { force: Boolean -> forceLyrics = force; lyricsVersion++ }
    var dragging by remember(song?.id) { mutableStateOf<Float?>(null) }
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState { if (live) 1 else 2 }
    val cover = rememberLocalCover(song, 1024)
    val playFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(song != null) { if (song != null) runCatching { playFocus.requestFocus() } }
    val lyrics by produceState<List<LrcLine>>(emptyList(), song?.id, lyricsVersion) {
        value = emptyList()
        lyricSearching = true
        try { song?.let { value = vm.container.lyrics.load(it, force = forceLyrics) } }
        finally { lyricSearching = false; forceLyrics = false }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight && maxWidth >= 560.dp
        val tall = maxHeight >= 520.dp
        PlayerBackdrop(song, cover)
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Vertical))) {
            Row(Modifier.fillMaxWidth().height(if (wide) 56.dp else 52.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) { Icon(Icons.Default.KeyboardArrowDown, "返回", Modifier.size(30.dp)) }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    if (live || wide) Text(if (live) "正在直播" else "正在播放", style = MaterialTheme.typography.titleSmall)
                    else listOf("封面", "歌词").forEachIndexed { i, t ->
                        val on = pager.currentPage == i
                        Text(t, style = MaterialTheme.typography.titleSmall, color = Color.White.copy(alpha = if (on) 1f else 0.5f), fontWeight = if (on) FW.Bold else FW.Medium,
                            modifier = Modifier.tvFocus(CircleShape).clip(CircleShape).clickable { scope.launch { pager.animateScrollToPage(i) } }.padding(horizontal = 14.dp, vertical = 12.dp))
                    }
                }
                if (!live && (wide || pager.currentPage == 1)) Box {
                    IconButton(onClick = { lyricMenu = true }, enabled = song != null) { Icon(AppIcons.Lyrics, "歌词选项") }
                    DropdownMenu(lyricMenu, { lyricMenu = false }) {
                        lyricBinding?.let { b ->
                            Text(if (b.hidden) "当前：不显示歌词" else "当前：手动指定 · ${vm.container.plugins.pluginName(b.pluginId)}\n${b.title} / ${b.artist}",
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                            HorizontalDivider()
                        }
                        DropdownMenuItem(text = { Text("手动搜索歌词…") }, leadingIcon = { Icon(Icons.Default.Search, null) }, onClick = { lyricMenu = false; lyricPicker = true })
                        DropdownMenuItem(text = { Text(if (lyricBinding != null) "恢复自动匹配" else "重新自动匹配") }, leadingIcon = { Icon(Icons.Default.Refresh, null) }, enabled = !lyricSearching, onClick = {
                            lyricMenu = false; song?.let(vm.container.lyrics::unbind); reloadLyrics(true)
                        })
                        if (lyricBinding?.hidden != true) DropdownMenuItem(text = { Text("这首歌不显示歌词") }, leadingIcon = { Icon(Icons.Default.Close, null) }, onClick = {
                            lyricMenu = false; song?.let(vm.container.lyrics::hide); reloadLyrics(false)
                        })
                    }
                }
                IconButton(onClick = { showQueue = true }) { Icon(AppIcons.QueueMusicMirrored, "播放队列") }
                IconButton(onClick = { menuSong = song }, enabled = song != null) { Icon(Icons.Default.MoreVert, "歌曲操作") }
            }
            val current = song
            if (current == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { EmptyHint("还没有正在播放的歌曲") }
            } else {
                val info: @Composable () -> Unit = {
                    Column {
                        Text(current.title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(current.artist + if (current.album.isBlank()) "" else " · ${current.album}", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(Modifier.padding(top = 8.dp).heightIn(min = 26.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (live) Badge("直播")
                            else if (current.pluginId != null) {
                                val canPick = vm.container.plugins.supports(current.pluginId, "getQualities")
                                Row(Modifier.tvFocus(CircleShape).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).clickable(enabled = canPick) { showQuality = true }.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(AppIcons.GraphicEq, null, Modifier.size(14.dp))
                                    Text(" ${quality?.label ?: "解析中 / 默认"}", style = MaterialTheme.typography.labelMedium)
                                    if (canPick) Icon(Icons.Default.ArrowDropDown, null, Modifier.size(16.dp))
                                }
                                if (preview) Badge("仅试听片段", filled = false, color = Color(0xFFFFB74D))
                            }
                        }
                    }
                }
                val seekBar: @Composable () -> Unit = {
                    if (!live) Column {
                        Slider(value = dragging ?: position.toFloat().coerceIn(0f, duration.coerceAtLeast(1).toFloat()), onValueChange = { dragging = it },
                            valueRange = 0f..duration.coerceAtLeast(1).toFloat(), enabled = duration > 0,
                            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.25f), disabledThumbColor = Color.White.copy(alpha = 0.4f), disabledActiveTrackColor = Color.White.copy(alpha = 0.4f), disabledInactiveTrackColor = Color.White.copy(alpha = 0.15f)),
                            onValueChangeFinished = { dragging?.let { player.seek(it.toLong()) }; dragging = null })
                        Row(Modifier.fillMaxWidth().offset(y = (-6).dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(formatTime(dragging?.toLong() ?: position), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.65f))
                            Text(if (duration > 0) formatTime(duration) else "未知时长", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.65f))
                        }
                    }
                }
                val controls: @Composable () -> Unit = {
                    Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = if (wide) 8.dp else 14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        IconToggleButton(checked = shuffle, onCheckedChange = { player.toggleShuffle() }, Modifier.size(52.dp)) { Icon(AppIcons.Shuffle, if (shuffle) "关闭随机播放" else "开启随机播放", tint = if (shuffle) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.7f)) }
                        IconButton(onClick = { player.previous() }, Modifier.size(56.dp)) { Icon(AppIcons.SkipPrevious, "上一首", Modifier.size(38.dp)) }
                        IconButton(onClick = { player.togglePlay() }, Modifier.focusRequester(playFocus).size(if (wide && !tall) 64.dp else 70.dp).clip(CircleShape).background(Color.White)) { Icon(if (playing) AppIcons.Pause else Icons.Default.PlayArrow, if (playing) "暂停" else "播放", Modifier.size(40.dp), tint = Color(0xFF0D0D12)) }
                        IconButton(onClick = { player.next() }, Modifier.size(56.dp)) { Icon(AppIcons.SkipNext, "下一首", Modifier.size(38.dp)) }
                        IconButton(onClick = { player.cycleRepeat() }, Modifier.size(52.dp)) { Icon(if (repeat == Player.REPEAT_MODE_ONE) AppIcons.RepeatOne else AppIcons.Repeat, when (repeat) { Player.REPEAT_MODE_ONE -> "单曲循环"; Player.REPEAT_MODE_ALL -> "列表循环"; else -> "循环关闭" }, tint = if (repeat == Player.REPEAT_MODE_OFF) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.primary) }
                    }
                }
                val lyricsPane: @Composable () -> Unit = {
                    if (live) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("直播中 · 无歌词", color = Color.White.copy(alpha = 0.5f), style = MaterialTheme.typography.titleMedium) }
                    else if (lyricSearching) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color.White) }
                    else LyricsView(lyrics, position, showTranslation, hidden = lyricBinding?.hidden == true, search = { lyricPicker = true },
                        restore = { song?.let(vm.container.lyrics::unbind); reloadLyrics(false) }) { player.seek(it) }
                }
                if (wide) Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                            val side = minOf(maxWidth, maxHeight)
                            SongArt(current, cover, Modifier.size(side).shadow(24.dp, RoundedCornerShape(20.dp)), RoundedCornerShape(20.dp))
                        }
                        Spacer(Modifier.height(8.dp))
                        info()
                        if (tall) { Spacer(Modifier.height(6.dp)); seekBar(); controls() } else Spacer(Modifier.height(8.dp))
                    }
                    Column(Modifier.weight(1.1f).fillMaxHeight()) {
                        Box(Modifier.weight(1f).fillMaxWidth()) { lyricsPane() }
                        if (!tall) { seekBar(); controls() }
                    }
                } else {
                    HorizontalPager(pager, Modifier.fillMaxWidth().weight(1f), userScrollEnabled = !live) { page ->
                        if (page == 0) Box(Modifier.fillMaxSize().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
                            SongArt(current, cover, Modifier.fillMaxWidth().aspectRatio(1f).shadow(28.dp, RoundedCornerShape(24.dp)), RoundedCornerShape(24.dp))
                        } else Box(Modifier.fillMaxSize().padding(horizontal = 28.dp), contentAlignment = Alignment.Center) { lyricsPane() }
                    }
                    if (!live) Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.Center) {
                        repeat(2) { i -> Box(Modifier.padding(3.dp).size(if (pager.currentPage == i) 14.dp else 6.dp, 6.dp).clip(CircleShape).background(Color.White.copy(alpha = if (pager.currentPage == i) 0.9f else 0.35f))) }
                    }
                    Column(Modifier.padding(horizontal = 28.dp)) {
                        Spacer(Modifier.height(14.dp))
                        info(); Spacer(Modifier.height(10.dp)); seekBar(); controls()
                    }
                }
            }
        }
    }
    if (lyricPicker) song?.let { current -> LyricPickerSheet(vm, current, { lyricPicker = false }) { reloadLyrics(false) } }
    if (showQuality && !live) song?.let { current -> current.pluginId?.let { id -> QualityDialog(vm, current, id) { showQuality = false } } }
    if (showQueue) ModalBottomSheet(onDismissRequest = { showQueue = false }, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Text("播放队列 · ${queue.size} 首", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp))
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 480.dp)) {
            itemsIndexed(queue) { index, item ->
                val cur = item.id == song?.id
                ListItem(colors = ListItemDefaults.colors(containerColor = Color.Transparent), headlineContent = { Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (cur) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) }, supportingContent = { Text(item.artist, maxLines = 1) },
                    leadingContent = { if (cur) EqualizerBars(playing) else Text("${index + 1}", color = MaterialTheme.colorScheme.onSurfaceVariant) }, trailingContent = { IconButton(onClick = { showQueue = false; menuSong = item }) { Icon(Icons.Default.MoreVert, "歌曲操作") } }, modifier = Modifier.tvFocus(RoundedCornerShape(12.dp), 1.02f).clickable { player.select(index); showQueue = false })
            }
        }
        Spacer(Modifier.height(24.dp))
    }
    menuSong?.let { SongActions(vm, it, null) { menuSong = null } }
}

@Composable
private fun LyricsView(lines: List<LrcLine>, position: Long, showTranslation: Boolean, hidden: Boolean, search: () -> Unit, restore: () -> Unit, seek: (Long) -> Unit) {
    if (lines.isEmpty()) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (hidden) "已设置这首歌不显示歌词" else "暂无歌词", style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.7f))
            if (!hidden) Text("可手动搜索，或在音乐同目录放置同名 .lrc 文件", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.5f), modifier = Modifier.padding(top = 6.dp))
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hidden) OutlinedButton(onClick = restore) { Text("恢复显示") }
                OutlinedButton(onClick = search) { Icon(Icons.Default.Search, null, Modifier.size(18.dp)); Text(" 手动搜索歌词") }
            }
        }
        return
    }
    val state = rememberLazyListState()
    val current = LrcParser.currentIndex(lines, position)
    LaunchedEffect(current, lines, showTranslation) {
        if (current >= 0 && !state.isScrollInProgress) state.animateScrollToItem((current - 2).coerceAtLeast(0))
    }
    LazyColumn(state = state, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 48.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        itemsIndexed(lines) { index, line ->
            val on = index == current
            val color by animateColorAsState(if (on) Color.White else Color.White.copy(alpha = 0.42f), label = "lyric")
            Column(Modifier.fillMaxWidth().focusProperties { canFocus = false }.clip(RoundedCornerShape(10.dp)).clickable { seek(line.timeMs) }.padding(vertical = 2.dp)) {
                Text(line.text.ifEmpty { "♪" }, color = color, fontWeight = if (on) FW.Bold else FW.SemiBold, fontSize = if (on) 26.sp else 19.sp, lineHeight = if (on) 34.sp else 26.sp)
                if (showTranslation) line.translation?.let { Text(it, modifier = Modifier.padding(top = 4.dp), fontSize = if (on) 15.sp else 13.sp, color = Color.White.copy(alpha = if (on) 0.75f else 0.32f)) }
            }
        }
    }
}

private fun formatTime(ms: Long): String = "%d:%02d".format(ms.coerceAtLeast(0) / 60_000, ms.coerceAtLeast(0) / 1000 % 60)
