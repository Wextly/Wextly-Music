package com.wextly.player

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.SocketTimeoutException
import java.net.UnknownHostException

sealed interface UpdateState {
    data object NotConfigured : UpdateState
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(
        val version: String,
        val notes: String,
        val apkUrl: String,
        val sizeBytes: Long,
    ) : UpdateState
    data class Downloading(val version: String, val percent: Int) : UpdateState
    data class ReadyToInstall(val version: String) : UpdateState
    data class Error(val message: String) : UpdateState
}

class UpdateViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = BuildConfig.UPDATE_REPO

    private val _state = MutableStateFlow<UpdateState>(
        if (repo.isBlank()) UpdateState.NotConfigured else UpdateState.Idle
    )
    val state: StateFlow<UpdateState> = _state

    private var apkFile: File? = null

    init {
        if (repo.isNotBlank()) check() // проверяем сразу при запуске
    }

    fun check() {
        if (repo.isBlank()) return
        val current = _state.value
        if (current is UpdateState.Checking || current is UpdateState.Downloading) return
        _state.value = UpdateState.Checking
        viewModelScope.launch {
            try {
                val release = withContext(Dispatchers.IO) { UpdateChecker.fetchLatest(repo) }
                _state.value = when {
                    !UpdateChecker.isNewer(release.version, BuildConfig.VERSION_NAME) ->
                        UpdateState.UpToDate
                    release.apkUrl == null ->
                        UpdateState.Error("Версия ${release.version} ещё собирается: в релизе пока нет APK. Попробуй через несколько минут.")
                    else -> UpdateState.Available(
                        version = release.version,
                        notes = release.notes,
                        apkUrl = release.apkUrl,
                        sizeBytes = release.sizeBytes,
                    )
                }
            } catch (e: Exception) {
                _state.value = UpdateState.Error(friendly(e))
            }
        }
    }

    /** Скачивает обновление и сразу открывает окно установки. */
    fun downloadAndInstall() {
        val available = _state.value as? UpdateState.Available ?: return
        _state.value = UpdateState.Downloading(available.version, 0)
        viewModelScope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    UpdateChecker.download(getApplication(), available.apkUrl) { percent ->
                        _state.value = UpdateState.Downloading(available.version, percent)
                    }
                }
                apkFile = file
                _state.value = UpdateState.ReadyToInstall(available.version)
                install()
            } catch (e: Exception) {
                _state.value = UpdateState.Error(friendly(e))
            }
        }
    }

    /** Открывает установку. Если разрешения нет, ведёт в настройки, где его нужно включить. */
    fun install() {
        val app = getApplication<Application>()
        val file = apkFile ?: return
        try {
            if (!app.packageManager.canRequestPackageInstalls()) {
                app.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${app.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                return
            }
            app.startActivity(UpdateChecker.installIntent(app, file))
        } catch (e: Exception) {
            _state.value = UpdateState.Error("Не удалось открыть установку: ${e.message}")
        }
    }

    private fun friendly(e: Exception): String = when (e) {
        is UnknownHostException -> "Нет подключения к интернету"
        is SocketTimeoutException -> "Сервер долго не отвечает. Попробуй позже"
        else -> e.message ?: "Не удалось проверить обновления"
    }
}
