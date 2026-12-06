package com.wextly.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Хранит библиотеку в library.json, читает теги локальных файлов, делает экспорт и импорт плейлистов. */
class LibraryStore(private val context: Context) {

    private val libraryFile: File
        get() = File(context.filesDir, "library.json")

    private val artDir: File
        get() = File(context.filesDir, "art").apply { mkdirs() }

    // ---------- чтение и запись ----------

    @Synchronized
    fun load(): LibraryData {
        val file = libraryFile
        if (!file.exists()) return LibraryData()
        return try {
            val text = file.readText().trim()
            if (text.startsWith("[")) {
                LibraryData(tracks = parseTracks(JSONArray(text))) // формат первого этапа
            } else {
                parseData(JSONObject(text))
            }
        } catch (e: Exception) {
            LibraryData()
        }
    }

    @Synchronized
    fun save(data: LibraryData) {
        val text = toJson(data).toString()
        val tmp = File(libraryFile.parentFile, "library.json.tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(libraryFile)) libraryFile.writeText(text)
    }

    private fun toJson(data: LibraryData): JSONObject {
        val tracks = JSONArray()
        data.tracks.forEach { tracks.put(trackToJson(it)) }
        val playlists = JSONArray()
        data.playlists.forEach {
            playlists.put(
                JSONObject()
                    .put("id", it.id)
                    .put("name", it.name)
                    .put("tracks", JSONArray(it.trackIds))
            )
        }
        val plays = JSONObject()
        data.plays.forEach { (k, v) -> plays.put(k, v) }
        val last = JSONObject()
        data.last.forEach { (k, v) -> last.put(k, v) }
        return JSONObject()
            .put("tracks", tracks)
            .put("playlists", playlists)
            .put("favorites", JSONArray(data.favorites.toList()))
            .put("plays", plays)
            .put("last", last)
            .put("disliked", JSONArray(data.disliked.toList()))
    }

    private fun parseData(root: JSONObject): LibraryData {
        val playlists = mutableListOf<Playlist>()
        val parr = root.optJSONArray("playlists") ?: JSONArray()
        for (i in 0 until parr.length()) {
            val o = parr.getJSONObject(i)
            val ids = o.optJSONArray("tracks") ?: JSONArray()
            playlists.add(
                Playlist(
                    id = o.getString("id"),
                    name = o.optString("name"),
                    trackIds = (0 until ids.length()).map { ids.getString(it) },
                )
            )
        }
        val fav = root.optJSONArray("favorites") ?: JSONArray()
        return LibraryData(
            tracks = parseTracks(root.optJSONArray("tracks") ?: JSONArray()),
            playlists = playlists,
            favorites = (0 until fav.length()).map { fav.getString(it) }.toSet(),
            plays = readIntMap(root.optJSONObject("plays")),
            last = readLongMap(root.optJSONObject("last")),
            disliked = root.optJSONArray("disliked")?.let { arr ->
                (0 until arr.length()).map { arr.getString(it) }.toSet()
            } ?: emptySet(),
        )
    }

    private fun readIntMap(o: JSONObject?): Map<String, Int> {
        val map = mutableMapOf<String, Int>()
        if (o != null) {
            val keys = o.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = o.optInt(k)
            }
        }
        return map
    }

    private fun readLongMap(o: JSONObject?): Map<String, Long> {
        val map = mutableMapOf<String, Long>()
        if (o != null) {
            val keys = o.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = o.optLong(k)
            }
        }
        return map
    }

    private fun parseTracks(arr: JSONArray): List<Track> =
        (0 until arr.length()).map { trackFromJson(arr.getJSONObject(it)) }

    private fun trackToJson(t: Track): JSONObject =
        JSONObject()
            .put("id", t.id)
            .put("uri", t.uri)
            .put("title", t.title)
            .put("artist", t.artist)
            .put("duration", t.durationMs)
            .put("art", t.artPath ?: "")
            .put("source", t.source)
            .put("artUrl", t.artUrl ?: "")
            .put("webUrl", t.webUrl ?: "")

    private fun trackFromJson(o: JSONObject): Track =
        Track(
            id = o.getString("id"),
            uri = o.getString("uri"),
            title = o.optString("title"),
            artist = o.optString("artist"),
            durationMs = o.optLong("duration"),
            artPath = o.optString("art").ifEmpty { null },
            source = o.optString("source").ifEmpty { SOURCE_LOCAL },
            artUrl = o.optString("artUrl").ifEmpty { null },
            webUrl = o.optString("webUrl").ifEmpty { null },
        )

    // ---------- экспорт и импорт плейлистов ----------

    fun exportJson(data: LibraryData): String {
        val used = data.playlists.flatMap { it.trackIds }.toSet()
        val tracks = JSONArray()
        data.tracks.filter { it.id in used }.forEach { tracks.put(trackToJson(it)) }
        val playlists = JSONArray()
        data.playlists.forEach {
            playlists.put(JSONObject().put("name", it.name).put("tracks", JSONArray(it.trackIds)))
        }
        return JSONObject()
            .put("app", "wextly")
            .put("version", 2)
            .put("tracks", tracks)
            .put("playlists", playlists)
            .toString(2)
    }

    /** Добавляет плейлисты из файла. Локальные файлы другого телефона пропускаются. */
    fun mergeImport(data: LibraryData, text: String): Pair<LibraryData, Int> {
        val root = JSONObject(text)
        require(root.optString("app") == "wextly") { "Это не файл плейлистов Wextly" }

        val known = data.tracks.map { it.id }.toMutableSet()
        val newTracks = mutableListOf<Track>()
        val tarr = root.optJSONArray("tracks") ?: JSONArray()
        for (i in 0 until tarr.length()) {
            val t = trackFromJson(tarr.getJSONObject(i))
            if (t.source != SOURCE_LOCAL && known.add(t.id)) newTracks.add(t)
        }
        val usable = (data.tracks.map { it.id } + newTracks.map { it.id }).toSet()

        val names = data.playlists.map { it.name.lowercase() }.toMutableSet()
        val playlists = data.playlists.toMutableList()
        var added = 0
        val parr = root.optJSONArray("playlists") ?: JSONArray()
        for (i in 0 until parr.length()) {
            val o = parr.getJSONObject(i)
            val base = o.optString("name").trim().take(60)
            if (base.isEmpty()) continue
            var name = base
            var n = 2
            while (!names.add(name.lowercase())) {
                name = "$base ($n)"
                n++
            }
            val idsArr = o.optJSONArray("tracks") ?: JSONArray()
            val ids = (0 until idsArr.length()).map { idsArr.getString(it) }.filter { it in usable }
            playlists.add(Playlist(UUID.randomUUID().toString(), name, ids))
            added++
        }
        return Pair(data.copy(tracks = data.tracks + newTracks, playlists = playlists), added)
    }

    // ---------- локальные файлы ----------

    /** Читает теги файла. Возвращает null, если файл не удалось открыть. */
    fun readLocalTrack(uri: Uri): Track? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val id = UUID.nameUUIDFromBytes(uri.toString().toByteArray()).toString()
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() } ?: displayName(uri)
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() } ?: "Неизвестный исполнитель"
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val art = retriever.embeddedPicture?.let { saveArt(id, it) }
            Track(id, uri.toString(), title, artist, duration, art)
        } catch (e: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (e: Exception) {
                // файл уже закрыт
            }
        }
    }

    private fun displayName(uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(0)
                    if (!name.isNullOrBlank()) return name.substringBeforeLast('.')
                }
            }
        return "Трек"
    }

    private fun saveArt(id: String, bytes: ByteArray): String? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 1024) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            if (bitmap == null) {
                null
            } else {
                val out = File(artDir, "$id.jpg")
                out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                out.absolutePath
            }
        } catch (e: Exception) {
            null
        }
    }
}
