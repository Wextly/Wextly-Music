package com.wextly.player

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class HttpException(val code: Int) : Exception("HTTP $code")

/**
 * Неофициальный доступ к SoundCloud: поиск, импорт по ссылке, похожие треки, адрес потока.
 * Музыка не скачивается, а играет потоком. Использование неофициального API может нарушать
 * правила сервиса, а сам доступ может перестать работать, если SoundCloud изменит сайт.
 */
object SoundCloudApi {

    // SoundCloud отдаёт полную страницу только «настоящим» браузерам, поэтому представляемся Chrome
    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    private const val API = "https://api-v2.soundcloud.com"

    @Volatile
    private var cachedClientId: String? = null

    /** Ключ, который пользователь ввёл в настройках вручную (если автоматический не получился). */
    @Volatile
    var manualClientId: String = ""

    private val CLIENT_ID_REGEX = Regex("client_id[\"']?\\s*[:=]\\s*[\"']([0-9a-zA-Z]{32})[\"']")

    fun isSoundCloudUrl(text: String): Boolean {
        val t = text.trim().lowercase()
        if (t.contains(" ")) return false
        return (t.startsWith("https://") || t.startsWith("http://")) &&
            (t.contains("://soundcloud.com/") || t.contains("://m.soundcloud.com/") ||
                t.contains("://www.soundcloud.com/"))
    }

    // ---------- сеть ----------

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private fun httpGet(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 12_000
        connection.readTimeout = 20_000
        connection.setRequestProperty("User-Agent", UA)
        connection.setRequestProperty("Accept", "application/json, text/html, */*")
        connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw HttpException(code)
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    /** Ключ доступа, который сайт SoundCloud выдаёт всем посетителям (достаётся из его скриптов). */
    private fun clientId(forceRefresh: Boolean = false): String {
        if (manualClientId.isNotBlank()) return manualClientId.trim()
        val cached = cachedClientId
        if (cached != null && !forceRefresh) return cached

        val html = httpGet("https://soundcloud.com/")

        // Ключ может лежать прямо в странице
        CLIENT_ID_REGEX.find(html)?.let {
            cachedClientId = it.groupValues[1]
            return it.groupValues[1]
        }

        val all = Regex("<script[^>]+src=\"([^\"]+)\"")
            .findAll(html)
            .map { it.groupValues[1] }
            .map { if (it.startsWith("//")) "https:$it" else it }
            .filter { it.startsWith("http") }
            .toList()
        val own = all.filter { it.contains("sndcdn.com") }
        // Сначала скрипты самого SoundCloud (с конца), потом все остальные
        val scripts = (own.asReversed() + all.filter { it !in own }.asReversed()).distinct()

        var loaded = 0
        for (src in scripts.take(15)) {
            val js = try {
                httpGet(src)
            } catch (e: Exception) {
                continue
            }
            loaded++
            val match = CLIENT_ID_REGEX.find(js)
            if (match != null) {
                cachedClientId = match.groupValues[1]
                return match.groupValues[1]
            }
        }
        throw IllegalStateException(
            "Не удалось получить доступ к SoundCloud (страница ${html.length} зн., " +
                "скриптов ${scripts.size}, загружено $loaded). " +
                "Можно ввести ключ вручную в Настройки → SoundCloud."
        )
    }

    private fun <T> withClient(block: (String) -> T): T {
        return try {
            block(clientId())
        } catch (e: HttpException) {
            if (e.code == 401 || e.code == 403) block(clientId(true)) else throw e
        }
    }

    // ---------- разбор ответов ----------

    private fun JSONObject.str(name: String): String = if (isNull(name)) "" else optString(name)

    private fun toTrack(o: JSONObject): Track? {
        val id = o.optLong("id", 0L)
        if (id == 0L) return null
        if (o.str("policy") == "BLOCK") return null
        val transcodings = o.optJSONObject("media")?.optJSONArray("transcodings") ?: return null

        var api: String? = null
        var protocol = "progressive"
        for (i in 0 until transcodings.length()) {
            val t = transcodings.getJSONObject(i)
            if (t.optJSONObject("format")?.str("protocol") == "progressive") {
                api = t.str("url")
                break
            }
        }
        if (api.isNullOrEmpty()) {
            for (i in 0 until transcodings.length()) {
                val t = transcodings.getJSONObject(i)
                if (t.optJSONObject("format")?.str("protocol") == "hls") {
                    api = t.str("url")
                    protocol = "hls"
                    break
                }
            }
        }
        if (api.isNullOrEmpty()) return null

        val uri = Uri.Builder()
            .scheme("sctrack")
            .authority("t")
            .appendQueryParameter("api", api)
            .appendQueryParameter("auth", o.str("track_authorization"))
            .appendQueryParameter("proto", protocol)
            .build()
            .toString()

        val user = o.optJSONObject("user")
        val art = o.str("artwork_url").ifEmpty { user?.str("avatar_url") ?: "" }
            .replace("-large", "-t500x500")
        return Track(
            id = "sc:$id",
            uri = uri,
            title = o.str("title").ifEmpty { "Без названия" },
            artist = user?.str("username")?.ifEmpty { null } ?: "SoundCloud",
            durationMs = o.optLong("full_duration", o.optLong("duration")),
            artUrl = art.ifEmpty { null },
            webUrl = o.str("permalink_url").ifEmpty { null },
            source = SOURCE_SC,
        )
    }

    private fun tracksFromCollection(arr: JSONArray?): List<Track> {
        if (arr == null) return emptyList()
        val result = mutableListOf<Track>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            toTrack(o)?.let { result.add(it) }
        }
        return result
    }

    // ---------- операции ----------

    fun search(query: String, limit: Int = 20, offset: Int = 0): List<Track> = withClient { cid ->
        val json = JSONObject(
            httpGet("$API/search/tracks?q=${enc(query)}&client_id=$cid&limit=$limit&offset=$offset")
        )
        tracksFromCollection(json.optJSONArray("collection"))
    }

    /** Трек или плейлист SoundCloud по ссылке. */
    fun resolveUrl(url: String): List<Track> = withClient { cid ->
        val json = JSONObject(httpGet("$API/resolve?url=${enc(url.trim())}&client_id=$cid"))
        when (json.str("kind")) {
            "track" -> listOfNotNull(toTrack(json))
            "playlist" -> {
                val arr = json.optJSONArray("tracks") ?: JSONArray()
                val ready = mutableListOf<Track>()
                val missing = mutableListOf<Long>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val track = toTrack(o)
                    if (track != null) ready.add(track) else missing.add(o.optLong("id"))
                }
                // В плейлисте часть треков приходит «заглушками»: докачиваем их данные пачками
                val byId = mutableMapOf<String, Track>()
                missing.filter { it != 0L }.chunked(30).forEach { chunk ->
                    val items = JSONArray(
                        httpGet("$API/tracks?ids=${chunk.joinToString(",")}&client_id=$cid")
                    )
                    tracksFromCollection(items).forEach { byId[it.id] = it }
                }
                val ordered = mutableListOf<Track>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = "sc:${o.optLong("id")}"
                    ready.firstOrNull { it.id == id }?.let { ordered.add(it) }
                        ?: byId[id]?.let { ordered.add(it) }
                }
                ordered
            }
            else -> emptyList()
        }
    }

    /** Похожие треки («радио»). */
    fun related(trackId: String, limit: Int = 20): List<Track> = withClient { cid ->
        val numeric = trackId.removePrefix("sc:")
        val json = JSONObject(httpGet("$API/tracks/$numeric/related?client_id=$cid&limit=$limit"))
        tracksFromCollection(json.optJSONArray("collection"))
    }

    /** Настоящий адрес звукового потока (он живёт недолго, поэтому запрашивается перед воспроизведением). */
    fun resolveStreamUrl(transcodingUrl: String, authorization: String): String = withClient { cid ->
        val sep = if (transcodingUrl.contains("?")) "&" else "?"
        var url = "$transcodingUrl${sep}client_id=$cid"
        if (authorization.isNotEmpty()) url += "&track_authorization=$authorization"
        val json = JSONObject(httpGet(url))
        json.getString("url")
    }
}
