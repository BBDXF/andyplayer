# 安迪音乐 AndyPlayer · Phase 2

Android 本地优先音乐播放器。界面为中文；最低 Android 8.0（API 26），目标 Android 15（API 35）。

## 已实现

- **本地音乐库**：系统 SAF 选择多个文件夹、持久读取授权；直接通过 `DocumentsContract` 查询递归扫描，不逐文件调用 `DocumentFile.listFiles`。支持识别 mp3、flac、m4a、aac、ogg、opus、wav、ape 扩展名。
- **增量扫描**：URI 与修改时间未变则跳过标签读取；修改时间未知（0）时重新读取；完整遍历成功后才删除失踪记录。重新扫描进度和错误在设置中显示，权限丢失可移除并重新授权。
- **标签**：`MediaMetadataRetriever` 读取标题、歌手、专辑、时长，缺失时使用「歌手 - 歌名」文件名，未知歌手回退；最小 Latin-1/GBK 乱码修复。歌手分组拆分 `/`、`、`、`&`、`;`、`feat.`，原始歌手字段保留。
- **歌单**：按根文件夹及相对目录、按歌手动态计算，不写入自动歌单；我的歌单支持创建、重命名、删除，歌曲长按或更多菜单添加/移除。移除库文件夹不删除原文件。
- **播放**：Media3 ExoPlayer + `MediaSessionService` 后台播放、系统媒体通知、音频焦点、拔耳机暂停、唤醒锁；前台 `MediaController` 提供播放状态、位置、队列、随机与循环的 StateFlow。任意歌曲列表可作为队列。
- **网络流**：设置中的「打开网络流/M3U URL」支持 HTTP/HTTPS 音频、HLS、`.m3u`/`.m3u8` 播放列表，支持 EXTINF 标题及相对 URL。HLS 清单交给 ExoPlayer，不拆分媒体片段。
- **歌词**：音乐同目录同名 `.lrc`，UTF-8 严格校验，失败回退 GBK；多时间戳、毫秒/百分秒、offset、排序；同步滚动高亮，点击歌词跳转。
- **搜索**：fzf v1 风格前向子序列匹配与反向收缩，词边界、分隔符、驼峰、连续字符加分、首字奖励、间隔惩罚；空格 AND、逐词 smart-case、180 ms 防抖；标题/歌手/专辑/文件名结果排序及匹配字高亮。不同词可匹配不同字段。
- **界面**：歌单、搜索、在线、设置底栏；迷你播放器、完整播放器、内嵌封面、进度条、队列底部面板、歌词切换；Android 13+ 请求通知权限。
- **持久队列**：Room v2（含 v1→v2 非破坏性迁移）保存完整歌曲、当前索引/位置、随机模式/实际顺序、循环；队列/曲目/暂停等事件、播放期间每 5 秒、onTaskRemoved/onDestroy 写入。服务重启跳过失踪本地文件，恢复已准备但暂停的队列。
- **QuickJS 插件**：独立上下文与单线程，15 秒调用超时；同步 OkHttp HTTP、日志环形缓冲、按插件持久 JSON storage。设置支持 .js 导入/启停/删除/日志/安装示例。
- **在线页**：已启用音乐插件选择、推荐与搜索分页、播放/加入队列/添加到歌单/下载。在线来源持久化，播放时延迟调用 getMediaSource；按歌曲隔离 headers，支持 HLS 分段。
- **下载**：WorkManager CoroutineWorker + OkHttp、前台进度通知、可取消；用户选择 SAF 下载目录，自动加入音乐库；安全文件名、MIME/URL 扩展名、完成后直接入库。
- **歌词插件**：没有本地歌词时按已启用插件顺序查询并缓存；播放器支持「重新搜索歌词」。完整开发文档：[docs/PLUGIN_API.md](docs/PLUGIN_API.md)。
- **内置哔哩哔哩**：启动自动安装/更新，可禁用不可删除。音乐排行/热门、WBI 搜索、BV 分 P、UP 合集、收藏夹链接；DASH/FLAC/Dolby 音频选择及备用 CDN 地址。只访问公开可用资源，不绕过登录/会员/版权限制。
- **统一在线与专辑**：插件选择 chips、按能力显示推荐分类/搜索/打开链接；单曲/专辑搜索切换、Coil 封面、专辑分页与完整批量播放/添加/下载。统一歌曲菜单含下一首播放及音质选择。
- **音质偏好**：按插件保存默认最高可用或指定音质，当前在线项切换音质保留位置与播放状态；播放器显示实际音质，下载使用插件默认值。
- **内置网易云音乐**：推荐歌单/排行榜、单曲/专辑/歌单搜索、按 trackIds 顺序每页补全 100 首歌单、链接解析、五档音质与来源自带歌词；无 URL 明确提示版权/VIP，试听有 Toast/播放器和下载命名标记。
- **内置歌词**：网易云、QQ、酷我默认启用，设置可调优先级/启停；共享标题/多歌手/时长匹配，合并原文与翻译，支持「显示翻译」开关。[curl 实测记录](docs/NETEASE_LYRICS_LIVE_CHECK.md)。
- **插件配置 / 手动认证**：插件声明变量生成详情表单，密码显示切换、保存/清除；Keystore AES-GCM 加密全部变量/头规则，实时 env 与配置变更钩子，日志和错误脱敏。按实际域名为 API/播放/下载注入头、Cookie 按键合并并防止跨域重定向泄露。配置不导出。
- **登录分类**：手动 Bilibili/网易云 Cookie 后显示账号状态、我的收藏夹/本人合集、每日推荐/我的歌单。QQ 歌词有 Cookie 时先尝试登录搜索；网页登录仅保留禁用入口，尚未实现。[匿名每日推荐检查](docs/PLUGIN_AUTH_LIVE_CHECK.md)。
- **国内电台**：内置蜻蜓、喜马拉雅、云听及 Radio Browser CN，来源/省份/分类两级 chips、搜索聚合、蜻蜓 HMAC-MD5 与云听动态签名/播放刷新、央广静态降级。直播显示徽标，无下载/音质/歌词/历史位置恢复。[curl 实测](docs/RADIO_LIVE_CHECK.md)。

## 架构

手动依赖注入：`AndyApplication` 持有 `AppContainer`，不依赖 Hilt。

```text
app/src/main/java/com/andy/player/
├── AndyApplication.kt       # AppContainer：Room、扫描器、播放器、歌词、网络流
├── MainActivity.kt          # Compose 入口、通知权限
├── data/                   # Room 实体、DAO、数据库；外键级联清理歌单关联
├── library/                # SAF 增量扫描、标签/文件名/歌手处理
├── player/                 # MediaSessionService、PlayerConnection、M3U 与网络流
├── lyrics/                 # LRC 解析、SAF sidecar 读取
├── search/                 # 无 Android 依赖的 FuzzyMatcher
├── plugins/                # QuickJS 生命周期、JSON 协议、HTTP/storage/log 主机
├── downloads/              # SAF 目录设置、WorkManager 下载、安全文件名
└── ui/                     # Navigation、ViewModel、Compose 页面
```

Room 保存 `MusicFolder`、`Song`、`Playlist`、`PlaylistSongCrossRef`、`PlaybackState`。Room schema 导出到 `app/schemas/`。`Song.isOnline/pluginId/sourceJson` 和 sealed `Destination.Online` 已接入实际插件运行时。QuickJS 采用 Maven Central 可解析的最新 `wang.harlon.quickjs:wrapper-android:3.2.3`，未使用 Cash fallback。

## 构建（Linux / macOS / Windows / CI）

只需 **JDK 17** 与 **Android SDK**（platforms;android-35、build-tools;35.0.0），Gradle Wrapper 自动获取 Gradle 8.9。依赖通过 Google Maven、Maven Central 获取，版本集中在 `gradle/libs.versions.toml`。

1. 设置 `JAVA_HOME` 指向 JDK 17，并把 Java 加入 PATH。
2. 在项目根目录创建被 gitignore 的 `local.properties`，填写 SDK 路径：

   ```properties
   sdk.dir=/your/path/to/Android/Sdk
   ```

   Windows 可使用正斜杠：`sdk.dir=C:/Users/you/AppData/Local/Android/Sdk`；或者在 CI 设置 `ANDROID_HOME` / `ANDROID_SDK_ROOT` 并省略该文件。请预先接受 Android SDK licenses。

3. Linux / macOS / CI：

   ```sh
   ./gradlew :app:assembleDebug :app:testDebugUnitTest
   ```

   Windows PowerShell / CMD：

   ```powershell
   .\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
   ```

4. APK：`app/build/outputs/apk/debug/app-debug.apk`；测试报告：`app/build/reports/tests/testDebugUnitTest/index.html`。

本机验证使用 `/home/andy/Android/Sdk` 和共享 Gradle 缓存；它们不影响跨平台源码，不需要硬编码全局 Gradle 安装。JUnit4 覆盖模糊匹配（排序/位置/AND/smart-case）、LRC、M3U、文件名/歌手拆分/乱码工具。

### 本次环境验证记录

`/usr/bin/java` 为 Java 17，但系统对应目录缺少 `jlink`，不能满足 AGP 的完整 JDK 要求；PATH 中另一个工具链为 Java 27。因此仅在本项目被忽略的 `.local-build/jdk17/` 中解压了 Temurin **JDK 17.0.21** 用于构建，没有修改系统 Java、Android SDK 或其他项目。此目录不是源码依赖，在任何已有完整 JDK 17 的机器上都不需要它。

本机复现命令（先进入本项目根目录）：

```sh
JAVA_HOME="$PWD/.local-build/jdk17" \
PATH="$PWD/.local-build/jdk17/bin:$PATH" \
GRADLE_USER_HOME=/home/andy/ai_home/car_xfl/.local-build/vehicle-toolbox/gradle-home \
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

最新验证：**79 项测试全部通过，0 失败、0 错误、0 跳过**。包括 HMAC RFC2202、蜻蜓/云听固定签名、电台映射/刷新/镜像/静态降级、分类 groups 与直播队列位置，以及原有配置/安全/歌词/搜索测试；所有 JUnit/Rhino 测试不联网。设备 Keystore/JNI/UI/Live edge 仍需实机验证，curl 实测另记于 docs。现有 platform-tools/license 警告不影响 APK/JVM 测试，本次未安装 SDK 包。

本机首次下载 Rhino 时，项目内 Temurin 的信任库未识别当前 Maven TLS 证书链，曾使用 `-Djavax.net.ssl.trustStore=/etc/ssl/certs/java/cacerts` 指定已有系统 Java 信任库完成下载；没有关闭 TLS 校验或修改系统证书。依赖缓存后，上面的原构建命令已再次通过。此项为本机诊断参数，不是跨平台工程依赖。

## 使用

1. 设置 → 添加音乐文件夹 → 系统选择目录并授权，自动扫描。继续添加其他目录即可合并音乐库。
2. 歌单 → 文件夹 / 歌手 → 点歌曲开始播放。更多按钮或长按加入自己的歌单。
3. 点击迷你播放器进入完整播放器；右上角切换歌词或打开播放队列。
4. 修改音乐文件后到设置重新扫描；修改时间由文件提供程序提供。
5. 网络地址通常直接播放，扩展名为 `.m3u` / `.m3u8` 时下载播放列表识别（最大 2 MB）。
6. 设置 → 安装示例插件 → 在线选择音乐插件，搜索或推荐；歌曲更多菜单可加入歌单、队列或下载。示例歌词是占位 API，正常情况下返回 null。
7. 首次下载选择可写 SAF 目录；完成后在本地文件夹歌单查看。下载失败信息和取消按钮在设置，插件错误同时显示在 Snackbar 与日志。
8. 在线 → 哔哩哔哩 → 音乐排行/热门、单曲/专辑搜索；「打开链接」粘贴 BV 号、ml 收藏夹或完整 UP 合集链接。UP 主页进入合集目录，选择具体合集后可批量操作。
9. 当前歌曲点击播放器音质标签，选择音质或设为插件默认；设置页也可更改默认音质。未登录通常只显示公开可用音质。
10. 在线选择网易云可切换单曲/专辑/歌单。来源自己的歌词优先，其余按歌词优先级查询；调优先级后可手动重新搜索，缓存不会自动删除。
11. 设置 → 插件「配置 / 登录」，粘贴本人浏览器 Cookie 并保存；账号信息和个人分类会刷新，可选额外域名头规则。网页登录按钮暂不可用。Cookie 会过期，需手动更新，不要安装不可信插件。
12. 在线 → 国内电台 → 选择来源和省份/分类，点击收听。搜索聚合蜻蜓/Radio Browser，也可找到此前浏览过的云听/喜马拉雅电台；「打开链接」可输入直播流 URL。关闭应用后恢复仍在直播默认位置，不从旧位置回放。

## 已知边界

- 文件扩展名可识别不等于系统/ExoPlayer 支持所有编码，尤其 APE 与部分 WAV/FLAC 变体取决于设备解码能力；失败通过界面提示。
- 首次大型库扫描在应用 ViewModel 协程执行，不是持久后台任务；进程被杀后需重新扫描。取消/目录遍历失败不执行该根目录的删除对账；不提供自动文件监控。扫描更新与删除通过 Room 事务统一提交。
- 直接输入网络流不是插件来源，不会自动解析过期签名；插件歌曲会重新解析。M3U 不支持认证头、PLS、递归列表、非 HTTP URL；HLS 标准清单由 Media3 处理。下载仅支持完整音频文件，不合并 HLS/直播或 DRM。
- 持久队列在崩溃/强杀时可能损失最后约 5 秒位置；启动时逐个验证本地 URI，大型队列或慢 SAF 提供程序可能增加启动时间。
- 歌词优先 SAF sidecar，再缓存/插件；暂不读取内嵌 USLT、逐字歌词。没有歌词时显示说明。
- 插件 JS 调用超时后隔离上下文；当前 wrapper 无原生中断，纯 JS 死循环可能仍占用隔离线程，最多 4 个超时后要求重启。仅安装可信插件，详见 API 文档安全边界。
- 哔哩哔哩是非稳定第三方 API，可能受风控、验证码、地区、会员/版权限制；仅手动 Cookie，无网页登录/续期，不保证 Hi-Res/Dolby。DURL 降级可能含视频轨，不做转码/音轨分离；b23 短链暂不支持。
- 专辑批量操作会完整分页（上限 1000 页/约 2 万首），大型列表需等待；UP 合集目录本身不直接跨所有子合集批量下载。主媒体 URL 的 403/404 会尝试备用地址，不会任意重写 HLS 分段路径。
- 网易云匿名可能仅标准音质、试听或空 URL；支持本人 Cookie，不解锁版权/VIP。QQ 匿名新搜索 req.code=2001，使用旧搜索，有 Cookie 时再尝试 musicu；酷我采用可用 openapi，后端可能改变。
- Config 在磁盘上加密但可信插件可读取 env 明文；日志脱敏无法对抗恶意插件/任意变换，原有 storage 仍是明文，不要复制凭据到其中。清除本地配置不会撤销网站会话或擦掉正在播放的缓冲；Keystore 失效需清除重填。
- 电台接口/站点可能失效或受地域限制，目录健康标志不保证音频。云听播放 key 的真实 TTL 未知，按播放时刷新处理；节目名是目录快照。Radio Browser 社区目录可能含视频/旧链接，部分 PLS/无扩展名流仍不兼容；不录制直播。
- 歌词匹配为启发式，重名/版本差异仍可能误匹配；试听片段不保证与完整歌词起始偏移一致。具体短码可能需要网页 JS，建议使用完整链接。
- GBK 修复是保守启发式，不是完整编码检测；某些自然西欧字符串仍可能误判。多歌手拆分可能拆开名称中本来包含的分隔符。
- 没有实体设备/模拟器 UI 自动化测试；构建和 JVM 测试不能代替 SAF 提供程序、蓝牙耳机、锁屏通知和不同设备音频焦点的实机验证。

## 路线图

- **Phase 2 已实现**：QuickJS 协议、在线推荐/搜索/添加/下载、持久队列；内置哔哩哔哩/网易云、专辑/歌单/合集、链接、音质与备用地址；网易云/QQ/酷我歌词、翻译和优先级。
- **后续**：支持硬中断的插件运行时或独立插件进程、更细的网络权限、加密凭证存储、更多编码和元数据兼容、大型媒体库与队列启动优化、HLS 离线下载。
- **DLNA**：明确推迟，不包含在 Phase 1 或当前 QuickJS 接入工作中。

## CI 与发布

`.github/workflows/ci.yml`：推送到 `main` 和 PR 时运行单元测试并构建 APK（作为 artifact 上传）；推送 `v*` 标签（如 `v0.1.0`）时会校验标签格式，以标签版本号构建并创建 GitHub Release 附带 APK。

可选签名 Secrets：`ANDROID_KEYSTORE_BASE64`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD`；未配置时 release 包使用 debug key 签名。
