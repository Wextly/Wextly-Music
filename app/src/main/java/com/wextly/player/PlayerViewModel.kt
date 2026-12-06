package com.wextly.player

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.UUID
import kotlin.random.Random

/** Строка очереди воспроизведения. */
data class QueueEntry(
    val id: String,
    val title: String,
    val artist: String,
    val artPath: String?,
    val artUrl: String?,
)

/** Всё, что нужно экрану плеера для отрисовки. */
data class PlayerUi(
    val hasMedia: Boolean = false,
    val mediaId: String? = null,
    val title: String = "Трек не выбран",
    val artist: String = "",
    val artPath: String? = null,
    val artUrl: String? = null,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val durationMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val nextTitle: String? = null,
    val nextArtist: String? = null,
    val index: Int = 0,
    val count: Int = 0,
    val queueName: String = "",
    val volume: Float = 1f,
    val speed: Float = 1f,
    val queue: List<QueueEntry> = emptyList(),
)

data class SleepState(val secondsLeft: Int? = null, val endOfTrack: Boolean = false)

sealed interface SearchState {
    data object Idle : SearchState
    data object Loading : SearchState
    data class Done(val results: List<Track>) : SearchState
    data class Failed(val message: String) : SearchState
}

sealed interface LyricsState {
    data object Idle : LyricsState
    data object Loading : LyricsState
    data class Done(val text: String) : LyricsState
    data class Failed(val message: String) : LyricsState
}

val SPEEDS = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)

/** Настроения «Моей волны»: ключ, подпись. */
val WAVE_MOODS = listOf(
    "any" to "Любое",
    "energetic" to "Бодрое",
    "calm" to "Спокойное",
    "sad" to "Грустное",
    "party" to "Вечеринка",
    "focus" to "Фокус",
    "night" to "Ночное",
)

private val MOOD_QUERIES = mapOf(
    "energetic" to "upbeat energetic",
    "calm" to "chill ambient calm",
    "sad" to "sad slow emotional",
    "party" to "party dance club",
    "focus" to "lofi focus study",
    "night" to "night drive synthwave",
)

class PlayerViewModel(app: Application) : AndroidViewModel(app) {

    private val libraryStore = LibraryStore(app)
    private val settingsStore = SettingsStore(app)

    private val _library = MutableStateFlow(libraryStore.load())
    val library: StateFlow<LibraryData> = _library

    private val _settings = MutableStateFlow(settingsStore.load())
    val settings: StateFlow<AppSettings> = _settings

    private val _ui = MutableStateFlow(PlayerUi())
    val ui: StateFlow<PlayerUi> = _ui

    private val _search = MutableStateFlow<SearchState>(SearchState.Idle)
    val search: StateFlow<SearchState> = _search

    private val _lyrics = MutableStateFlow<LyricsState>(LyricsState.Idle)
    val lyrics: StateFlow<LyricsState> = _lyrics

    private val _sleep = MutableStateFlow(SleepState())
    val sleep: StateFlow<SleepState> = _sleep

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events

    private val _wave = MutableStateFlow(false)
    val waveActive: StateFlow<Boolean> = _wave
    private var waveRefilling = false
    private var waveCooldownUntil = 0L

    private var controller: MediaController? = null
    private val sessionTracks = HashMap<String, Track>()
    private var queueName: String = ""
    private var sleepJob: Job? = null
    private var sleepAtEndOfTrack = false
    private var saveJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncState()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            mediaItem?.mediaId?.let { recordPlay(it) }
            if (sleepAtEndOfTrack && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                controller?.pause()
                sleepAtEndOfTrack = false
                _sleep.value = SleepState()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val c = controller ?: return
            _events.tryEmit("Не удалось воспроизвести трек")
            if (c.hasNextMediaItem()) {
                c.seekToNextMediaItem()
                c.prepare()
                c.play()
            }
        }
    }

    init {
        SoundCloudApi.manualClientId = _settings.value.scClientId
        // Подключаемся к службе воспроизведения (она сама запустится)
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        future.addListener(
            {
                try {
                    controller = future.get().also { it.addListener(listener) }
                    syncState()
                } catch (e: Exception) {
                    controller = null
                }
            },
            ContextCompat.getMainExecutor(app),
        )
    }

    // ---------- состояние ----------

    private fun findTrack(id: String): Track? =
        _library.value.tracks.firstOrNull { it.id == id } ?: sessionTracks[id]

    private fun syncState() {
        val c = controller ?: return
        val item = c.currentMediaItem
        val track = item?.mediaId?.let { findTrack(it) }
        val nextItem = if (c.hasNextMediaItem()) c.getMediaItemAt(c.nextMediaItemIndex) else null
        val duration = c.duration
        val queue = (0 until c.mediaItemCount).map { i ->
            val mi = c.getMediaItemAt(i)
            val t = findTrack(mi.mediaId)
            QueueEntry(
                id = mi.mediaId,
                title = mi.mediaMetadata.title?.toString() ?: t?.title ?: "",
                artist = mi.mediaMetadata.artist?.toString() ?: t?.artist ?: "",
                artPath = t?.artPath,
                artUrl = t?.artUrl,
            )
        }
        _ui.value = PlayerUi(
            hasMedia = item != null,
            mediaId = item?.mediaId,
            title = item?.mediaMetadata?.title?.toString() ?: "Трек не выбран",
            artist = item?.mediaMetadata?.artist?.toString() ?: "",
            artPath = track?.artPath,
            artUrl = track?.artUrl,
            isPlaying = c.isPlaying,
            isLoading = c.playbackState == Player.STATE_BUFFERING && c.playWhenReady,
            durationMs = if (duration == C.TIME_UNSET || duration < 0) {
                track?.durationMs ?: 0L
            } else {
                duration
            },
            shuffle = c.shuffleModeEnabled,
            repeatMode = c.repeatMode,
            nextTitle = nextItem?.mediaMetadata?.title?.toString(),
            nextArtist = nextItem?.mediaMetadata?.artist?.toString(),
            index = c.currentMediaItemIndex,
            count = c.mediaItemCount,
            queueName = queueName,
            volume = c.volume,
            speed = c.playbackParameters.speed,
            queue = queue,
        )
        if (_wave.value && c.mediaItemCount > 0 && c.mediaItemCount - c.currentMediaItemIndex <= 3) {
            refillWave()
        }
    }

    private fun say(message: String) {
        _events.tryEmit(message)
    }

    // ---------- управление воспроизведением ----------

    fun position(): Long = controller?.currentPosition ?: 0L

    fun togglePlay() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else c.play()
    }

    fun next() {
        controller?.seekToNext()
    }

    fun previous() {
        controller?.seekToPrevious()
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs)
    }

    fun toggleShuffle() {
        controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    }

    fun cycleRepeat() {
        controller?.let {
            it.repeatMode = when (it.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }

    fun setVolume(value: Float) {
        controller?.volume = value.coerceIn(0f, 1f)
    }

    fun cycleSpeed() {
        val c = controller ?: return
        val current = c.playbackParameters.speed
        val index = SPEEDS.indices.minByOrNull { Math.abs(SPEEDS[it] - current) } ?: 1
        c.setPlaybackSpeed(SPEEDS[(index + 1) % SPEEDS.size])
    }

    // ---------- очередь ----------

    /** Запускает список треков как очередь, начиная с выбранного. */
    fun playTracks(list: List<Track>, startIndex: Int, name: String = "") {
        _wave.value = false
        startQueue(list, startIndex, name)
    }

    private fun startQueue(list: List<Track>, startIndex: Int, name: String) {
        if (list.isEmpty()) return
        queueName = name
        list.forEach { sessionTracks[it.id] = it }
        viewModelScope.launch {
            val items = withContext(Dispatchers.Default) { list.map { buildItem(it) } }
            val c = controller ?: run {
                say("Плеер ещё запускается, попробуй ещё раз")
                return@launch
            }
            c.setMediaItems(items, startIndex.coerceIn(0, items.size - 1), 0L)
            c.prepare()
            c.play()
        }
    }

    fun playNext(track: Track) {
        val c = controller ?: return
        sessionTracks[track.id] = track
        viewModelScope.launch {
            val item = withContext(Dispatchers.Default) { buildItem(track) }
            if (c.mediaItemCount == 0) {
                c.setMediaItem(item)
                c.prepare()
            } else {
                c.addMediaItem(c.currentMediaItemIndex + 1, item)
            }
            say("Сыграет следующим")
        }
    }

    fun addToQueue(track: Track) {
        val c = controller ?: return
        sessionTracks[track.id] = track
        viewModelScope.launch {
            val item = withContext(Dispatchers.Default) { buildItem(track) }
            c.addMediaItem(item)
            if (c.mediaItemCount == 1) c.prepare()
            say("Добавлено в очередь")
        }
    }

    fun moveInQueue(from: Int, to: Int) {
        val c = controller ?: return
        if (from in 0 until c.mediaItemCount && to in 0 until c.mediaItemCount) {
            c.moveMediaItem(from, to)
        }
    }

    fun removeFromQueue(index: Int) {
        val c = controller ?: return
        if (index in 0 until c.mediaItemCount) c.removeMediaItem(index)
    }

    fun playQueueIndex(index: Int) {
        val c = controller ?: return
        if (index in 0 until c.mediaItemCount) {
            c.seekTo(index, 0L)
            c.play()
        }
    }

    fun clearQueue() {
        _wave.value = false
        controller?.let {
            it.stop()
            it.clearMediaItems()
        }
    }

    fun saveQueueAsPlaylist(name: String) {
        val ids = _ui.value.queue.map { it.id }
        if (ids.isEmpty()) return
        val tracks = ids.mapNotNull { findTrack(it) }
        val id = createPlaylist(name)
        tracks.forEach { addToPlaylist(id, it) }
        say("Очередь сохранена в плейлист «$name»")
    }

    private fun buildItem(t: Track): MediaItem {
        val meta = MediaMetadata.Builder()
            .setTitle(t.title)
            .setArtist(t.artist)
            .apply {
                val art = t.artPath?.let { path -> runCatching { File(path).readBytes() }.getOrNull() }
                if (art != null) {
                    setArtworkData(art, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                } else if (t.artUrl != null) {
                    setArtworkUri(Uri.parse(t.artUrl))
                }
            }
            .build()
        val builder = MediaItem.Builder()
            .setMediaId(t.id)
            .setUri(Uri.parse(t.uri))
            .setMediaMetadata(meta)
        if (t.uri.contains("proto=hls")) builder.setMimeType(MimeTypes.APPLICATION_M3U8)
        return builder.build()
    }

    // ---------- «Моя волна» ----------

    /** Запускает бесконечный поток по вкусам: знакомое из библиотеки плюс похожее из SoundCloud. */
    fun startWave() {
        viewModelScope.launch {
            say("Собираю волну…")
            val first = withContext(Dispatchers.IO) { nextWaveBatch(6) }
            if (first.isEmpty()) {
                say("Не получилось собрать волну: добавь музыку или проверь интернет")
                return@launch
            }
            startQueue(first, 0, "Моя волна")
            _wave.value = true
        }
    }

    fun stopWave() {
        _wave.value = false
    }

    /** «Не нравится»: трек больше не появится в волне, и сразу играет следующий. */
    fun dislikeCurrent() {
        val id = _ui.value.mediaId ?: return
        updateLibrary { it.copy(disliked = it.disliked + id, favorites = it.favorites - id) }
        say("Больше не покажем")
        val c = controller ?: return
        if (c.hasNextMediaItem()) c.seekToNext() else refillWave()
    }

    private fun refillWave() {
        if (waveRefilling || System.currentTimeMillis() < waveCooldownUntil) return
        waveRefilling = true
        viewModelScope.launch {
            try {
                val batch = withContext(Dispatchers.IO) { nextWaveBatch(8) }
                if (batch.isEmpty()) {
                    waveCooldownUntil = System.currentTimeMillis() + 15_000
                } else if (_wave.value) {
                    batch.forEach { sessionTracks[it.id] = it }
                    val items = withContext(Dispatchers.Default) { batch.map { buildItem(it) } }
                    controller?.let { c ->
                        c.addMediaItems(items)
                        // Старые треки из очереди убираем, чтобы она не росла бесконечно
                        if (c.currentMediaItemIndex > 20) c.removeMediaItems(0, c.currentMediaItemIndex - 10)
                    }
                }
            } finally {
                waveRefilling = false
            }
        }
    }

    /** Подбирает следующие треки волны (блокирующий вызов: запускать не на главном потоке). */
    private fun nextWaveBatch(count: Int): List<Track> {
        val lib = _library.value
        val settings = _settings.value
        val exclude = HashSet<String>()
        exclude.addAll(lib.disliked)
        lib.last.entries.sortedByDescending { it.value }.take(25).forEach { exclude.add(it.key) }
        _ui.value.queue.forEach { exclude.add(it.id) }

        val result = LinkedHashMap<String, Track>()
        var attempts = 0
        while (result.size < count && attempts < 3) {
            attempts++
            val useLibrary = lib.tracks.isNotEmpty() && Random.nextFloat() >= settings.waveNovelty
            val batch = if (useLibrary) {
                libraryPicks(lib, exclude, count)
            } else {
                discoveryPicks(lib, settings, count)
            }
            batch.filter { it.id !in exclude && !result.containsKey(it.id) }
                .forEach { result[it.id] = it }
        }
        if (result.isEmpty()) {
            // Из сети ничего не пришло: берём знакомое, даже если оно недавно играло
            libraryPicks(lib, lib.disliked, count).forEach { result[it.id] = it }
        }
        return result.values.take(count)
    }

    private fun libraryPicks(lib: LibraryData, exclude: Set<String>, count: Int): List<Track> =
        lib.tracks
            .filter { it.id !in exclude }
            .sortedByDescending { (if (it.id in lib.favorites) 2.0 else 1.0) * Random.nextDouble() }
            .take(count)

    private fun discoveryPicks(lib: LibraryData, settings: AppSettings, count: Int): List<Track> {
        return try {
            val query = MOOD_QUERIES[settings.waveMood]
            if (query != null && Random.nextFloat() < 0.7f) {
                SoundCloudApi.search(query, 25, Random.nextInt(0, 60)).shuffled().take(count)
            } else {
                val current = _ui.value.mediaId?.let { findTrack(it) }
                val seeds = (lib.tracksFor(LIST_FAV) + lib.tracksFor(LIST_RECENT) + listOfNotNull(current))
                    .shuffled()
                val seed = seeds.firstOrNull() ?: return emptyList()
                val found = if (seed.source == SOURCE_SC) {
                    SoundCloudApi.related(seed.id, 20)
                } else {
                    SoundCloudApi.search("${seed.artist} ${seed.title}", 20)
                }
                found.filter { it.id != seed.id }.shuffled().take(count)
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    // ---------- таймер сна ----------

    fun setSleep(minutes: Int?, endOfTrack: Boolean = false) {
        sleepJob?.cancel()
        sleepAtEndOfTrack = false
        _sleep.value = SleepState()
        if (minutes != null) {
            sleepJob = viewModelScope.launch {
                var left = minutes * 60
                while (left > 0) {
                    _sleep.value = SleepState(secondsLeft = left)
                    delay(1000)
                    left--
                }
                controller?.pause()
                _sleep.value = SleepState()
                say("Таймер сна: музыка выключена")
            }
        } else if (endOfTrack) {
            sleepAtEndOfTrack = true
            _sleep.value = SleepState(endOfTrack = true)
        }
    }

    // ---------- библиотека, плейлисты, избранное ----------

    private fun updateLibrary(transform: (LibraryData) -> LibraryData) {
        val next = transform(_library.value)
        _library.value = next
        saveJob?.cancel()
        saveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(300) // сохраняем один раз после серии быстрых изменений
            libraryStore.save(_library.value)
        }
    }

    private fun recordPlay(id: String) {
        val now = System.currentTimeMillis()
        val track = sessionTracks[id]
        updateLibrary { lib ->
            val withTrack = if (track != null && lib.tracks.none { it.id == id }) {
                lib.copy(tracks = lib.tracks + track)
            } else {
                lib
            }
            withTrack.copy(
                plays = withTrack.plays + (id to ((withTrack.plays[id] ?: 0) + 1)),
                last = withTrack.last + (id to now),
            )
        }
    }

    fun addUris(uris: List<Uri>) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val added = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    try {
                        app.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION,
                        )
                    } catch (e: Exception) {
                        // не все источники дают постоянный доступ
                    }
                    libraryStore.readLocalTrack(uri)
                }
            }
            updateLibrary { lib ->
                val known = lib.tracks.map { it.id }.toSet()
                lib.copy(tracks = lib.tracks + added.filter { it.id !in known })
            }
            say("Добавлено треков: ${added.size}")
        }
    }

    fun addToLibrary(track: Track) {
        updateLibrary { lib ->
            if (lib.tracks.any { it.id == track.id }) lib else lib.copy(tracks = lib.tracks + track)
        }
    }

    fun removeFromLibrary(id: String) {
        updateLibrary { lib ->
            lib.copy(
                tracks = lib.tracks.filter { it.id != id },
                playlists = lib.playlists.map { it.copy(trackIds = it.trackIds.filter { t -> t != id }) },
                favorites = lib.favorites - id,
                plays = lib.plays - id,
                last = lib.last - id,
            )
        }
    }

    fun toggleFavorite(trackId: String) {
        val track = findTrack(trackId)
        updateLibrary { lib ->
            val withTrack = if (track != null && lib.tracks.none { it.id == trackId }) {
                lib.copy(tracks = lib.tracks + track)
            } else {
                lib
            }
            withTrack.copy(
                favorites = if (trackId in withTrack.favorites) withTrack.favorites - trackId
                else withTrack.favorites + trackId
            )
        }
    }

    fun createPlaylist(name: String): String {
        val id = UUID.randomUUID().toString()
        val clean = name.trim().take(60).ifEmpty { "Плейлист" }
        updateLibrary { it.copy(playlists = it.playlists + Playlist(id, clean, emptyList())) }
        return id
    }

    fun renamePlaylist(id: String, name: String) {
        val clean = name.trim().take(60)
        if (clean.isEmpty()) return
        updateLibrary { lib ->
            lib.copy(playlists = lib.playlists.map { if (it.id == id) it.copy(name = clean) else it })
        }
    }

    fun deletePlaylist(id: String) {
        updateLibrary { lib -> lib.copy(playlists = lib.playlists.filter { it.id != id }) }
    }

    fun addToPlaylist(playlistId: String, track: Track) {
        updateLibrary { lib ->
            val withTrack = if (lib.tracks.any { it.id == track.id }) lib else lib.copy(tracks = lib.tracks + track)
            withTrack.copy(
                playlists = withTrack.playlists.map {
                    if (it.id == playlistId && track.id !in it.trackIds) {
                        it.copy(trackIds = it.trackIds + track.id)
                    } else {
                        it
                    }
                }
            )
        }
    }

    fun addAllToPlaylist(playlistId: String, tracks: List<Track>) {
        tracks.forEach { addToPlaylist(playlistId, it) }
    }

    fun removeFromPlaylist(playlistId: String, trackId: String) {
        updateLibrary { lib ->
            lib.copy(
                playlists = lib.playlists.map {
                    if (it.id == playlistId) it.copy(trackIds = it.trackIds.filter { t -> t != trackId }) else it
                }
            )
        }
    }

    // ---------- импорт и экспорт плейлистов ----------

    fun exportPlaylists(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val text = libraryStore.exportJson(_library.value)
                    app.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
                }
                say("Плейлисты сохранены в файл")
            } catch (e: Exception) {
                say("Не удалось сохранить файл: ${e.message}")
            }
        }
    }

    fun importPlaylists(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: throw IllegalStateException("Файл не открылся")
                }
                val (merged, added) = libraryStore.mergeImport(_library.value, text)
                updateLibrary { merged }
                say("Импортировано плейлистов: $added")
            } catch (e: Exception) {
                say("Не удалось импортировать: ${e.message}")
            }
        }
    }

    // ---------- поиск SoundCloud, радио, тексты ----------

    fun search(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        _search.value = SearchState.Loading
        viewModelScope.launch {
            try {
                val list = withContext(Dispatchers.IO) {
                    if (SoundCloudApi.isSoundCloudUrl(q)) SoundCloudApi.resolveUrl(q) else SoundCloudApi.search(q)
                }
                _search.value = if (list.isEmpty()) {
                    SearchState.Failed("Ничего не найдено")
                } else {
                    SearchState.Done(list)
                }
            } catch (e: Exception) {
                _search.value = SearchState.Failed(friendly(e))
            }
        }
    }

    fun startRadio(track: Track) {
        say("Ищу похожие треки…")
        viewModelScope.launch {
            try {
                val similar = withContext(Dispatchers.IO) {
                    if (track.source == SOURCE_SC) {
                        SoundCloudApi.related(track.id)
                    } else {
                        SoundCloudApi.search("${track.artist} ${track.title}")
                    }
                }.filter { it.id != track.id }
                if (similar.isEmpty()) {
                    say("Похожих треков не нашлось")
                    return@launch
                }
                val first = if (track.source == SOURCE_SC) listOf(track) else emptyList()
                playTracks(first + similar, 0, "Радио · ${track.title}".take(50))
            } catch (e: Exception) {
                say(friendly(e))
            }
        }
    }

    fun loadLyrics(artist: String, title: String) {
        _lyrics.value = LyricsState.Loading
        viewModelScope.launch {
            _lyrics.value = try {
                LyricsState.Done(withContext(Dispatchers.IO) { LyricsApi.fetch(artist, title) })
            } catch (e: Exception) {
                LyricsState.Failed(friendly(e))
            }
        }
    }

    fun clearLyrics() {
        _lyrics.value = LyricsState.Idle
    }

    private fun friendly(e: Exception): String = when (e) {
        is UnknownHostException -> "Нет подключения к интернету"
        is SocketTimeoutException -> "Сервер долго не отвечает. Попробуй позже"
        is HttpException -> "Сервер ответил ошибкой ${e.code}"
        else -> e.message ?: "Что-то пошло не так"
    }

    // ---------- настройки оформления ----------

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        settingsStore.save(next)
        SoundCloudApi.manualClientId = next.scClientId
    }

    fun setBackgroundImage(uri: Uri) {
        try {
            getApplication<Application>().contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (e: Exception) {
            // доступ может быть разовым: этого хватит до перезапуска
        }
        updateSettings { it.copy(bgType = "image", bgImageUri = uri.toString()) }
    }

    override fun onCleared() {
        saveJob?.cancel()
        libraryStore.save(_library.value)
        controller?.removeListener(listener)
        controller?.release()
        controller = null
        super.onCleared()
    }
}
