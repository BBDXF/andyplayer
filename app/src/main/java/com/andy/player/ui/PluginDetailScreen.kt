@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.andy.player.ui

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.andy.player.plugins.config.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Form contents are memory-only Compose state: never navigation args or rememberSaveable. */
@Composable
fun PluginDetailScreen(vm: AppViewModel, id: String, back: () -> Unit) {
    val installed by vm.container.plugins.plugins.collectAsStateWithLifecycle()
    val plugin = installed.find { it.metadata.id == id }
    val scope = rememberCoroutineScope()
    var values by remember(id) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var rules by remember(id) { mutableStateOf<List<HeaderRule>>(emptyList()) }
    var busy by remember(id) { mutableStateOf(false) }
    var ready by remember(id) { mutableStateOf(false) }
    var failedLoad by remember(id) { mutableStateOf(false) }
    var status by remember(id) { mutableStateOf<String?>(null) }
    var info by remember(id) { mutableStateOf<PluginUserInfo?>(null) }
    var infoLoading by remember(id) { mutableStateOf(false) }
    var clearDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    DisposableEffect(context) {
        val window = (context as? Activity)?.window
        val wasSecure = window?.attributes?.flags?.and(WindowManager.LayoutParams.FLAG_SECURE) != 0
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (!wasSecure) window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    suspend fun refreshInfo() {
        infoLoading = true
        try { info = vm.container.plugins.getUserInfo(id) }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { status = vm.container.plugins.safeMessage(id, e.localizedMessage ?: "查询登录状态失败"); info = null }
        finally { infoLoading = false }
    }
    LaunchedEffect(id, plugin?.metadata?.userVariables) {
        if (plugin == null) return@LaunchedEffect
        ready = false; failedLoad = false
        try {
            val config = withContext(Dispatchers.IO) { vm.container.plugins.config(id) }
            values = plugin.metadata.userVariables.associate { it.key to config.variables[it.key].orEmpty() }
            rules = config.headers
        } catch (e: Exception) { failedLoad = true; status = vm.container.plugins.safeMessage(id, e.localizedMessage ?: "读取配置失败") }
        ready = true
        if (!failedLoad) refreshInfo()
    }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(plugin?.metadata?.name ?: "插件配置") }, navigationIcon = { IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") } })
        if (busy || !ready || infoLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (plugin == null) EmptyHint("插件不存在或正在初始化")
        else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                ListItem(headlineContent = { Text(if (!plugin.enabled) "插件已禁用" else if (!vm.container.plugins.supports(id, "getUserInfo")) "此插件未提供账户状态" else if (infoLoading) "查询登录状态…" else info?.name ?: "未登录") },
                    supportingContent = { Text(if (info?.vip == true) "VIP / 大会员" else "当前仅支持手动粘贴 Cookie，不会自动续期") },
                    leadingContent = { Artwork(info?.avatar, "用户头像", Modifier.size(48.dp)) }, trailingContent = {
                        IconButton(onClick = { scope.launch { refreshInfo() } }, enabled = !infoLoading && plugin.enabled) { Icon(Icons.Default.Refresh, "刷新登录状态") }
                    })
                Text("配置在 Android Keystore AES-GCM 下加密保存。仅安装可信插件；插件可读取自己配置。", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(16.dp))
                status?.let { Text(it, color = if (failedLoad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 16.dp)) }
            }
            item {
                Text("用户变量", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
                if (plugin.metadata.userVariables.isEmpty()) Text("此插件没有声明用户变量，可使用下方域名请求头规则。", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
                plugin.metadata.userVariables.forEach { variable -> key(variable.key) {
                    ConfigInput(values[variable.key].orEmpty(), { values = values + (variable.key to it) }, variable.name, variable.secret, variable.multiline, enabled = ready && !busy && !failedLoad)
                    variable.hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp)) }
                } }
            }
            item {
                Text("自定义请求头", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
                Text("仅发送到匹配域名。*.example.com 只匹配子域，根域需单独规则。后面的规则优先，Cookie 按键合并。", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
            }
            rules.forEachIndexed { index, rule -> item {
                Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Column {
                        Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("规则 ${index + 1}", Modifier.weight(1f))
                            IconButton(onClick = { rules = rules.filterIndexed { at, _ -> at != index } }, enabled = !busy) { Icon(Icons.Default.DeleteOutline, "删除请求头规则") }
                        }
                        ConfigInput(rule.domainPattern, { text -> rules = rules.mapIndexed { at, old -> if (at == index) old.copy(domainPattern = text) else old } }, "域名：music.163.com / *.bilibili.com", false, false, ready && !busy && !failedLoad)
                        ConfigInput(rule.headerName, { text -> rules = rules.mapIndexed { at, old -> if (at == index) old.copy(headerName = text) else old } }, "请求头：Cookie / Authorization", false, false, ready && !busy && !failedLoad)
                        ConfigInput(rule.value, { text -> rules = rules.mapIndexed { at, old -> if (at == index) old.copy(value = text) else old } }, "值（敏感）", true, false, ready && !busy && !failedLoad)
                    }
                }
            } }
            item {
                TextButton(onClick = { rules = rules + HeaderRule("", "", "") }, enabled = ready && !busy && !failedLoad && rules.size < 32, modifier = Modifier.padding(horizontal = 16.dp)) { Text("添加请求头规则") }
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { scope.launch {
                        busy = true
                        try {
                            val config = PluginUserConfig(values.filterValues { it.isNotEmpty() }, rules.map { it.copy(domainPattern = it.domainPattern.trim(), headerName = it.headerName.trim()) })
                            status = vm.container.plugins.saveConfig(id, config) ?: "配置已加密保存，已即时生效"
                            refreshInfo()
                        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                        catch (e: Exception) { status = vm.container.plugins.safeMessage(id, e.localizedMessage ?: "保存失败") }
                        finally { busy = false }
                    } }, enabled = ready && !busy && !failedLoad) { Text("保存") }
                    OutlinedButton(onClick = { clearDialog = true }, enabled = !busy) { Text("清除配置") }
                }
                if (plugin.metadata.login != null) OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.padding(horizontal = 16.dp)) { Text("网页登录（即将支持）") }
                Text("所有变量与请求头均不导出；退出页面会丢弃未保存的编辑。清除后，已缓冲音频可能仍可播放，后续请求会使用新配置。", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(16.dp))
            }
        }
    }
    if (clearDialog) AlertDialog(onDismissRequest = { clearDialog = false }, title = { Text("清除插件配置？") }, text = { Text("删除此插件保存的变量与请求头。不会删除歌单和插件脚本。") },
        confirmButton = { TextButton(onClick = { clearDialog = false; scope.launch {
            busy = true
            try {
                status = vm.container.plugins.clearConfig(id) ?: "配置已清除"
                values = emptyMap(); rules = emptyList(); failedLoad = false; ready = true
                refreshInfo()
            } catch (e: Exception) { status = vm.container.plugins.safeMessage(id, e.localizedMessage ?: "清除失败") }
            finally { busy = false }
        } }) { Text("清除") } }, dismissButton = { TextButton(onClick = { clearDialog = false }) { Text("取消") } })
}

@Composable
private fun ConfigInput(value: String, changed: (String) -> Unit, label: String, secret: Boolean, multiline: Boolean, enabled: Boolean) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(value, changed, label = { Text(label) }, enabled = enabled, singleLine = !multiline, minLines = if (multiline) 2 else 1, maxLines = if (multiline) 5 else 1,
        visualTransformation = if (secret && !visible) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else KeyboardType.Text),
        trailingIcon = { if (secret) IconButton(onClick = { visible = !visible }) { Icon(if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility, if (visible) "隐藏内容" else "显示内容") } },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
}
