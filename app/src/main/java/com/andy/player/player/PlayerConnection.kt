package com.andy.player.player

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.C
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import android.os.Bundle
import com.andy.player.data.Song
import com.andy.player.plugins.AudioQuality
import com.andy.player.plugins.PluginJson
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class PlayerConnection(context: Context) {
    private val mainExecutor = ContextCompat.getMainExecutor(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val controller = MutableStateFlow<MediaController?>(null)
    private val future = MediaController.Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java))).buildAsync()
    private val _current = MutableStateFlow<Song?>(null)
    val current = _current.asStateFlow()
    private val _isPlaying = MutableStateFlow(false)
    val isPlaying = _isPlaying.asStateFlow()
    private val _position = MutableStateFlow(0L)
    val position = _position.asStateFlow()
    private val _duration = MutableStateFlow(0L)
    val duration = _duration.asStateFlow()
    private val _queue = MutableStateFlow<List<Song>>(emptyList())
    val queue = _queue.asStateFlow()
    private val _shuffle = MutableStateFlow(false)
    val shuffle = _shuffle.asStateFlow()
    private val _repeat = MutableStateFlow(Player.REPEAT_MODE_OFF)
    val repeat = _repeat.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()
    private val _quality = MutableStateFlow<AudioQuality?>(null)
    val quality = _quality.asStateFlow()
    private val _preview = MutableStateFlow(false)
    val preview = _preview.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) { update(player) }
        override fun onPlayerError(error: PlaybackException) { _error.value = "播放失败：${error.localizedMessage}" }
    }

    init {
        future.addListener({
            try {
                val value = future.get()
                controller.value = value
                value.addListener(listener)
                update(value)
            } catch (e: Exception) { _error.value = "无法连接播放器：${e.localizedMessage}" }
        }, ContextCompat.getMainExecutor(context))
        scope.launch {
            while (isActive) {
                controller.value?.let {
                    _position.value = it.currentPosition.coerceAtLeast(0)
                    _duration.value = it.duration.coerceAtLeast(0)
                }
                delay(250)
            }
        }
    }

    private fun update(player: Player) {
        _current.value = player.currentMediaItem?.toSong()
        val extras = player.currentMediaItem?.mediaMetadata?.extras
        _quality.value = extras?.getString("qualityLabel")?.let { AudioQuality(extras.getString("qualityIdActual").orEmpty(), it) }
        _preview.value = extras?.getBoolean("preview") ?: false
        _isPlaying.value = player.isPlaying
        _shuffle.value = player.shuffleModeEnabled
        _repeat.value = player.repeatMode
        _position.value = player.currentPosition.coerceAtLeast(0)
        _duration.value = player.duration.coerceAtLeast(0)
        _queue.value = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).toSong() }
    }

    fun play(songs: List<Song>, index: Int = 0) {
        if (songs.isEmpty()) return
        scope.launch {
            val player = withTimeoutOrNull(15_000) { controller.filterNotNull().first() }
            if (player == null) { _error.value = "连接播放器超时，请重新打开应用"; return@launch }
            _error.value = null
            val selected = index.coerceIn(songs.indices)
            player.setMediaItems(songs.map { it.toMediaItem() }, selected, if (PluginJson.isLive(songs[selected])) C.TIME_UNSET else 0)
            player.prepare()
            player.play()
        }
    }
    fun enqueue(song: Song, next: Boolean = false) {
        scope.launch {
            val player = withTimeoutOrNull(15_000) { controller.filterNotNull().first() }
            if (player == null) { _error.value = "连接播放器超时"; return@launch }
            if (next) sendCommand(player, "andy.next", Bundle().apply { putString("song", PluginJson.songJson(song)) })
            else player.addMediaItem(song.toMediaItem())
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
        }
    }
    fun changeQuality(song: Song, qualityId: String) {
        if (PluginJson.isLive(song)) { _error.value = "直播不支持音质选择"; return }
        val updated = PluginJson.withQuality(song, qualityId)
        val player = controller.value ?: return
        if (player.currentMediaItem?.mediaId != song.id) { play(listOf(updated)); return }
        _quality.value = null
        sendCommand(player, "andy.quality", Bundle().apply { putString("songId", song.id); putString("qualityId", qualityId) })
    }
    private fun sendCommand(player: MediaController, action: String, args: Bundle) {
        val future = player.sendCustomCommand(SessionCommand(action, Bundle.EMPTY), args)
        future.addListener({
            try {
                if (future.get().resultCode != SessionResult.RESULT_SUCCESS) { _error.value = "播放器操作失败，请重试"; update(player) }
            } catch (e: Exception) { _error.value = "播放器操作失败：${e.localizedMessage}" }
        }, mainExecutor)
    }
    fun togglePlay() { controller.value?.let { if (it.isPlaying) it.pause() else { if (it.playbackState == Player.STATE_IDLE) it.prepare(); it.play() } } }
    fun next() { controller.value?.seekToNextMediaItem() }
    fun previous() { controller.value?.let { if (it.currentMediaItem?.toSong()?.let(PluginJson::isLive) != true && it.currentPosition > 3000) it.seekTo(0) else it.seekToPreviousMediaItem() } }
    fun seek(positionMs: Long) { controller.value?.let { if (it.currentMediaItem?.toSong()?.let(PluginJson::isLive) != true) it.seekTo(positionMs.coerceAtLeast(0)) } }
    fun select(index: Int) {
        controller.value?.let {
            if (index !in 0 until it.mediaItemCount) return
            it.seekToDefaultPosition(index)
            if (it.playbackState == Player.STATE_IDLE) it.prepare()
            it.play()
        }
    }
    fun toggleShuffle() { controller.value?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }
    fun cycleRepeat() { controller.value?.let { it.repeatMode = (it.repeatMode + 1) % 3 } }
    fun clearError() { _error.value = null }
    fun release() {
        controller.value?.removeListener(listener)
        scope.cancel()
        MediaController.releaseFuture(future)
    }

}
