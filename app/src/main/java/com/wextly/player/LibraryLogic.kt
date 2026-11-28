package com.wextly.player

const val LIST_ALL = "all"
const val LIST_FAV = "fav"
const val LIST_RECENT = "recent"
const val LIST_TOP = "top"

val SORT_MODES = listOf(
    "added" to "порядок добавления",
    "title" to "название",
    "artist" to "автор",
    "duration" to "длительность",
)

val SPECIAL_LISTS = listOf(
    LIST_ALL to "Все треки",
    LIST_FAV to "Избранное",
    LIST_RECENT to "Недавно играло",
    LIST_TOP to "Часто слушаемое",
)

fun isSpecialList(id: String): Boolean = SPECIAL_LISTS.any { it.first == id }

/** Треки выбранного списка: служебного («Все», «Избранное», …) или обычного плейлиста. */
fun LibraryData.tracksFor(listId: String): List<Track> {
    val byId = tracks.associateBy { it.id }
    return when (listId) {
        LIST_ALL -> tracks
        LIST_FAV -> tracks.filter { it.id in favorites }
        LIST_RECENT -> last.entries
            .sortedByDescending { it.value }
            .mapNotNull { byId[it.key] }
            .take(30)
        LIST_TOP -> plays.entries
            .filter { it.value > 0 }
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenByDescending { last[it.key] ?: 0L }
            )
            .mapNotNull { byId[it.key] }
            .take(30)
        else -> playlists.firstOrNull { it.id == listId }
            ?.trackIds
            ?.mapNotNull { byId[it] }
            ?: emptyList()
    }
}

fun LibraryData.listName(listId: String): String =
    SPECIAL_LISTS.firstOrNull { it.first == listId }?.second
        ?: playlists.firstOrNull { it.id == listId }?.name
        ?: ""

fun sortTracks(list: List<Track>, mode: String): List<Track> = when (mode) {
    "title" -> list.sortedBy { it.title.lowercase() }
    "artist" -> list.sortedWith(
        compareBy<Track>({ it.artist.lowercase() }, { it.title.lowercase() })
    )
    "duration" -> list.sortedWith(
        compareBy<Track>({ it.durationMs == 0L }, { it.durationMs })
    )
    else -> list
}

fun filterTracks(list: List<Track>, query: String): List<Track> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return list
    return list.filter { it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) }
}

fun nextSortMode(current: String): String {
    val keys = SORT_MODES.map { it.first }
    return keys[(keys.indexOf(current) + 1).mod(keys.size)]
}

fun sortLabel(mode: String): String = SORT_MODES.firstOrNull { it.first == mode }?.second ?: ""

fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}

fun formatSleep(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)

/** Из «Artist - Title (Official Video)» получает пару («Artist», «Title»). */
fun guessArtistTitle(title: String, uploader: String): Pair<String, String> {
    val clean = title.replace(Regex("\\([^)]*\\)|\\[[^\\]]*\\]"), "").trim()
    val dash = clean.indexOf(" - ")
    return if (dash > 0) {
        clean.substring(0, dash).trim() to clean.substring(dash + 3).trim()
    } else {
        uploader.trim() to clean
    }
}
