@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.andy.player.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.*
import com.andy.player.data.Playlist
import com.andy.player.data.Song
import com.andy.player.search.FuzzyMatch
import kotlinx.coroutines.flow.flowOf
import com.andy.player.plugins.PluginJson
import com.google.gson.JsonParser
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

@Composable
fun PlayerApp(vm: AppViewModel) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val message by vm.message.collectAsStateWithLifecycle()
    val error by vm.container.player.error.collectAsStateWithLifecycle()
    val pluginMessage by vm.container.plugins.message.collectAsStateWithLifecycle()
    DownloadFolderPicker(vm)
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.message.value = null } }
    LaunchedEffect(error) { error?.let { snackbar.showSnackbar(it); vm.container.player.clearError() } }
    LaunchedEffect(pluginMessage) { pluginMessage?.let {
        if (it == "仅试听片段") android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_SHORT).show()
        else snackbar.showSnackbar(it)
        vm.container.plugins.clearMessage()
    } }
    val tabs = listOf(Destination.Library to "歌单", Destination.Search to "搜索", Destination.Online to "在线", Destination.Settings to "设置")
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (route != Destination.Player.route) Column {
                MiniPlayer(vm) { nav.navigate(Destination.Player.route) { launchSingleTop = true } }
                NavigationBar {
                    tabs.forEachIndexed { index, (destination, title) ->
                        NavigationBarItem(selected = route == destination.route || (route == Destination.Album.route && destination == Destination.Online), onClick = {
                            nav.navigate(destination.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }, icon = { Icon(when (index) { 0 -> Icons.Default.LibraryMusic; 1 -> Icons.Default.Search; 2 -> Icons.Default.Public; else -> Icons.Default.Settings }, title) }, label = { Text(title) })
                    }
                }
            }
        },
    ) { padding ->
        CompositionLocalProvider(LocalAlbumOpener provides { id, album -> nav.navigate(Destination.Album.path(id, album)) }) {
        NavHost(nav, Destination.Library.route, Modifier.padding(padding)) {
            composable(Destination.Library.route) {
                LibraryScreen(vm) { kind, key, title -> nav.navigate(Destination.Songs.path(kind, key, title)) }
            }
            composable(Destination.Search.route) { SearchScreen(vm) }
            composable(Destination.Online.route) { OnlineScreen(vm) }
            composable(Destination.Settings.route) { SettingsScreen(vm) { nav.navigate(Destination.PluginDetail.path(it)) } }
            composable(Destination.Songs.route) { backStack ->
                val kind = backStack.arguments?.getString("kind").orEmpty()
                val key = backStack.arguments?.getString("key").orEmpty()
                val title = backStack.arguments?.getString("title").orEmpty()
                val folderGroups by vm.folderGroups.collectAsStateWithLifecycle()
                val artists by vm.artistGroups.collectAsStateWithLifecycle()
                val all by vm.songs.collectAsStateWithLifecycle()
                val playlistFlow = remember(kind, key) { if (kind == "playlist") vm.container.dao.playlistSongs(key.toLongOrNull() ?: -1) else flowOf(emptyList()) }
                val playlistSongs by playlistFlow.collectAsStateWithLifecycle(emptyList())
                val songs = when (kind) {
                    "folder" -> folderGroups.find { it.key == key }?.songs.orEmpty()
                    "artist" -> artists.find { it.key == key }?.songs.orEmpty()
                    "playlist" -> playlistSongs
                    else -> all
                }
                SongListScreen(vm, title, songs, if (kind == "playlist") key.toLongOrNull() else null) { nav.popBackStack() }
            }
            composable(Destination.Player.route) { FullPlayerScreen(vm) { nav.popBackStack() } }
            composable(Destination.PluginDetail.route) { stack -> PluginDetailScreen(vm, stack.arguments?.getString("id").orEmpty()) { nav.popBackStack() } }
            composable(Destination.Album.route) { stack ->
                val plugin = stack.arguments?.getString("plugin").orEmpty()
                val album = remember(stack.arguments) { runCatching { PluginJson.album(JsonParser.parseString(stack.arguments?.getString("payload"))) }.getOrNull() }
                if (album != null) AlbumDetailScreen(vm, plugin, album) { nav.popBackStack() }
                else EmptyHint("专辑参数无效，请返回重新打开")
            }
        }
        }
    }
}

@Composable
private fun LibraryScreen(vm: AppViewModel, open: (String, String, String) -> Unit) {
    val folders by vm.folderGroups.collectAsStateWithLifecycle()
    val artists by vm.artistGroups.collectAsStateWithLifecycle()
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val songs by vm.songs.collectAsStateWithLifecycle()
    var section by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<Playlist?>(null) }
    var creating by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<Playlist?>(null) }
    var deleting by remember { mutableStateOf<Playlist?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("我的音乐") }, actions = { IconButton(onClick = { creating = true }) { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, "新建歌单") } })
        TabRow(selectedTabIndex = section) {
            listOf("文件夹", "歌手", "我的歌单").forEachIndexed { index, title -> Tab(selected = section == index, onClick = { section = index }, text = { Text(title) }) }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            item { ListItem(headlineContent = { Text("全部歌曲") }, supportingContent = { Text("${songs.size} 首") }, leadingContent = { Icon(Icons.Default.MusicNote, null) }, modifier = Modifier.combinedClickable(onClick = { open("all", "all", "全部歌曲") })) }
            when (section) {
                0, 1 -> {
                    val groups = if (section == 0) folders else artists
                    if (groups.isEmpty()) item { EmptyHint("还没有音乐，请到设置添加音乐文件夹并扫描") }
                    items(groups, key = { it.key }) { group ->
                        ListItem(headlineContent = { Text(group.name) }, supportingContent = { Text("${group.songs.size} 首") },
                            leadingContent = { Icon(if (section == 0) Icons.Default.Folder else Icons.Default.Person, null) },
                            modifier = Modifier.combinedClickable(onClick = { open(if (section == 0) "folder" else "artist", group.key, group.name) }))
                    }
                }
                else -> {
                    if (playlists.isEmpty()) item { EmptyHint("点击右上角创建自己的歌单") }
                    items(playlists, key = { it.id }) { playlist ->
                        ListItem(headlineContent = { Text(playlist.name) }, leadingContent = { Icon(Icons.AutoMirrored.Filled.QueueMusic, null) },
                            trailingContent = { IconButton(onClick = { menu = playlist }) { Icon(Icons.Default.MoreVert, "歌单操作") } },
                            modifier = Modifier.combinedClickable(onClick = { open("playlist", playlist.id.toString(), playlist.name) }, onLongClick = { menu = playlist }))
                    }
                }
            }
        }
    }
    if (creating || editing != null) TextInputDialog(if (creating) "新建歌单" else "重命名歌单", "歌单名称", editing?.name.orEmpty(), { creating = false; editing = null }) { value ->
        if (creating) vm.createPlaylist(value) else editing?.let { vm.renamePlaylist(it.id, value) }
        creating = false; editing = null
    }
    menu?.let { playlist ->
        AlertDialog(onDismissRequest = { menu = null }, title = { Text(playlist.name) }, text = {
            Column {
                TextButton(onClick = { editing = playlist; menu = null }) { Text("重命名") }
                TextButton(onClick = { deleting = playlist; menu = null }) { Text("删除歌单") }
            }
        }, confirmButton = { TextButton(onClick = { menu = null }) { Text("取消") } })
    }
    deleting?.let { playlist -> AlertDialog(onDismissRequest = { deleting = null }, title = { Text("删除歌单？") }, text = { Text("只删除「${playlist.name}」，不会删除音乐文件。") },
        confirmButton = { TextButton(onClick = { vm.deletePlaylist(playlist.id); deleting = null }) { Text("删除") } }, dismissButton = { TextButton(onClick = { deleting = null }) { Text("取消") } }) }
}

@Composable
private fun SongListScreen(vm: AppViewModel, title: String, songs: List<Song>, playlistId: Long?, back: () -> Unit) {
    var selected by remember { mutableStateOf<Song?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) }, navigationIcon = { IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") } })
        TextButton(onClick = { vm.container.player.play(songs) }, enabled = songs.isNotEmpty(), modifier = Modifier.padding(horizontal = 8.dp)) {
            Icon(Icons.Default.PlayArrow, null); Text("播放全部 · ${songs.size} 首")
        }
        LazyColumn {
            if (songs.isEmpty()) item { EmptyHint("这里还没有歌曲") }
            items(songs, key = { it.id }) { song -> SongRow(song, { vm.container.player.play(songs, songs.indexOf(song)) }, { selected = song }) }
        }
    }
    selected?.let { song -> SongActions(vm, song, playlistId) { selected = null } }
}

@Composable
private fun SearchScreen(vm: AppViewModel) {
    val query by vm.query.collectAsStateWithLifecycle()
    val results by vm.searchResults.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<Song?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("搜索音乐") })
        OutlinedTextField(value = query, onValueChange = { vm.query.value = it }, singleLine = true,
            placeholder = { Text("歌名、歌手、专辑、文件名") }, leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { vm.query.value = "" }) { Icon(Icons.Default.Close, "清空") } },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        Text("模糊匹配 · 空格分词同时满足 · 大写区分大小写", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(16.dp))
        LazyColumn {
            if (query.isBlank()) item { EmptyHint("输入关键词开始搜索") }
            else if (results.isEmpty()) item { EmptyHint("没有匹配的歌曲") }
            items(results, key = { it.song.id }) { hit ->
                SongRow(hit.song, { vm.container.player.play(results.map { it.song }, results.indexOf(hit)) }, { selected = hit.song }, hit)
            }
        }
    }
    selected?.let { song -> SongActions(vm, song, null) { selected = null } }
}

@Composable
internal fun SongRow(song: Song, click: () -> Unit, longClick: () -> Unit, hit: SearchHit? = null) {
    ListItem(
        headlineContent = { Text(highlight(song.title, hit?.title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Column {
                Text(highlight(song.artist, hit?.artist) + AnnotatedString(if (PluginJson.isLive(song)) " · 直播" else "") + AnnotatedString(if (song.album.isBlank()) "" else " · ") + highlight(song.album, hit?.album), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (hit?.file != null) Text(highlight(song.fileName, hit.file), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                PluginJson.albumRef(song)?.let { album ->
                    val open = LocalAlbumOpener.current
                    TextButton(onClick = { song.pluginId?.let { open(it, album) } }, contentPadding = PaddingValues(0.dp)) { Text("查看专辑", style = MaterialTheme.typography.labelSmall) }
                }
            }
        }, leadingContent = { if (song.isOnline) Artwork(PluginJson.artwork(song), "歌曲封面", Modifier.size(48.dp)) else Icon(Icons.Default.MusicNote, null) },
        trailingContent = { IconButton(onClick = longClick) { Icon(Icons.Default.MoreVert, "歌曲操作") } },
        modifier = Modifier.combinedClickable(onClick = click, onLongClick = longClick),
    )
}

@Composable
private fun highlight(text: String, match: FuzzyMatch?): AnnotatedString {
    val color = MaterialTheme.colorScheme.primary
    return buildAnnotatedString {
        append(text)
        match?.positions?.filter { it in text.indices }?.forEach { addStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold), it, it + 1) }
    }
}

@Composable
internal fun SongActions(vm: AppViewModel, song: Song, playlistId: Long?, dismiss: () -> Unit) {
    var adding by remember { mutableStateOf(false) }
    var quality by remember { mutableStateOf(false) }
    val open = LocalAlbumOpener.current
    if (adding) AddSongsToPlaylistDialog(vm, listOf(song), dismiss)
    else if (quality && song.pluginId != null) QualityDialog(vm, song, song.pluginId, dismiss = dismiss)
    else AlertDialog(onDismissRequest = dismiss, title = { Text(song.title) }, text = {
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            TextButton(onClick = { vm.container.player.play(listOf(song)); dismiss() }) { Text("播放") }
            TextButton(onClick = { vm.container.player.enqueue(song, next = true); vm.message.value = "将在下一首播放"; dismiss() }) { Text("下一首播放") }
            TextButton(onClick = { vm.container.player.enqueue(song); vm.message.value = "已加入队列"; dismiss() }) { Text("加入队列") }
            TextButton(onClick = { adding = true }) { Text("添加到歌单") }
            if (song.isOnline && !PluginJson.isLive(song)) TextButton(onClick = { vm.downloadSong(song); dismiss() }) { Text("下载") }
            if (song.pluginId != null && !PluginJson.isLive(song) && vm.container.plugins.supports(song.pluginId, "getQualities")) TextButton(onClick = { quality = true }) { Text("选择音质") }
            PluginJson.albumRef(song)?.let { album -> TextButton(onClick = { song.pluginId?.let { open(it, album) }; dismiss() }) { Text("打开专辑") } }
            if (playlistId != null) TextButton(onClick = { vm.removeFromPlaylist(playlistId, song); dismiss() }) { Text("从此歌单移除") }
        }
    }, confirmButton = { TextButton(onClick = dismiss) { Text("取消") } })
}

@Composable
private fun SettingsScreen(vm: AppViewModel, openPlugin: (String) -> Unit) {
    val context = LocalContext.current
    val folders by vm.folders.collectAsStateWithLifecycle()
    val progress by vm.container.scanner.progress.collectAsStateWithLifecycle()
    val opening by vm.openingStream.collectAsStateWithLifecycle()
    var urlDialog by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<com.andy.player.data.MusicFolder?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) result.data?.data?.let { uri ->
            vm.action {
                val flags = (result.data?.flags ?: 0) and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                context.contentResolver.takePersistableUriPermission(uri, flags and Intent.FLAG_GRANT_READ_URI_PERMISSION)
                vm.container.scanner.addFolder(uri)
                vm.container.scanner.scan()
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("设置") })
        LazyColumn {
            item { Text("音乐库", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp)) }
            item { ListItem(headlineContent = { Text("添加音乐文件夹") }, supportingContent = { Text("使用系统文件选择器，可添加多个文件夹") }, leadingContent = { Icon(Icons.Default.CreateNewFolder, null) },
                modifier = Modifier.combinedClickable(onClick = {
                    picker.launch(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION))
                })) }
            items(folders, key = { it.uri }) { folder -> ListItem(headlineContent = { Text(folder.name) }, supportingContent = { Text(Uri.decode(folder.uri), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                trailingContent = { IconButton(onClick = { removing = folder }) { Icon(Icons.Default.DeleteOutline, "移除文件夹") } }) }
            item {
                ListItem(headlineContent = { Text(if (progress.running) "正在扫描…" else "重新扫描") }, supportingContent = { Text("发现 ${progress.visited} 首 · 更新 ${progress.updated} 首\n${progress.message}") }, leadingContent = { Icon(Icons.Default.Refresh, null) },
                    modifier = Modifier.combinedClickable(enabled = !progress.running, onClick = { vm.rescan() }))
                if (progress.running) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            }
            item { HorizontalDivider(Modifier.padding(16.dp)) }
            item { PluginSettings(vm, openPlugin) }
            item { HorizontalDivider(Modifier.padding(16.dp)) }
            item { ListItem(headlineContent = { Text("打开网络流/M3U URL") }, supportingContent = { Text(if (opening) "正在加载播放列表…" else "支持 HTTP、HTTPS、HLS 与 M3U 播放列表") }, leadingContent = { Icon(Icons.Default.Link, null) }, modifier = Modifier.combinedClickable(enabled = !opening, onClick = { urlDialog = true })) }
            item { Text("安迪音乐 · Phase 2\n本地优先，无需账户。仅安装可信插件。", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(24.dp)) }
        }
    }
    if (urlDialog) TextInputDialog("打开网络流/M3U URL", "https://…", "", { urlDialog = false }) { url -> vm.openStream(url); urlDialog = false }
    removing?.let { folder ->
        AlertDialog(onDismissRequest = { removing = null }, title = { Text("移除文件夹？") }, text = { Text("从音乐库移除「${folder.name}」及关联歌单记录，不会删除原始文件。") },
            confirmButton = { TextButton(onClick = {
                vm.action {
                    vm.container.scanner.removeFolder(folder.uri)
                    vm.container.downloads.clearFolderIfMatches(folder.uri)
                    runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(folder.uri), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                }
                removing = null
            }) { Text("移除") } }, dismissButton = { TextButton(onClick = { removing = null }) { Text("取消") } })
    }
}

@Composable
fun TextInputDialog(title: String, label: String, initial: String, dismiss: () -> Unit, confirm: (String) -> Unit) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(onDismissRequest = dismiss, title = { Text(title) }, text = { OutlinedTextField(value, { value = it }, label = { Text(label) }, singleLine = true) },
        confirmButton = { TextButton(onClick = { confirm(value) }, enabled = value.isNotBlank()) { Text("确定") } }, dismissButton = { TextButton(onClick = dismiss) { Text("取消") } })
}

@Composable
fun EmptyHint(text: String) { Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp)) }
