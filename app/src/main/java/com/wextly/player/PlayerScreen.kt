package com.wextly.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Notes
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import kotlinx.coroutines.delay

@Composable
fun PlayerScreen(vm: PlayerViewModel) {
    val ui by vm.ui.collectAsState()
    val settings by vm.settings.collectAsState()
    val library by vm.library.collectAsState()
    val sleep by vm.sleep.collectAsState()
    val style = LocalStyle.current

    var showQueue by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }

    val mediaId = ui.mediaId
    val isFavorite = mediaId != null && mediaId in library.favorites
    val sleepLeft = sleep.secondsLeft
    val speedText = if (ui.speed % 1f == 0f) "${ui.speed.toInt()}×" else "${ui.speed}×"
    val vizColor = if (settings.vizColor != 0) Color(settings.vizColor) else style.accent

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TrackArt(
            artPath = ui.artPath,
            artUrl = ui.artUrl,
            modifier = Modifier.size(280.dp),
            corner = 32.dp,
            iconSize = 96.dp,
        )

        if (settings.vizEnabled) {
            Spacer(Modifier.height(10.dp))
            EqualizerView(playing = ui.isPlaying, style = settings.vizStyle, color = vizColor)
        }

        Spacer(Modifier.height(10.dp))
        Panel(Modifier.fillMaxWidth(), corner = 24.dp, padding = 18.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        ui.title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (ui.isLoading) "Загрузка…" else ui.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = { if (mediaId != null) vm.toggleFavorite(mediaId) },
                    enabled = mediaId != null,
                ) {
                    Icon(
                        if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "Избранное",
                        tint = if (isFavorite) Color(0xFFFF5D7A) else Color.White,
                    )
                }
            }

            ProgressSection(
                vm = vm,
                durationMs = ui.durationMs,
                showRemaining = settings.showRemaining,
                onToggleRemaining = {
                    vm.updateSettings { it.copy(showRemaining = !it.showRemaining) }
                },
            )

            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GhostIconButton(
                    Icons.Filled.Shuffle, "Перемешать", { vm.toggleShuffle() },
                    size = 46.dp, iconSize = 22.dp,
                    tint = if (ui.shuffle) style.accent else Color.White.copy(alpha = 0.55f),
                )
                GhostIconButton(Icons.Filled.SkipPrevious, "Назад", { vm.previous() }, iconSize = 28.dp)
                GhostIconButton(
                    if (ui.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    if (ui.isPlaying) "Пауза" else "Играть",
                    { vm.togglePlay() },
                    size = 76.dp, iconSize = 40.dp, accent = true,
                )
                GhostIconButton(Icons.Filled.SkipNext, "Далее", { vm.next() }, iconSize = 28.dp)
                GhostIconButton(
                    if (ui.repeatMode == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                    "Повтор", { vm.cycleRepeat() },
                    size = 46.dp, iconSize = 22.dp,
                    tint = if (ui.repeatMode == Player.REPEAT_MODE_OFF) {
                        Color.White.copy(alpha = 0.55f)
                    } else {
                        style.accent
                    },
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Panel(Modifier.fillMaxWidth(), corner = 20.dp, padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.VolumeUp, contentDescription = null, tint = Color.White.copy(alpha = 0.7f))
                Slider(
                    value = ui.volume,
                    onValueChange = { vm.setVolume(it) },
                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                    colors = accentSliderColors(),
                )
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GhostButton("Очередь", { showQueue = true }, icon = Icons.Filled.QueueMusic)
                GhostButton(speedText, { vm.cycleSpeed() }, icon = Icons.Filled.Speed)
                GhostButton("Сон", { showSleep = true }, icon = Icons.Filled.Timer)
                GhostButton("Текст", { showLyrics = true }, icon = Icons.Filled.Notes, enabled = ui.hasMedia)
            }
            if (sleepLeft != null) {
                Text(
                    "Сон через ${formatSleep(sleepLeft)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.padding(top = 8.dp),
                )
            } else if (sleep.endOfTrack) {
                Text(
                    "Сон: в конце трека",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }

        if (ui.hasMedia) {
            Spacer(Modifier.height(10.dp))
            Panel(
                Modifier
                    .fillMaxWidth()
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
                    .clickable { vm.next() },
                corner = 20.dp,
                padding = 14.dp,
            ) {
                Text(
                    "${queueLabel(ui)} · трек ${ui.index + 1} из ${ui.count}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.5f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "Далее",
                    style = MaterialTheme.typography.labelMedium,
                    color = style.accent,
                )
                Text(
                    ui.nextTitle ?: "Дальше ничего не играет",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val nextArtist = ui.nextArtist
                if (!nextArtist.isNullOrEmpty()) {
                    Text(
                        nextArtist,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.6f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (showQueue) QueueDialog(vm, ui) { showQueue = false }
    if (showSleep) SleepDialog(vm) { showSleep = false }
    if (showLyrics) LyricsDialog(vm, ui.title, ui.artist) { showLyrics = false }
}

private fun queueLabel(ui: PlayerUi): String = ui.queueName.ifEmpty { "Очередь" }

@Composable
fun accentSliderColors() = SliderDefaults.colors(
    thumbColor = LocalStyle.current.accent,
    activeTrackColor = LocalStyle.current.accent,
    inactiveTrackColor = Color.White.copy(alpha = 0.2f),
)

/** Ползунок перемотки с временем. Положение опрашивается только здесь, чтобы не перерисовывать весь экран. */
@Composable
private fun ProgressSection(
    vm: PlayerViewModel,
    durationMs: Long,
    showRemaining: Boolean,
    onToggleRemaining: () -> Unit,
) {
    var position by remember { mutableLongStateOf(0L) }
    var drag by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            if (drag == null) position = vm.position()
            delay(250)
        }
    }

    val total = durationMs.coerceAtLeast(1L)
    val shown = drag ?: (position.toFloat() / total).coerceIn(0f, 1f)
    val elapsed = (shown * total).toLong()

    Slider(
        value = shown,
        onValueChange = { drag = it },
        onValueChangeFinished = {
            val d = drag
            if (d != null) vm.seekTo((d * total).toLong())
            drag = null
        },
        colors = accentSliderColors(),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            formatTime(elapsed),
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.7f),
        )
        Text(
            when {
                durationMs <= 0 -> "--:--"
                showRemaining -> "-" + formatTime(total - elapsed)
                else -> formatTime(durationMs)
            },
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.7f),
            modifier = Modifier.clickable(onClick = onToggleRemaining).padding(start = 8.dp),
        )
    }
}

@Composable
private fun QueueDialog(vm: PlayerViewModel, ui: PlayerUi, onClose: () -> Unit) {
    var saving by remember { mutableStateOf(false) }
    val accent = LocalStyle.current.accent

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Очередь (${ui.count})") },
        text = {
            if (ui.queue.isEmpty()) {
                Text("Очередь пуста")
            } else {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    itemsIndexed(ui.queue) { index, entry ->
                        val current = index == ui.index
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(if (current) accent.copy(alpha = 0.25f) else Color.Transparent)
                                .clickable { vm.playQueueIndex(index) }
                                .padding(start = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    (if (current) "▶ " else "") + entry.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    entry.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { vm.moveInQueue(index, index - 1) }) {
                                Icon(Icons.Filled.ArrowUpward, contentDescription = "Выше")
                            }
                            IconButton(onClick = { vm.moveInQueue(index, index + 1) }) {
                                Icon(Icons.Filled.ArrowDownward, contentDescription = "Ниже")
                            }
                            IconButton(onClick = { vm.removeFromQueue(index) }) {
                                Icon(Icons.Filled.Close, contentDescription = "Убрать")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = { saving = true }) { Text("В плейлист") }
                TextButton(onClick = onClose) { Text("Закрыть") }
            }
        },
        dismissButton = {
            TextButton(onClick = {
                vm.clearQueue()
                onClose()
            }) { Text("Очистить") }
        },
    )

    if (saving) {
        NameDialog(
            title = "Сохранить очередь как плейлист",
            initial = ui.queueName,
            confirm = "Создать",
            onOk = {
                vm.saveQueueAsPlaylist(it)
                saving = false
            },
            onCancel = { saving = false },
        )
    }
}

@Composable
private fun OptionRow(text: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
    ) {
        Text(text)
    }
}

@Composable
private fun SleepDialog(vm: PlayerViewModel, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Таймер сна") },
        text = {
            Column {
                listOf(15, 30, 45, 60, 90).forEach { minutes ->
                    OptionRow("Через $minutes мин") {
                        vm.setSleep(minutes)
                        onClose()
                    }
                }
                OptionRow("В конце трека") {
                    vm.setSleep(null, true)
                    onClose()
                }
                OptionRow("Выключить таймер") {
                    vm.setSleep(null)
                    onClose()
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Закрыть") } },
    )
}

@Composable
fun LyricsDialog(vm: PlayerViewModel, title: String, artist: String, onClose: () -> Unit) {
    val state by vm.lyrics.collectAsState()
    val guess = remember(title, artist) { guessArtistTitle(title, artist) }
    val skipArtist = guess.first == "Неизвестный исполнитель" || guess.first == "SoundCloud"
    var artistText by remember { mutableStateOf(if (skipArtist) "" else guess.first) }
    var titleText by remember { mutableStateOf(guess.second) }

    DisposableEffect(Unit) {
        onDispose { vm.clearLyrics() }
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Текст песни") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = artistText,
                    onValueChange = { artistText = it },
                    singleLine = true,
                    label = { Text("Исполнитель") },
                )
                OutlinedTextField(
                    value = titleText,
                    onValueChange = { titleText = it },
                    singleLine = true,
                    label = { Text("Название") },
                    modifier = Modifier.padding(top = 8.dp),
                )
                Spacer(Modifier.width(1.dp).height(12.dp))
                when (val s = state) {
                    LyricsState.Idle -> Text("Проверь исполнителя и название, затем нажми «Найти».")
                    LyricsState.Loading -> Text("Ищу текст…")
                    is LyricsState.Done -> SelectionContainer { Text(s.text) }
                    is LyricsState.Failed -> Text("${s.message}. Попробуй изменить исполнителя или название.")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.loadLyrics(artistText, titleText) }) { Text("Найти") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Закрыть") } },
    )
}
