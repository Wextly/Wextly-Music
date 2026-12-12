package com.wextly.player

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    onChange: (Float) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = LocalStyle.current.text.copy(alpha = 0.7f))
        Text(valueText, style = MaterialTheme.typography.bodySmall, color = LocalStyle.current.text.copy(alpha = 0.7f))
    }
    Slider(value = value, onValueChange = onChange, valueRange = range, colors = accentSliderColors())
}

@Composable
private fun UpdateCard(updates: UpdateViewModel) {
    val state by updates.state.collectAsState()
    val errorColor = Color(0xFFFF6B6B)
    val dim = Color.White.copy(alpha = 0.7f)
    val accent = LocalStyle.current.accent

    Panel(Modifier.fillMaxWidth()) {
        SectionTitle("Обновления")
        Text("Установлена версия ${BuildConfig.VERSION_NAME}", color = dim)
        Spacer(Modifier.height(8.dp))
        when (val s = state) {
            UpdateState.NotConfigured -> Text("Недоступно в этой сборке", color = dim)
            UpdateState.Idle -> Button(onClick = { updates.check() }) { Text("Проверить обновления") }
            UpdateState.Checking -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Проверяю…", color = dim)
            }
            UpdateState.UpToDate -> {
                Text("У тебя последняя версия", color = accent)
                Spacer(Modifier.height(8.dp))
                Button(onClick = { updates.check() }) { Text("Проверить ещё раз") }
            }
            is UpdateState.Available -> {
                Text(
                    "Доступна версия ${s.version}",
                    style = MaterialTheme.typography.titleSmall,
                    color = accent,
                )
                if (s.notes.isNotBlank()) {
                    Text(s.notes.trim().take(600), style = MaterialTheme.typography.bodySmall, color = dim)
                }
                Spacer(Modifier.height(8.dp))
                Button(onClick = { updates.downloadAndInstall() }) {
                    val mb = s.sizeBytes / 1_048_576
                    Text(if (mb > 0) "Скачать и установить ($mb МБ)" else "Скачать и установить")
                }
            }
            is UpdateState.Downloading -> {
                LinearProgressIndicator(
                    progress = { s.percent / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Скачиваю версию ${s.version}: ${s.percent}%", color = dim)
            }
            is UpdateState.ReadyToInstall -> {
                Text("Версия ${s.version} скачана.", color = accent)
                Spacer(Modifier.height(8.dp))
                Button(onClick = { updates.install() }) { Text("Установить") }
            }
            is UpdateState.Error -> {
                Text(s.message, color = errorColor)
                Spacer(Modifier.height(8.dp))
                Button(onClick = { updates.check() }) { Text("Повторить") }
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: PlayerViewModel, updates: UpdateViewModel) {
    val settings by vm.settings.collectAsState()
    val style = LocalStyle.current

    var colorTarget by remember { mutableStateOf<String?>(null) }   // bg | accent | viz
    var backupColor by remember { mutableIntStateOf(0) }
    var backupType by remember { mutableStateOf("color") }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.setBackgroundImage(uri)
    }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) vm.exportPlaylists(uri) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importPlaylists(uri)
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Настройки", style = MaterialTheme.typography.headlineMedium)

        UpdateCard(updates)

        // ---------- фон ----------
        Panel(Modifier.fillMaxWidth()) {
            SectionTitle("Фон")
            Spacer(Modifier.height(8.dp))
            SwatchRow(BACKGROUND_COLORS) { c ->
                vm.updateSettings { it.copy(bgType = "color", bgColor = c.toArgb()) }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GhostButton(
                    "Свой цвет…",
                    {
                        backupColor = settings.bgColor
                        backupType = settings.bgType
                        colorTarget = "bg"
                    },
                    icon = Icons.Filled.Palette,
                )
                GhostButton(
                    "Картинка или GIF",
                    { imagePicker.launch(arrayOf("image/*")) },
                    icon = Icons.Filled.Image,
                )
                if (settings.bgType == "image") {
                    GhostButton(
                        "Убрать картинку",
                        { vm.updateSettings { it.copy(bgType = "color") } },
                    )
                }
            }
        }

        // ---------- оформление ----------
        Panel(Modifier.fillMaxWidth()) {
            SectionTitle("Оформление")
            Spacer(Modifier.height(8.dp))
            Text("Акцентный цвет", style = MaterialTheme.typography.bodySmall, color = LocalStyle.current.text.copy(alpha = 0.7f))
            Spacer(Modifier.height(6.dp))
            SwatchRow(ACCENT_COLORS) { c -> vm.updateSettings { it.copy(accent = c.toArgb()) } }
            Spacer(Modifier.height(8.dp))
            GhostButton(
                "Свой цвет акцента…",
                {
                    backupColor = settings.accent
                    colorTarget = "accent"
                },
                icon = Icons.Filled.Palette,
            )
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Цвет с обложки трека", modifier = Modifier.weight(1f))
                Switch(
                    checked = settings.dynamicAccent,
                    onCheckedChange = { on -> vm.updateSettings { it.copy(dynamicAccent = on) } },
                )
            }
            Spacer(Modifier.height(14.dp))
            Text("Цвет текста", style = MaterialTheme.typography.bodySmall, color = LocalStyle.current.text.copy(alpha = 0.7f))
            Spacer(Modifier.height(6.dp))
            SwatchRow(TEXT_COLORS) { c -> vm.updateSettings { it.copy(textColor = c.toArgb()) } }
            Spacer(Modifier.height(8.dp))
            GhostButton(
                "Свой цвет текста…",
                {
                    backupColor = settings.textColor
                    colorTarget = "text"
                },
                icon = Icons.Filled.Palette,
            )
            Spacer(Modifier.height(10.dp))
            LabeledSlider(
                "Заливка кнопок",
                settings.buttonOpacity, 0f..0.6f,
                "${(settings.buttonOpacity * 100).toInt()}%",
            ) { v -> vm.updateSettings { it.copy(buttonOpacity = v) } }
            LabeledSlider(
                "Скругление кнопок",
                settings.cornerDp.toFloat(), 0f..36f,
                "${settings.cornerDp}",
            ) { v -> vm.updateSettings { it.copy(cornerDp = v.toInt()) } }
            LabeledSlider(
                "Непрозрачность панелей",
                settings.panelOpacity, 0.1f..1f,
                "${(settings.panelOpacity * 100).toInt()}%",
            ) { v -> vm.updateSettings { it.copy(panelOpacity = v) } }
            Spacer(Modifier.height(6.dp))
            GhostButton(
                "Сбросить оформление",
                {
                    val d = AppSettings()
                    vm.updateSettings {
                        it.copy(
                            accent = d.accent,
                            textColor = d.textColor,
                            panelOpacity = d.panelOpacity,
                            buttonOpacity = d.buttonOpacity,
                            cornerDp = d.cornerDp,
                            vizColor = d.vizColor,
                        )
                    }
                },
                icon = Icons.Filled.Refresh,
            )
        }

        // ---------- эквалайзер ----------
        Panel(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { SectionTitle("Эквалайзер") }
                Switch(
                    checked = settings.vizEnabled,
                    onCheckedChange = { on -> vm.updateSettings { it.copy(vizEnabled = on) } },
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VIZ_STYLES.forEach { (key, label) ->
                    GhostButton(
                        label,
                        { vm.updateSettings { it.copy(vizStyle = key, vizEnabled = true) } },
                        accent = settings.vizStyle == key,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GhostButton(
                    "Цвет эквалайзера…",
                    {
                        backupColor = settings.vizColor
                        colorTarget = "viz"
                    },
                    icon = Icons.Filled.Palette,
                )
                GhostButton(
                    "Как акцент",
                    { vm.updateSettings { it.copy(vizColor = 0) } },
                    enabled = settings.vizColor != 0,
                )
            }
        }

        // ---------- данные ----------
        Panel(Modifier.fillMaxWidth()) {
            SectionTitle("Плейлисты")
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GhostButton(
                    "Экспорт в файл",
                    { exportLauncher.launch("wextly_playlists.json") },
                    icon = Icons.Filled.FileUpload,
                )
                GhostButton(
                    "Импорт из файла",
                    { importLauncher.launch(arrayOf("*/*")) },
                    icon = Icons.Filled.FileDownload,
                )
            }
        }

        Panel(Modifier.fillMaxWidth()) {
            SectionTitle("SoundCloud")
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = settings.scClientId,
                onValueChange = { v -> vm.updateSettings { it.copy(scClientId = v.trim()) } },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = pillFieldColors(),
                label = { Text("client_id") },
            )
        }
        Spacer(Modifier.height(LocalBottomInset.current))
    }

    when (colorTarget) {
        "bg" -> ColorPickerDialog(
            title = "Цвет фона",
            initial = Color(settings.bgColor),
            onLive = { c -> vm.updateSettings { it.copy(bgType = "color", bgColor = c.toArgb()) } },
            onApply = { c ->
                vm.updateSettings { it.copy(bgType = "color", bgColor = c.toArgb()) }
                colorTarget = null
            },
            onCancel = {
                vm.updateSettings { it.copy(bgType = backupType, bgColor = backupColor) }
                colorTarget = null
            },
        )
        "accent" -> ColorPickerDialog(
            title = "Акцентный цвет",
            initial = style.accent,
            onLive = { c -> vm.updateSettings { it.copy(accent = c.toArgb()) } },
            onApply = { c ->
                vm.updateSettings { it.copy(accent = c.toArgb()) }
                colorTarget = null
            },
            onCancel = {
                vm.updateSettings { it.copy(accent = backupColor) }
                colorTarget = null
            },
        )
        "text" -> ColorPickerDialog(
            title = "Цвет текста",
            initial = Color(settings.textColor),
            onLive = { c -> vm.updateSettings { it.copy(textColor = c.toArgb()) } },
            onApply = { c ->
                vm.updateSettings { it.copy(textColor = c.toArgb()) }
                colorTarget = null
            },
            onCancel = {
                vm.updateSettings { it.copy(textColor = backupColor) }
                colorTarget = null
            },
        )
        "viz" -> ColorPickerDialog(
            title = "Цвет эквалайзера",
            initial = if (settings.vizColor != 0) Color(settings.vizColor) else style.accent,
            onLive = { c -> vm.updateSettings { it.copy(vizColor = c.toArgb()) } },
            onApply = { c ->
                vm.updateSettings { it.copy(vizColor = c.toArgb()) }
                colorTarget = null
            },
            onCancel = {
                vm.updateSettings { it.copy(vizColor = backupColor) }
                colorTarget = null
            },
        )
        else -> Unit
    }
}
