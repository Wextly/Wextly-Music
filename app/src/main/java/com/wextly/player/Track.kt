package com.wextly.player

const val SOURCE_LOCAL = "local"
const val SOURCE_SC = "soundcloud"

/** Один трек. Для локальных файлов uri выдаёт системный выбор файлов, для SoundCloud это sctrack://... */
data class Track(
    val id: String,
    val uri: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val artPath: String? = null,
    val source: String = SOURCE_LOCAL,
    val artUrl: String? = null,
    val webUrl: String? = null,
) {
    val isRemote: Boolean get() = source != SOURCE_LOCAL
}

data class Playlist(
    val id: String,
    val name: String,
    val trackIds: List<String>,
)

/** Всё, что приложение помнит о музыке пользователя. */
data class LibraryData(
    val tracks: List<Track> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val favorites: Set<String> = emptySet(),
    val plays: Map<String, Int> = emptyMap(),
    val last: Map<String, Long> = emptyMap(),
    val disliked: Set<String> = emptySet(),   // эти треки «Моя волна» больше не предлагает
)
