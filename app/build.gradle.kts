plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}
// Local builds: derive the version from git (e.g. "0.2.1" on a tag, "0.2.1-3-gabc1234-dirty" otherwise)
// so the About page never shows a stale hard-coded value. CI still passes -PappVersionName/-PappVersionCode.
fun git(vararg args: String): String? = runCatching {
    providers.exec { commandLine("git", *args); isIgnoreExitValue = true }.standardOutput.asText.get().trim()
}.getOrNull()?.takeIf { it.isNotEmpty() }
android {
    namespace = "com.andy.player"
    compileSdk = 35
    buildToolsVersion = "35.0.0"
    defaultConfig {
        applicationId = "com.andy.player"
        minSdk = 23
        targetSdk = 35
        versionCode = (findProperty("appVersionCode") as String?)?.toInt() ?: git("rev-list", "--count", "HEAD")?.toIntOrNull() ?: 1
        versionName = (findProperty("appVersionName") as String?) ?: git("describe", "--tags", "--dirty")?.removePrefix("v") ?: "0.0.0-dev"
    }
    val ksFile = System.getenv("ANDROID_KEYSTORE_FILE")
    signingConfigs {
        create("release") {
            if (ksFile != null && file(ksFile).exists()) {
                storeFile = file(ksFile)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            } else {
                // No release keystore configured: fall back to the debug key so the APK is installable.
                initWith(getByName("debug"))
            }
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }
    buildFeatures { compose = true }
    sourceSets.getByName("test").resources.srcDir("src/main/assets")
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    applicationVariants.all {
        val variant = this
        outputs.all {
            (this as com.android.build.gradle.internal.api.BaseVariantOutputImpl).outputFileName =
                "AndyPlayer-${variant.versionName}-${variant.buildType.name}.apk"
        }
    }
}
// Builtin (non-example) plugins are fetched from mmplayer at build time, so this
// private repo only keeps the example plugins. Offline builds reuse an existing copy.
val mmPlayerPluginsUrl = "https://github.com/BBDXF/mmplayer/archive/refs/heads/dev-plugin.zip"
val nonExamplePlugins = listOf(
    "music-bilibili.js", "music-netease.js", "music-radio-cn.js",
    "music-audius.js", "music-invidious.js", "music-navidrome.js", "music-qqmusic.js", "music-kugou.js", "music-kuwo.js", "music-radio-browser.js",
    "lyrics-netease.js", "lyrics-qq.js", "lyrics-kuwo.js", "lrclib.js",
)

val syncBuiltinPlugins by tasks.registering {
    group = "build"
    description = "Fetch the non-example builtin plugins from mmplayer into src/main/assets/plugins."
    outputs.upToDateWhen { false }
    doLast {
        val assetDir = File(project.projectDir, "src/main/assets/plugins").apply { mkdirs() }
        val present = nonExamplePlugins.count { File(assetDir, it).exists() }
        if (present == nonExamplePlugins.size) {
            logger.lifecycle("Builtin plugins already present (${nonExamplePlugins.size}).")
            return@doLast
        }
        val cache = File(project.buildDir, "plugin-cache").apply { mkdirs() }
        val zip = File(cache, "mmplayer-dev-plugin.zip")
        val downloadOk = runCatching {
            providers.exec {
                commandLine("curl", "-fsSL", "--connect-timeout", "20", "--max-time", "120", "-o", zip, mmPlayerPluginsUrl)
            }.result.get()
        }.isSuccess
        if (downloadOk) {
            val extract = File(cache, "extract").apply { deleteRecursively(); mkdirs() }
            providers.exec { commandLine("unzip", "-q", "-o", zip, "-d", extract) }.result.get()
            val root = extract.listFiles()?.firstOrNull { it.isDirectory }
            val src = if (root != null) File(root, "plugins") else null
            var copied = 0
            if (src != null) {
                for (f in nonExamplePlugins) {
                    val from = File(src, f)
                    if (from.exists()) {
                        from.copyTo(File(assetDir, f), overwrite = true)
                        copied++
                    }
                }
            }
            if (copied < nonExamplePlugins.size) {
                logger.warn("Fetched ${copied}/${nonExamplePlugins.size} non-example plugins from mmplayer; missing ${nonExamplePlugins.size - copied}.")
            }
        } else {
            logger.warn("Could not download mmplayer plugins (offline?); ${present}/${nonExamplePlugins.size} non-example plugins present.")
        }
    }
}

tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }.configureEach { dependsOn(syncBuiltinPlugins) }
tasks.matching { it.name.startsWith("process") && it.name.endsWith("Resources") }.configureEach { dependsOn(syncBuiltinPlugins) }

ksp { arg("room.schemaLocation", "$projectDir/schemas") }
dependencies {
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons.core)
    debugImplementation(libs.compose.tooling)
    implementation(libs.navigation)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.coroutines)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.hls)
    implementation(libs.media3.session)
    implementation(libs.media3.okhttp)
    implementation(libs.quickjs)
    implementation(libs.okhttp)
    implementation(libs.gson)
    implementation(libs.coil)
    implementation(libs.work)
    testImplementation(libs.junit)
    testImplementation(libs.rhino)
}
