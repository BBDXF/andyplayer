@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.andy.player.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Album
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.andy.player.data.Playlist
import com.andy.player.data.Song
import com.andy.player.plugins.Album
import com.andy.player.plugins.AudioQuality
import com.andy.player.plugins.PluginJson

val LocalAlbumOpener = staticCompositionLocalOf<(String, Album) -> Unit> { { _, _ -> } }

@Composable
fun Artwork(url: String?, description: String?, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = MaterialTheme.shapes.medium, tonalElevation = 3.dp) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Album, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!url.isNullOrBlank()) AsyncImage(url, description, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

@Composable
fun AlbumRow(album: Album, open: () -> Unit) {
    ListItem(headlineContent = { Text(album.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(album.artist + if (album.count > 0) " · ${album.count} 首" else " · 专辑/合集", maxLines = 1) },
        leadingContent = { Artwork(album.artwork, "专辑封面", Modifier.size(56.dp)) }, modifier = Modifier.clickable(onClick = open))
}

@Composable
fun AlbumDetailScreen(root: AppViewModel, pluginId: String, initial: Album, back: () -> Unit) {
    val vm: AlbumViewModel = viewModel(factory = AlbumViewModel.Factory(root.container, pluginId, initial))
    val album by vm.album.collectAsStateWithLifecycle()
    val songs by vm.songs.collectAsStateWithLifecycle()
    val albums by vm.albums.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val hasMore by vm.hasMore.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val open = LocalAlbumOpener.current
    var selected by remember { mutableStateOf<Song?>(null) }
    var adding by remember { mutableStateOf<List<Song>?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("专辑详情") }, navigationIcon = { IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") } })
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.fillMaxSize()) {
            item { Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Artwork(album.artwork, "专辑封面", Modifier.size(100.dp))
                Column(Modifier.weight(1f).padding(start = 16.dp)) {
                    Text(album.title, style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(album.artist, style = MaterialTheme.typography.bodyMedium)
                    Text(if (album.count > 0) "${album.count} 首 · 已加载 ${songs.size} 首" else "已加载 ${songs.size} 首", style = MaterialTheme.typography.labelMedium)
                }
            } }
            if (album.description.isNotBlank()) item { Text(album.description, modifier = Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall) }
            item { Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                TextButton(onClick = { vm.allSongs { root.container.player.play(it) } }, enabled = !loading && songs.isNotEmpty(), modifier = Modifier.weight(1f)) { Text("播放全部") }
                TextButton(onClick = { vm.allSongs { adding = it } }, enabled = !loading && songs.isNotEmpty(), modifier = Modifier.weight(1f)) { Text("添加全部到歌单") }
                TextButton(onClick = { vm.allSongs { root.downloadAll(it) } }, enabled = !loading && songs.isNotEmpty() && songs.none(PluginJson::isLive), modifier = Modifier.weight(1f)) { Text("下载全部") }
            } }
            error?.let { item { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) } }
            items(albums, key = { "album:${it.id}" }) { child -> AlbumRow(child) { open(pluginId, child) } }
            items(songs, key = { it.id }) { song -> SongRow(song, { root.container.player.play(songs, songs.indexOf(song)) }, { selected = song }) }
            item { Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.Center) {
                if (hasMore) TextButton(onClick = { vm.loadNext() }, enabled = !loading) { Text(if (error == null) "加载更多" else "重试") }
                else Text("已加载全部", style = MaterialTheme.typography.labelSmall)
            } }
        }
    }
    selected?.let { SongActions(root, it, null) { selected = null } }
    adding?.let { list -> AddSongsToPlaylistDialog(root, list) { adding = null } }
}

@Composable
fun AddSongsToPlaylistDialog(vm: AppViewModel, songs: List<Song>, dismiss: () -> Unit) {
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    if (creating) TextInputDialog("新建歌单并添加", "歌单名称", "", dismiss) { name ->
        vm.action {
            val id = vm.container.dao.createPlaylist(Playlist(name = name.trim()))
            vm.container.dao.upsert(songs.filter { it.isOnline })
            vm.container.dao.appendSongs(id, songs.map { it.id })
            vm.message.value = "已添加 ${songs.size} 首到歌单"
        }
        dismiss()
    } else AlertDialog(onDismissRequest = dismiss, title = { Text("添加 ${songs.size} 首到歌单") }, text = {
        LazyColumn(Modifier.heightIn(max = 360.dp)) {
            item { TextButton(onClick = { creating = true }) { Text("＋ 新建歌单") } }
            items(playlists, key = { it.id }) { playlist -> TextButton(onClick = { vm.addAllToPlaylist(playlist.id, songs); dismiss() }) { Text(playlist.name) } }
        }
    }, confirmButton = { TextButton(onClick = dismiss) { Text("取消") } })
}

@Composable
fun QualityDialog(vm: AppViewModel, song: Song?, pluginId: String, preferenceOnly: Boolean = false, dismiss: () -> Unit) {
    if (song?.let(PluginJson::isLive) == true) {
        AlertDialog(onDismissRequest = dismiss, title = { Text("直播") }, text = { Text("直播电台不支持音质选择") }, confirmButton = { TextButton(onClick = dismiss) { Text("关闭") } })
        return
    }
    val known by vm.container.plugins.knownQualities.collectAsStateWithLifecycle()
    val preferred by vm.container.plugins.preferredQualities.collectAsStateWithLifecycle()
    var qualities by remember { mutableStateOf(known[pluginId].orEmpty()) }
    var loading by remember { mutableStateOf(false) }
    var setDefault by remember { mutableStateOf(false) }
    var manual by remember { mutableStateOf(preferred[pluginId]?.takeUnless { it == "highest" }.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(song?.id, pluginId) {
        val reference = song ?: vm.container.player.current.value?.takeIf { it.pluginId == pluginId } ?: vm.onlineSongs.value.firstOrNull { it.pluginId == pluginId }
        if (reference != null && vm.container.plugins.supports(pluginId, "getQualities") && vm.container.plugins.plugins.value.any { it.enabled && it.metadata.id == pluginId }) {
            loading = true
            try { qualities = vm.container.plugins.qualities(reference) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { error = e.localizedMessage }
            finally { loading = false }
        }
    }
    fun choose(id: String) {
        vm.action {
            if (preferenceOnly || setDefault) vm.container.plugins.setPreferredQuality(pluginId, id)
            if (!preferenceOnly && song != null) vm.container.player.changeQuality(song, id)
        }
        dismiss()
    }
    AlertDialog(onDismissRequest = dismiss, title = { Text(if (preferenceOnly) "插件默认音质" else "选择音质") }, text = {
        Column {
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Text(if (preferenceOnly) "默认最高可用；未登录时只列出可访问的音质。" else "当前歌曲切换后保留位置与暂停状态；其他歌曲选择后播放。", style = MaterialTheme.typography.bodySmall)
            if (!preferenceOnly) Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(setDefault, { setDefault = it }); Text("设为此插件默认音质") }
            LazyColumn(Modifier.heightIn(max = 260.dp)) {
                items((listOf(AudioQuality("highest", "最高可用（自动）")) + qualities.asReversed()).distinctBy { it.id }, key = { it.id }) { quality ->
                    TextButton(onClick = { choose(quality.id) }, modifier = Modifier.fillMaxWidth()) { Text(quality.label) }
                }
            }
            if (preferenceOnly) {
                OutlinedTextField(manual, { manual = it }, singleLine = true, label = { Text("自定义音质 ID（可选）") })
                TextButton(onClick = { choose(manual.ifBlank { "highest" }) }) { Text("保存默认音质") }
            }
        }
    }, confirmButton = { TextButton(onClick = dismiss) { Text("取消") } })
}
