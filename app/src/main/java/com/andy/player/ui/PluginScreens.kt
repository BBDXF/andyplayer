@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.andy.player.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import com.andy.player.plugins.Album
import com.andy.player.plugins.PluginJson
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.WorkInfo
import com.andy.player.data.Song
import com.andy.player.plugins.InstalledPlugin

@Composable
fun OnlineScreen(vm: AppViewModel) {
    val installed by vm.container.plugins.plugins.collectAsStateWithLifecycle()
    val plugins = installed.filter { it.enabled && it.metadata.type == "music" }
    val selectedId by vm.onlinePluginId.collectAsStateWithLifecycle()
    val query by vm.onlineQuery.collectAsStateWithLifecycle()
    val songs by vm.onlineSongs.collectAsStateWithLifecycle()
    val loading by vm.onlineLoading.collectAsStateWithLifecycle()
    val hasMore by vm.onlineHasMore.collectAsStateWithLifecycle()
    val albums by vm.onlineAlbums.collectAsStateWithLifecycle()
    val categories by vm.onlineCategories.collectAsStateWithLifecycle()
    val category by vm.onlineCategory.collectAsStateWithLifecycle()
    val section by vm.onlineSection.collectAsStateWithLifecycle()
    val searchType by vm.onlineSearchType.collectAsStateWithLifecycle()
    val currentPlugin = plugins.find { it.metadata.id == selectedId }
    val categoryGroup = categories.find { it.contains(category) } ?: categories.firstOrNull()
    val sections = listOf("recommend" to "推荐", "search" to "搜索", "link" to "打开链接").filter { (key, _) ->
        val method = when (key) { "recommend" -> "recommend"; "search" -> "search"; else -> "resolveUrl" }
        currentPlugin?.metadata?.capabilities?.contains(method) == true
    }
    val opener = LocalAlbumOpener.current
    var linkText by remember(selectedId) { mutableStateOf("") }
    var linkBusy by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Song?>(null) }
    LaunchedEffect(plugins.map { it.metadata.id }) {
        if (plugins.none { it.metadata.id == selectedId }) vm.selectOnlinePlugin(plugins.firstOrNull()?.metadata?.id)
    }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("在线音乐") })
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(plugins.sortedByDescending { it.builtin }, key = { it.metadata.id }) { plugin ->
                FilterChip(selected = selectedId == plugin.metadata.id, onClick = { vm.selectOnlinePlugin(plugin.metadata.id) }, label = { Text(plugin.metadata.name) })
            }
        }
        if (plugins.isEmpty()) EmptyHint("没有已启用的音乐插件，请到设置导入或安装示例插件")
        else {
            if (sections.isNotEmpty()) TabRow(selectedTabIndex = sections.indexOfFirst { it.first == section }.coerceAtLeast(0)) {
                sections.forEach { (key, title) -> Tab(selected = section == key, onClick = { vm.onlineSection.value = key; vm.loadOnline(reset = true) }, text = { Text(title) }) }
            }
            if (section == "link") {
                OutlinedTextField(linkText, { linkText = it }, label = { Text(if (selectedId == "builtin.radio.cn") "HTTP/HTTPS 直播流地址" else "分享链接") }, placeholder = { Text(if (selectedId == "builtin.radio.cn") "https://… .m3u8 / .mp3 / .aac" else "歌曲 / 专辑 / 收藏夹 / 合集 URL") }, modifier = Modifier.fillMaxWidth().padding(16.dp))
                Button(onClick = { selectedId?.let { id -> vm.action {
                    linkBusy = true
                    try {
                        val result = vm.container.plugins.resolveUrl(id, linkText)
                        result.album?.let { opener(id, it) }
                        result.song?.let { vm.container.player.play(listOf(it)) }
                    } finally { linkBusy = false }
                } } }, enabled = linkText.isNotBlank() && !linkBusy, modifier = Modifier.padding(horizontal = 16.dp)) { Text("打开链接") }
                if (linkBusy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
            } else {
                if (section == "recommend" && categories.isNotEmpty()) {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(categories, key = { it.id }) { entry -> FilterChip(selected = entry.contains(category), onClick = { vm.onlineCategory.value = entry.firstLeaf().id; vm.loadOnline(reset = true) }, label = { Text(entry.name) }) }
                    }
                    if (categoryGroup?.children?.isNotEmpty() == true) LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(categoryGroup.children, key = { it.id }) { child -> FilterChip(selected = child.id == category, onClick = { vm.onlineCategory.value = child.id; vm.loadOnline(reset = true) }, label = { Text(child.name) }) }
                    }
                }
                if (section == "search") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(query, { vm.onlineQuery.value = it }, placeholder = { Text(if (selectedId == "builtin.radio.cn") "搜索电台名称" else "搜索名称") }, singleLine = true, modifier = Modifier.weight(1f))
                        TextButton(onClick = { vm.loadOnline(reset = true) }, enabled = !loading && query.isNotBlank()) { Text("搜索") }
                    }
                    if (currentPlugin?.metadata?.searchTypes.orEmpty().size > 1) Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        currentPlugin?.metadata?.searchTypes.orEmpty().forEach { key ->
                            val title = when (key) { "playlist" -> "歌单"; "album" -> "专辑"; else -> "单曲" }
                            FilterChip(selected = searchType == key, onClick = { vm.onlineSearchType.value = key; vm.loadOnline(reset = true) }, label = { Text(title) })
                        }
                    }
                }
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
                LazyColumn(Modifier.fillMaxSize()) {
                    if (!loading && songs.isEmpty() && albums.isEmpty()) item { EmptyHint(if (query.isBlank() && section == "search") "输入关键词开始搜索；专辑搜索支持 UP 主页 URL / mid:数字" else "暂无结果，可刷新或选择其他插件") }
                    items(albums, key = { "album:${it.id}" }) { album -> AlbumRow(album) { selectedId?.let { opener(it, album) } } }
                    items(songs, key = { it.id }) { song -> SongRow(song, { vm.container.player.play(songs, songs.indexOf(song)) }, { selected = song }) }
                    item { Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.Center) {
                        if (hasMore) TextButton(onClick = { vm.loadOnline() }, enabled = !loading) { Text("加载更多") }
                        else if (songs.isNotEmpty() || albums.isNotEmpty()) Text("已显示全部结果", style = MaterialTheme.typography.labelSmall)
                        if (!hasMore && section == "recommend") TextButton(onClick = { vm.loadOnline(reset = true) }, enabled = !loading) { Text("刷新") }
                    } }
                }
            }
        }
    }
    selected?.let { SongActions(vm, it, null) { selected = null } }
}

@Composable
fun PluginSettings(vm: AppViewModel, openDetail: (String) -> Unit = {}) {
    val context = LocalContext.current
    val plugins by vm.container.plugins.plugins.collectAsStateWithLifecycle()
    val logs by vm.container.plugins.logs.collectAsStateWithLifecycle()
    val downloads by vm.downloads.collectAsStateWithLifecycle()
    val order by vm.container.plugins.lyricsOrder.collectAsStateWithLifecycle()
    val lyricsPlugins = remember(plugins, order) { vm.container.plugins.orderedLyrics(enabledOnly = false) }
    val showTranslation by vm.container.lyricsSettings.showTranslation.collectAsStateWithLifecycle()
    var viewed by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<InstalledPlugin?>(null) }
    var busy by remember { mutableStateOf(false) }
    val folder by vm.container.downloads.folderState.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.action { busy = true; try { vm.container.plugins.import(it); vm.message.value = "插件已导入并启用" } finally { busy = false } } }
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) result.data?.data?.let { uri -> vm.action {
            val flags = (result.data?.flags ?: 0) and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            require(flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION != 0) { "未获得写入权限" }
            context.contentResolver.takePersistableUriPermission(uri, flags)
            vm.container.downloads.setFolder(uri); vm.message.value = "下载目录已加入音乐库"
        } }
    }
    Column(Modifier.fillMaxWidth()) {
        Text("插件与下载", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
        Text("插件可访问网络并执行 JavaScript，仅导入可信来源。", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
        Row(Modifier.padding(horizontal = 8.dp)) {
            TextButton(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !busy) { Text("导入 .js 插件") }
            TextButton(onClick = { vm.action { busy = true; try { vm.container.plugins.installSamples(); vm.message.value = "示例插件已安装" } finally { busy = false } } }, enabled = !busy) { Text("安装示例插件") }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        TextButton(onClick = { viewed = "*" }, modifier = Modifier.padding(horizontal = 8.dp)) { Text("全部插件日志（含导入失败）") }
        ListItem(headlineContent = { Text("显示翻译") }, supportingContent = { Text("译文在原文下方显示；关闭不影响歌词缓存") }, trailingContent = { Switch(showTranslation, { vm.container.lyricsSettings.setShowTranslation(it) }) })
        (plugins.filter { it.metadata.type != "lyrics" } + lyricsPlugins).forEach { plugin -> key(plugin.metadata.id) {
            val priority = lyricsPlugins.indexOfFirst { it.metadata.id == plugin.metadata.id }
            if (priority == 0) {
                Text("歌词优先级", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
                Text("在线来源自己的歌词优先；其余按以下顺序查找。调整后可在播放器重新搜索歌词。", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
            }
            ListItem(headlineContent = { Text(plugin.metadata.name + if (plugin.builtin) " · 内置" else "") }, supportingContent = { Text("${plugin.metadata.version} · ${if (plugin.metadata.type == "music") "音乐" else "歌词优先级 ${priority + 1}"}\n${plugin.metadata.id}") }, trailingContent = {
                Switch(plugin.enabled, { enabled -> vm.action { vm.container.plugins.setEnabled(plugin.metadata.id, enabled) } })
            })
            FlowRow(Modifier.padding(horizontal = 8.dp)) {
                TextButton(onClick = { openDetail(plugin.metadata.id) }) { Text("配置 / 登录") }
                TextButton(onClick = { viewed = plugin.metadata.id }) { Text("查看日志") }
                if (!plugin.builtin) TextButton(onClick = { deleting = plugin }) { Text("删除") }
                if (plugin.metadata.type == "lyrics") {
                    TextButton(onClick = { vm.action { vm.container.plugins.moveLyrics(plugin.metadata.id, -1) } }, enabled = priority > 0) { Text("上移") }
                    TextButton(onClick = { vm.action { vm.container.plugins.moveLyrics(plugin.metadata.id, 1) } }, enabled = priority < lyricsPlugins.lastIndex) { Text("下移") }
                }
                if (plugin.metadata.type == "music" && vm.container.plugins.supports(plugin.metadata.id, "getQualities")) {
                    var preferenceDialog by remember { mutableStateOf(false) }
                    val preferred by vm.container.plugins.preferredQualities.collectAsStateWithLifecycle()
                    val known by vm.container.plugins.knownQualities.collectAsStateWithLifecycle()
                    val quality = preferred[plugin.metadata.id]?.takeUnless { it == "highest" }
                    val label = known[plugin.metadata.id]?.find { it.id == quality }?.label ?: quality ?: "最高可用"
                    TextButton(onClick = { preferenceDialog = true }) { Text("默认音质：$label") }
                    if (preferenceDialog) QualityDialog(vm, null, plugin.metadata.id, preferenceOnly = true) { preferenceDialog = false }
                }
            }
        } }
        ListItem(headlineContent = { Text("下载目录") }, supportingContent = { Text(folder?.let(Uri::decode) ?: "尚未设置，首次下载时选择") }, trailingContent = {
            TextButton(onClick = { folderPicker.launch(treeIntent()) }) { Text("选择") }
        })
        downloads.takeLast(10).reversed().forEach { work ->
            val title = work.progress.getString("title") ?: work.outputData.getString("title") ?: "音乐下载"
            val percent = work.progress.getInt("percent", 0)
            ListItem(headlineContent = { Text(title) }, supportingContent = { Text(when (work.state) {
                WorkInfo.State.SUCCEEDED -> "已完成并加入音乐库"
                WorkInfo.State.FAILED -> work.outputData.getString("error") ?: "下载失败"
                WorkInfo.State.RUNNING -> if (percent < 0) "正在下载" else "正在下载 $percent%"
                WorkInfo.State.CANCELLED -> "已取消"
                else -> "等待网络/任务调度"
            }) }, trailingContent = { if (!work.state.isFinished) IconButton(onClick = { vm.container.downloads.work.cancelWorkById(work.id) }) { Icon(Icons.Default.Close, "取消下载") } })
        }
    }
    viewed?.let { id -> AlertDialog(onDismissRequest = { viewed = null }, title = { Text("插件日志：$id") }, text = {
        LazyColumn(Modifier.heightIn(max = 420.dp)) {
            val records = logs.filter { id == "*" || it.pluginId == id }.asReversed()
            if (records.isEmpty()) item { Text("暂无日志") }
            items(records) { log -> Text("${java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.CHINA).format(java.util.Date(log.time))} [${log.pluginId}/${log.level}] ${log.message}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 6.dp)) }
        }
    }, confirmButton = { TextButton(onClick = { viewed = null }) { Text("关闭") } }) }
    deleting?.let { plugin -> AlertDialog(onDismissRequest = { deleting = null }, title = { Text("删除插件？") }, text = { Text("删除「${plugin.metadata.name}」及其存储。歌单中的来源记录保留，但需重新安装同 id 插件才能播放。") },
        confirmButton = { TextButton(onClick = { vm.action { vm.container.plugins.delete(plugin.metadata.id) }; deleting = null }) { Text("删除") } }, dismissButton = { TextButton(onClick = { deleting = null }) { Text("取消") } }) }
}

private fun treeIntent() = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)

@Composable
fun DownloadFolderPicker(vm: AppViewModel) {
    val context = LocalContext.current
    val pending by vm.downloadFolderRequest.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) result.data?.data?.let { uri -> vm.action {
            val flags = (result.data?.flags ?: 0) and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            require(flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION != 0) { "未获得写入权限" }
            context.contentResolver.takePersistableUriPermission(uri, flags)
            vm.setDownloadFolder(uri)
        } } else vm.cancelPendingDownloads()
    }
    pending?.let { song -> AlertDialog(onDismissRequest = { vm.cancelPendingDownloads() }, title = { Text("选择下载目录") }, text = { Text("下载「${song.title}」等所选歌曲前请选择可写文件夹。该目录会自动加入音乐库。") },
        confirmButton = { TextButton(onClick = { picker.launch(treeIntent()) }) { Text("选择文件夹") } }, dismissButton = { TextButton(onClick = { vm.cancelPendingDownloads() }) { Text("取消") } }) }
}
