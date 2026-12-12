package com.wextly.player

import androidx.compose.foundation.background
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material.icons.filled.KeyboardArrowDown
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
import androidx.compose.material.icons.filled.ThumbDown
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import kotlinx.coroutines.delay

@Composable
fun PlayerScreen(vm: PlayerViewModel, onClose: () -> Unit) {
    val ui by vm.ui.collectAsState()
    val settings by vm.settings.collectAsState()
    val library by vm.library.collectAsState()
    val sleep by vm.sleep.collectAsState()
    val waveOn by vm.waveActive.collectAsState()
    val style = LocalStyle.current
    val scope = rememberCoroutineScope()

    var showQueue by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }

    val mediaId = ui.mediaId
    val isFavorite = mediaId != null && mediaId in library.favorites
    val sleepLeft = sleep.secondsLeft
    val speedText = if (ui.speed % 1f == 0f) "${ui.speed.toInt()}×" else "${ui.speed}×"
    val vizColor = if (settings.vizColor != 0) Color(settings.vizColor) else style.accent
    val gray = style.text.copy(alpha = 0.6f)

    // Закрытие свайпом вниз: экран следует за пальцем и либо уезжает, либо пружинно возвращается
    val dragOffset = remember { Animatable(0f) }
    val dismissDrag = Modifier.pointerInput(Unit) {
        detectVerticalDragGestures(
            onDragEnd = {
                if (dragOffset.value > 260f) {
                    onClose()
                } else {
                    scope.launch { dragOffset.animateTo(0f, spring(dampingRatio = 0.75f)) }
                }
            },
            onDragCancel = { scope.launch { dragOffset.animateTo(0f) } },
        ) { change, delta ->
            change.consume()
            scope.launch { dragOffset.snapTo((dragOffset.value + delta).coerceAtLeast(0f)) }
        }
    }
    // Обложка «дышит»: на паузе чуть уменьшается
    val coverScale by animateFloatAsState(
        if (ui.isPlaying) 1f else 0.9f,
        spring(dampingRatio = 0.7f, stiffness = 260f),
        label = "coverScale",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(0, dragOffset.value.roundToInt()) }
            .graphicsLayer { alpha = 1f - (dragOffset.value / 1400f).coerceIn(0f, 0.5f) }
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.fillMaxWidth().then(dismissDrag),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .size(width = 40.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(style.text.copy(alpha = 0.25f))
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Свернуть",
                        modifier = Modifier.size(34.dp),
                    )
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("ИГРАЕТ ИЗ", fontSize = 11.sp, color = gray, fontWeight = FontWeight.Bold)
                    Text(
                        queueLabel(ui),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { showQueue = true }) {
                    Icon(Icons.Filled.QueueMusic, contentDescription = "Очередь")
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .graphicsLayer {
                    scaleX = coverScale
                    scaleY = coverScale
                }
                .shadow(
                    elevation = 36.dp,
                    shape = RoundedCornerShape(32.dp),
                    ambientColor = style.accent,
                    spotColor = style.accent,
                )
                .then(dismissDrag),
        ) {
            TrackArt(
                artPath = ui.artPath,
                artUrl = ui.artUrl,
                modifier = Modifier.fillMaxSize(),
                corner = 32.dp,
                iconSize = 96.dp,
            )
        }

        if (settings.vizEnabled) {
            Spacer(Modifier.height(14.dp))
            EqualizerView(playing = ui.isPlaying, style = settings.vizStyle, color = vizColor)
        }

        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    ui.title,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (ui.isLoading) "Загрузка…" else ui.artist,
                    style = MaterialTheme.typography.titleMedium,
                    color = gray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (waveOn) {
                IconButton(onClick = { vm.dislikeCurrent() }) {
                    Icon(
                        Icons.Filled.ThumbDown,
                        contentDescription = "Не нравится",
                        tint = gray,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
            IconButton(
                onClick = { if (mediaId != null) vm.toggleFavorite(mediaId) },
                enabled = mediaId != null,
            ) {
                AnimatedContent(
                    targetState = isFavorite,
                    transitionSpec = {
                        (scaleIn(spring(dampingRatio = 0.4f, stiffness = 500f)) + fadeIn(tween(120))) togetherWith
                            (scaleOut(tween(120)) + fadeOut(tween(120)))
                    },
                    label = "heart",
                ) { fav ->
                    Icon(
                        if (fav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "Избранное",
                        tint = if (fav) Color(0xFFFF5D7A) else style.text,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        ProgressSection(
            vm = vm,
            durationMs = ui.durationMs,
            showRemaining = settings.showRemaining,
            onToggleRemaining = {
                vm.updateSettings { it.copy(showRemaining = !it.showRemaining) }
            },
        )

        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { vm.toggleShuffle() }) {
                Icon(
                    Icons.Filled.Shuffle,
                    contentDescription = "Перемешать",
                    tint = if (ui.shuffle) style.accent else style.text.copy(alpha = 0.5f),
                )
            }
            IconButton(onClick = { vm.previous() }) {
                Icon(Icons.Filled.SkipPrevious, contentDescription = "Назад", modifier = Modifier.size(42.dp))
            }
            PlayButton(isPlaying = ui.isPlaying, onClick = { vm.togglePlay() }, size = 88.dp)
            IconButton(onClick = { vm.next() }) {
                Icon(Icons.Filled.SkipNext, contentDescription = "Далее", modifier = Modifier.size(42.dp))
            }
            IconButton(onClick = { vm.cycleRepeat() }) {
                Icon(
                    if (ui.repeatMode == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                    contentDescription = "Повтор",
                    tint = if (ui.repeatMode == Player.REPEAT_MODE_OFF) {
                        style.text.copy(alpha = 0.5f)
                    } else {
                        style.accent
                    },
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.VolumeUp, contentDescription = null, tint = gray)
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
                color = gray,
                modifier = Modifier.padding(top = 8.dp),
            )
        } else if (sleep.endOfTrack) {
            Text(
                "Сон: в конце трека",
                style = MaterialTheme.typography.bodySmall,
                color = gray,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        if (ui.hasMedia) {
            Spacer(Modifier.height(16.dp))
            Panel(
                Modifier.fillMaxWidth().bounceClick { vm.next() },
                corner = 24.dp,
                padding = 14.dp,
            ) {
                Text(
                    "ДАЛЕЕ · ${ui.index + 1} из ${ui.count}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = style.accent,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    ui.nextTitle ?: "Дальше ничего не играет",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val nextArtist = ui.nextArtist
                if (!nextArtist.isNullOrEmpty()) {
                    Text(
                        nextArtist,
                        style = MaterialTheme.typography.bodySmall,
                        color = gray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.navigationBarsPadding().height(28.dp))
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

/** Перемотка с временем. Положение опрашивается только здесь, чтобы не перерисовывать весь экран. */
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
    val target = drag ?: (position.toFloat() / total).coerceIn(0f, 1f)
    // Пока тянем бегунок, он следует за пальцем сразу, в остальное время едет плавно
    val shown by animateFloatAsState(
        target,
        if (drag == null) tween(260, easing = LinearEasing) else snap(),
        label = "seek",
    )
    val elapsed = (target * total).toLong()

    SeekBar(
        fraction = shown,
        onChange = { drag = it },
        onFinished = {
            val d = drag
            if (d != null) {
                vm.seekTo((d * total).toLong())
                position = (d * total).toLong()
            }
            drag = null
        },
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            formatTime(elapsed),
            style = MaterialTheme.typography.bodySmall,
            color = LocalStyle.current.text.copy(alpha = 0.65f),
        )
        Text(
            when {
                durationMs <= 0 -> "--:--"
                showRemaining -> "-" + formatTime(total - elapsed)
                else -> formatTime(durationMs)
            },
            style = MaterialTheme.typography.bodySmall,
            color = LocalStyle.current.text.copy(alpha = 0.65f),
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
