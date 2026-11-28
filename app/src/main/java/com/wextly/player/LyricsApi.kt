package com.wextly.player

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Тексты песен через бесплатный сервис lyrics.ovh (знает далеко не все песни). */
object LyricsApi {

    private fun enc(s: String): String = URLEncoder.encode(s.trim(), "UTF-8").replace("+", "%20")

    fun fetch(artist: String, title: String): String {
        if (artist.isBlank() || title.isBlank()) {
            throw IllegalArgumentException("Укажи исполнителя и название")
        }
        val connection = URL("https://api.lyrics.ovh/v1/${enc(artist)}/${enc(title)}")
            .openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        connection.setRequestProperty("User-Agent", "WextlyPlayer")
        try {
            val code = connection.responseCode
            if (code == 404) throw IllegalStateException("Текст не найден")
            if (code !in 200..299) throw IllegalStateException("Сервис текстов ответил кодом $code")
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val text = JSONObject(body).optString("lyrics").trim()
            if (text.isEmpty()) throw IllegalStateException("Текст не найден")
            return text
        } finally {
            connection.disconnect()
        }
    }
}
