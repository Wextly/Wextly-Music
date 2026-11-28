package com.wextly.player

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Работа с обновлениями через раздел Releases на GitHub. */
object UpdateChecker {

    data class Release(
        val version: String,
        val notes: String,
        val apkUrl: String?,
        val sizeBytes: Long,
    )

    /** Последний опубликованный релиз репозитория (репозиторий должен быть публичным). */
    fun fetchLatest(repo: String): Release {
        val connection = URL("https://api.github.com/repos/$repo/releases/latest")
            .openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", "WextlyPlayer")
        try {
            when (val code = connection.responseCode) {
                200 -> Unit
                404 -> throw IllegalStateException(
                    "Релизов пока нет (или репозиторий приватный: для обновлений он должен быть публичным)"
                )
                else -> throw IllegalStateException("GitHub ответил кодом $code")
            }
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val assets = json.optJSONArray("assets")
            var apkUrl: String? = null
            var size = 0L
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    if (asset.optString("name").endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.getString("browser_download_url")
                        size = asset.optLong("size")
                        break
                    }
                }
            }
            return Release(
                version = json.getString("tag_name").trim().removePrefix("v"),
                notes = json.optString("body"),
                apkUrl = apkUrl,
                sizeBytes = size,
            )
        } finally {
            connection.disconnect()
        }
    }

    /** true, если версия remote новее local (сравнение по числам: 0.10.0 новее 0.9.0). */
    fun isNewer(remote: String, local: String): Boolean {
        val a = parts(remote)
        val b = parts(local)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun parts(version: String): List<Int> =
        version.trim().removePrefix("v").split('.').map { part ->
            part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }

    /** Скачивает APK в кэш приложения и сообщает процент выполнения. */
    fun download(context: Context, apkUrl: String, onProgress: (Int) -> Unit): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val target = File(dir, "update.apk")

        val connection = URL(apkUrl).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "WextlyPlayer")
        try {
            if (connection.responseCode != 200) {
                throw IllegalStateException("Не удалось скачать файл: код ${connection.responseCode}")
            }
            val total = connection.contentLengthLong
            connection.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    var lastPercent = -1
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        done += n
                        if (total > 0) {
                            val percent = (done * 100 / total).toInt()
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress(percent)
                            }
                        }
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
        return target
    }

    /** Намерение, которое открывает системное окно установки скачанного APK. */
    fun installIntent(context: Context, apk: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
