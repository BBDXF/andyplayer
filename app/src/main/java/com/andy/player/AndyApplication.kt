package com.andy.player

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.andy.player.data.MusicDatabase
import com.andy.player.data.MIGRATION_1_2
import com.andy.player.player.QueueStore
import com.andy.player.plugins.PluginManager
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.launch
import com.andy.player.downloads.DownloadManager
import com.andy.player.library.LibraryScanner
import com.andy.player.lyrics.LyricsRepository
import com.andy.player.player.PlayerConnection
import com.andy.player.player.StreamRepository

class AndyApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
    override fun onCreate() {
        super.onCreate()
        scope.launch { container.plugins.initialize() }
    }
}

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val database = Room.databaseBuilder(appContext, MusicDatabase::class.java, "andyplayer.db").addMigrations(MIGRATION_1_2).build()
    val dao = database.musicDao()
    val http = OkHttpClient.Builder().connectTimeout(12, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
    val plugins = PluginManager(appContext, http)
    val queueStore = QueueStore(appContext, database.playbackStateDao())
    val scanner = LibraryScanner(appContext, dao)
    val downloads = DownloadManager(appContext, scanner)
    val lyrics = LyricsRepository(appContext, plugins)
    val lyricsSettings = com.andy.player.lyrics.LyricsSettings(appContext)
    /** Small UI choices that should survive restarts (e.g. the search page source). */
    val uiPrefs: android.content.SharedPreferences = appContext.getSharedPreferences("ui", Context.MODE_PRIVATE)
    val streams = StreamRepository()
    val player by lazy { PlayerConnection(appContext) }
}
