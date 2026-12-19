package com.serein.music.ui

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.work.*
import com.google.common.util.concurrent.MoreExecutors
import com.serein.music.data.*
import com.serein.music.downloads.DownloadWorker
import com.serein.music.playback.PlaybackService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel class MusicViewModel @Inject constructor(app: Application, val dao: MusicDao, val settings: Settings, private val provider: CommonsProvider) : AndroidViewModel(app) {
    var results by mutableStateOf<List<Track>>(emptyList()); private set
    var loading by mutableStateOf(false); private set
    var message by mutableStateOf<String?>(null); private set
    var player by mutableStateOf<MediaController?>(null); private set
    var currentId by mutableStateOf<String?>(null); private set
    var isPlaying by mutableStateOf(false); private set
    var position by mutableLongStateOf(0L); private set
    var duration by mutableLongStateOf(0L); private set
    var shuffle by mutableStateOf(false); private set
    var repeat by mutableIntStateOf(Player.REPEAT_MODE_OFF); private set
    var queue by mutableStateOf<List<MediaItem>>(emptyList()); private set
    private val future = MediaController.Builder(app, SessionToken(app, ComponentName(app, PlaybackService::class.java))).buildAsync()
    init {
        future.addListener({
            try { player = future.get().also { c -> c.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) { sync(player) }
            }); sync(c) } } catch (e: Exception) { message = "Playback service unavailable: ${e.message}" }
        }, MoreExecutors.directExecutor())
        viewModelScope.launch { while (true) { player?.let { position = it.currentPosition; duration = it.duration.coerceAtLeast(0) }; delay(500) } }
    }
    private fun sync(p: Player) {
        currentId = p.currentMediaItem?.mediaId; isPlaying = p.isPlaying; shuffle = p.shuffleModeEnabled; repeat = p.repeatMode
        queue = (0 until p.mediaItemCount).map { p.getMediaItemAt(it) }
    }
    fun search(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            loading = true; message = null
            try { results = provider.search(query); results.forEach { dao.saveTrack(it) } }
            catch (e: Exception) { results = emptyList(); message = "Search unavailable: ${e.message ?: "network error"}" }
            finally { loading = false }
        }
    }
    private fun item(t: Track): MediaItem {
        val uri = t.localPath?.takeIf { File(it).isFile }?.let { Uri.fromFile(File(it)).toString() } ?: t.uri
        return MediaItem.Builder().setMediaId(t.id).setUri(uri).setMediaMetadata(MediaMetadata.Builder().setTitle(t.title).setArtist(t.artist).build()).build()
    }
    fun play(t: Track, list: List<Track> = listOf(t)) {
        val c = player ?: run { message = "Player is connecting. Try again."; return }
        c.setMediaItems(list.map(::item), list.indexOfFirst { it.id == t.id }.coerceAtLeast(0), 0); c.prepare(); c.play()
        viewModelScope.launch { dao.saveTrack(t); dao.markPlayed(t.id, System.currentTimeMillis()) }
    }
    fun toggle() { player?.let { if (it.isPlaying) it.pause() else it.play() } }
    fun previous() { player?.seekToPreviousMediaItem() }
    fun next() { player?.seekToNextMediaItem() }
    fun seek(ms: Long) { player?.seekTo(ms) }
    fun toggleShuffle() { player?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }
    fun toggleRepeat() { player?.let { it.repeatMode = (it.repeatMode + 1) % 3 } }
    fun removeQueue(index: Int) { player?.removeMediaItem(index) }
    fun addQueue(t: Track) { player?.addMediaItem(item(t)); message = "Added to queue" }
    fun favorite(t: Track) = viewModelScope.launch { dao.saveTrack(t); dao.favorite(t.id, !t.favorite) }
    fun createPlaylist(name: String) = viewModelScope.launch { if (name.isNotBlank()) dao.addPlaylist(Playlist(name = name.trim())) }
    fun deletePlaylist(p: Playlist) = viewModelScope.launch { dao.deletePlaylist(p) }
    fun addToPlaylist(p: Playlist, t: Track) = viewModelScope.launch { dao.saveTrack(t); dao.addToPlaylist(PlaylistTrack(p.id,t.id)); message = "Added to ${p.name}" }
    fun removeFromPlaylist(p: Long, t: Track) = viewModelScope.launch { dao.removeFromPlaylist(p,t.id) }
    fun import(uri: Uri) = viewModelScope.launch {
        val app = getApplication<Application>()
        try {
            app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val title = app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Imported audio"
            dao.saveTrack(Track("local:$uri", title, "On this device", uri.toString(), "Local")); message = "Imported $title"
        } catch (e: Exception) { message = "Could not import file: ${e.message}" }
    }
    fun download(t: Track) = viewModelScope.launch {
        if (!t.canDownload) { message = "Download unavailable: missing or unsupported license information"; return@launch }
        dao.saveTrack(t)
        val constraints = Constraints.Builder().setRequiredNetworkType(if (settings.wifiOnly.first()) NetworkType.UNMETERED else NetworkType.CONNECTED).build()
        val request = OneTimeWorkRequestBuilder<DownloadWorker>().setInputData(workDataOf("id" to t.id)).setConstraints(constraints).build()
        dao.download(DownloadRecord(t.id, "Queued"))
        WorkManager.getInstance(getApplication()).enqueueUniqueWork("download:${t.id}", ExistingWorkPolicy.KEEP, request)
        message = "Download queued"
    }
    fun cancelDownload(t: Track) = viewModelScope.launch {
        WorkManager.getInstance(getApplication()).cancelUniqueWork("download:${t.id}"); dao.deleteDownload(t.id)
    }
    fun deleteDownload(t: Track) = viewModelScope.launch {
        WorkManager.getInstance(getApplication()).cancelUniqueWork("download:${t.id}")
        t.localPath?.let { File(it).delete() }; dao.localPath(t.id, null); dao.deleteDownload(t.id)
    }
    fun setTheme(v: String) = viewModelScope.launch { settings.setTheme(v) }
    fun setWifi(v: Boolean) = viewModelScope.launch { settings.setWifiOnly(v) }
    fun clearMessage() { message = null }
    override fun onCleared() { MediaController.releaseFuture(future); super.onCleared() }
}
