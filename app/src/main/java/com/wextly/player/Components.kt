package com.wextly.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Notes
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.QueuePlayNext
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.io.File

/** Оформление, которое пользователь настраивает в «Настройках». */
data class Style(
    val accent: Color,
    val panelAlpha: Float,
    val buttonAlpha: Float,
    val corner: Dp,
    val text: Color = Color.White,
)

val LocalStyle = compositionLocalOf {
    Style(Color(0xFF7C5CFF), 0.9f, 0.08f, 16.dp)
}

val PALETTE = listOf(
    Color(0xFF000000), Color(0xFF14142B), Color(0xFF0F172A), Color(0xFF1E293B),
    Color(0xFF2A1740), Color(0xFF3B1620), Color(0xFF0E3B30), Color(0xFF1C1917),
    Color(0xFF7C5CFF), Color(0xFF2DA8FF), Color(0xFF22C58B), Color(0xFFFF8A3D),
    Color(0xFFFF4D8D), Color(0xFFE5C100), Color(0xFFEF4444), Color(0xFF14B8A6),
    Color(0xFFA855F7), Color(0xFFF97316), Color(0xFF84CC16), Color(0xFF06B6D4),
    Color(0xFFEC4899), Color(0xFFFFFFFF), Color(0xFF94A3B8), Color(0xFFFDE68A),
)

val TEXT_COLORS = listOf(
    Color(0xFFFFFFFF), Color(0xFFF2F2F7), Color(0xFFFFE9D6), Color(0xFFFFD6E7),
    Color(0xFFD6EBFF), Color(0xFFD6FFE3), Color(0xFFFFF3B0), Color(0xFF000000),
)

val BACKGROUND_COLORS = listOf(
    Color(0xFF0A0A0A), Color(0xFF14142B), Color(0xFF0F172A), Color(0xFF1E293B), Color(0xFF2A1740),
    Color(0xFF3B1620), Color(0xFF0E3B30), Color(0xFF1C1917), Color(0xFF000000),
    Color(0xFF312E81), Color(0xFF134E4A), Color(0xFF4A044E), Color(0xFF7F1D1D),
)

val ACCENT_COLORS = listOf(
    Color(0xFFFFFFFF), Color(0xFF7C5CFF), Color(0xFF2DA8FF), Color(0xFF22C58B), Color(0xFFFF8A3D),
    Color(0xFFFF4D8D), Color(0xFFE5C100), Color(0xFFEF4444), Color(0xFF14B8A6),
    Color(0xFFA855F7), Color(0xFF84CC16), Color(0xFF06B6D4), Color(0xFFF472B6),
)

fun darken(color: Color, factor: Float = 0.35f): Color =
    Color(color.red * factor, color.green * factor, color.blue * factor, 1f)

fun hexOf(color: Color): String = "#%06X".format(0xFFFFFF and color.toArgb())

/** Отступ снизу под плавающие плашки (мини-плеер и нижнее меню). */
val LocalBottomInset = compositionLocalOf { 100.dp }

/** Нажатие с лёгкой «пружинкой»: элемент чуть уменьшается, пока его держат. */
fun Modifier.bounceClick(onClick: () -> Unit): Modifier = composed {
    val latestClick by rememberUpdatedState(onClick) // всегда вызываем свежую версию действия
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 500f),
        label = "press",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(Unit) {
            detectTapGestures(
                onPress = {
                    pressed = true
                    tryAwaitRelease()
                    pressed = false
                },
                onTap = { latestClick() },
            )
        }
}

/** Большая круглая кнопка «играть / пауза» цвета акцента. */
@Composable
fun PlayButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 80.dp,
) {
    val accent = LocalStyle.current.accent
    val content = if (accent.luminance() > 0.5f) Color.Black else LocalStyle.current.text
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(accent)
            .bounceClick(onClick),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = isPlaying,
            transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
            label = "playIcon",
        ) { playing ->
            Icon(
                if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (playing) "Пауза" else "Играть",
                tint = content,
                modifier = Modifier.size(size * 0.5f),
            )
        }
    }
}

/** Скруглённое поле ввода тёмно-серого цвета. */
@Composable
fun pillFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Color(0xFF16161D),
    unfocusedContainerColor = Color(0xFF16161D),
    focusedBorderColor = LocalStyle.current.accent.copy(alpha = 0.6f),
    unfocusedBorderColor = Color.Transparent,
)

/** Полупрозрачная панель. Прозрачность задаёт пользователь в настройках. */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    corner: Dp = 24.dp,
    padding: Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val style = LocalStyle.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(Color(0xFF16161D).copy(alpha = style.panelAlpha))
            .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(corner))
            .animateContentSize()
            .padding(padding),
        content = content,
    )
}

/** Кнопка с подписью: почти прозрачная заливка и тонкий контур. */
@Composable
fun GhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accent: Boolean = false,
    enabled: Boolean = true,
) {
    val style = LocalStyle.current
    val shape = RoundedCornerShape(style.corner)
    val base = if (accent) style.accent else LocalStyle.current.text
    val edge = if (accent) style.accent.copy(alpha = 0.65f) else LocalStyle.current.text.copy(alpha = 0.3f)
    Row(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.4f)
            .clip(shape)
            .background(base.copy(alpha = style.buttonAlpha))
            .border(1.dp, edge, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = LocalStyle.current.text)
        }
        Text(text, color = LocalStyle.current.text, style = MaterialTheme.typography.labelLarge)
    }
}

/** Квадратная кнопка-значок в том же прозрачном стиле. */
@Composable
fun GhostIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    iconSize: Dp = 26.dp,
    accent: Boolean = false,
    tint: Color = Color.Unspecified,
) {
    val style = LocalStyle.current
    val iconTint = if (tint == Color.Unspecified) style.text else tint
    val radius = if (style.corner < size / 2) style.corner else size / 2
    val shape = RoundedCornerShape(radius)
    val base = if (accent) style.accent else LocalStyle.current.text
    val edge = if (accent) style.accent.copy(alpha = 0.65f) else LocalStyle.current.text.copy(alpha = 0.3f)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(base.copy(alpha = style.buttonAlpha))
            .border(if (accent) 1.5.dp else 1.dp, edge, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = iconTint, modifier = Modifier.size(iconSize))
    }
}

/** Обложка трека: из файла, из интернета или значок на градиенте. */
@Composable
fun TrackArt(
    artPath: String?,
    artUrl: String?,
    modifier: Modifier = Modifier,
    corner: Dp = 14.dp,
    iconSize: Dp = 24.dp,
) {
    val style = LocalStyle.current
    val model: Any? = if (artPath != null) File(artPath) else artUrl
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(Brush.linearGradient(listOf(style.accent, darken(style.accent)))),
        contentAlignment = Alignment.Center,
    ) {
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                Icons.Filled.MusicNote,
                contentDescription = null,
                tint = LocalStyle.current.text.copy(alpha = 0.7f),
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@Composable
fun SwatchRow(colors: List<Color>, onPick: (Color) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        colors.forEach { c ->
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(c)
                    .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                    .clickable { onPick(c) }
            )
        }
    }
}

// ---------- диалоги ----------

@Composable
fun NameDialog(
    title: String,
    initial: String,
    confirm: String,
    onOk: (String) -> Unit,
    onCancel: () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text("Название") },
            )
        },
        confirmButton = {
            TextButton(onClick = { if (text.isNotBlank()) onOk(text.trim()) }) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Отмена") } },
    )
}

/** Выбор своего цвета: оттенок, насыщенность, яркость, HEX и готовые цвета. Цвет виден сразу. */
@Composable
fun ColorPickerDialog(
    title: String,
    initial: Color,
    onLive: (Color) -> Unit,
    onApply: (Color) -> Unit,
    onCancel: () -> Unit,
) {
    val start = remember {
        FloatArray(3).also { android.graphics.Color.colorToHSV(initial.toArgb(), it) }
    }
    var hue by remember { mutableFloatStateOf(start[0]) }
    var sat by remember { mutableFloatStateOf(start[1]) }
    var value by remember { mutableFloatStateOf(start[2]) }
    var hex by remember { mutableStateOf(hexOf(initial)) }

    fun current(): Color = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value)))

    fun push() {
        val c = current()
        hex = hexOf(c)
        onLive(c)
    }

    fun setFrom(c: Color) {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(c.toArgb(), hsv)
        hue = hsv[0]
        sat = hsv[1]
        value = hsv[2]
        push()
    }

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(current())
                )
                Text("Оттенок", style = MaterialTheme.typography.labelMedium)
                Slider(value = hue, onValueChange = { hue = it; push() }, valueRange = 0f..360f)
                Text("Насыщенность", style = MaterialTheme.typography.labelMedium)
                Slider(value = sat, onValueChange = { sat = it; push() }, valueRange = 0f..1f)
                Text("Яркость", style = MaterialTheme.typography.labelMedium)
                Slider(value = value, onValueChange = { value = it; push() }, valueRange = 0f..1f)
                OutlinedTextField(
                    value = hex,
                    onValueChange = { text ->
                        hex = text
                        if (text.trim().length == 7) {
                            try {
                                setFrom(Color(android.graphics.Color.parseColor(text.trim())))
                            } catch (e: IllegalArgumentException) {
                                // это не цвет: пока вводят, он может быть неполным
                            }
                        }
                    },
                    singleLine = true,
                    label = { Text("HEX, например #7C5CFF") },
                )
                Text("Готовые цвета", style = MaterialTheme.typography.labelMedium)
                SwatchRow(PALETTE) { setFrom(it) }
            }
        },
        confirmButton = { TextButton(onClick = { onApply(current()) }) { Text("Применить") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Отмена") } },
    )
}

class MenuAction(val icon: ImageVector, val label: String, val onClick: () -> Unit)

@Composable
fun ActionDialog(title: String, actions: List<MenuAction>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                actions.forEach { action ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                onDismiss()
                                action.onClick()
                            }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(action.icon, contentDescription = null)
                        Spacer(Modifier.width(14.dp))
                        Text(action.label)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
    )
}

@Composable
fun PlaylistPickerDialog(
    playlists: List<Playlist>,
    onPick: (Playlist) -> Unit,
    onNew: () -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("В какой плейлист добавить?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                playlists.forEach { p ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onPick(p) }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.PlaylistPlay, contentDescription = null)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "Треков: ${p.trackIds.size}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onNew)
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.PlaylistAdd, contentDescription = null)
                    Spacer(Modifier.width(14.dp))
                    Text("Новый плейлист…")
                }
            }
        },
        confirmButton = { TextButton(onClick = onCancel) { Text("Отмена") } },
    )
}

// ---------- строка трека и меню действий ----------

@Composable
fun TrackRow(
    track: Track,
    isFavorite: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val style = LocalStyle.current
    val fill = if (isCurrent) {
        style.accent.copy(alpha = 0.22f)
    } else {
        Color.White.copy(alpha = (style.buttonAlpha * 0.9f + 0.02f).coerceAtMost(0.25f))
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(fill)
            .clickable(onClick = onClick)
            .padding(start = 8.dp, top = 6.dp, bottom = 6.dp, end = 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TrackArt(track.artPath, track.artUrl, Modifier.size(46.dp), 14.dp, 22.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    track.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isFavorite) {
                    Icon(
                        Icons.Filled.Favorite,
                        contentDescription = null,
                        tint = Color(0xFFFF5D7A),
                        modifier = Modifier.padding(start = 4.dp).size(14.dp),
                    )
                }
            }
            val extra = if (track.durationMs > 0) " · ${formatTime(track.durationMs)}" else ""
            Text(
                track.artist + extra,
                style = MaterialTheme.typography.bodySmall,
                color = LocalStyle.current.text.copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onMore) {
            Icon(Icons.Filled.MoreVert, contentDescription = "Действия", tint = LocalStyle.current.text.copy(alpha = 0.7f))
        }
    }
}

class MenuTarget(val track: Track, val listId: String? = null)

/**
 * Меню действий с треком и все окна, которые из него открываются
 * (выбор плейлиста, новый плейлист, текст песни). Подключается на любом экране со списком.
 */
@Composable
fun TrackMenuHost(vm: PlayerViewModel, target: MenuTarget?, onClose: () -> Unit) {
    val library by vm.library.collectAsState()
    var pickFor by remember { mutableStateOf<Track?>(null) }
    var newFor by remember { mutableStateOf<Track?>(null) }
    var lyricsFor by remember { mutableStateOf<Track?>(null) }

    if (target != null) {
        val t = target.track
        val isFav = t.id in library.favorites
        val actions = buildList {
            add(MenuAction(Icons.Filled.PlayArrow, "Играть") { vm.playTracks(listOf(t), 0, t.title) })
            add(MenuAction(Icons.Filled.QueuePlayNext, "Играть следующим") { vm.playNext(t) })
            add(MenuAction(Icons.Filled.PlaylistPlay, "Добавить в очередь") { vm.addToQueue(t) })
            add(MenuAction(Icons.Filled.PlaylistAdd, "Добавить в плейлист…") { pickFor = t })
            add(
                MenuAction(
                    if (isFav) Icons.Filled.FavoriteBorder else Icons.Filled.Favorite,
                    if (isFav) "Убрать из избранного" else "В избранное",
                ) { vm.toggleFavorite(t.id) }
            )
            add(MenuAction(Icons.Filled.Radio, "Радио по треку") { vm.startRadio(t) })
            add(MenuAction(Icons.Filled.Notes, "Текст песни") { lyricsFor = t })
            val listId = target.listId
            if (listId != null && !isSpecialList(listId)) {
                add(MenuAction(Icons.Filled.Delete, "Убрать из плейлиста") {
                    vm.removeFromPlaylist(listId, t.id)
                })
            } else if (listId == LIST_ALL) {
                add(MenuAction(Icons.Filled.Delete, "Удалить из библиотеки") {
                    vm.removeFromLibrary(t.id)
                })
            }
        }
        ActionDialog(t.title, actions, onClose)
    }

    pickFor?.let { track ->
        PlaylistPickerDialog(
            playlists = library.playlists,
            onPick = {
                vm.addToPlaylist(it.id, track)
                pickFor = null
            },
            onNew = {
                newFor = track
                pickFor = null
            },
            onCancel = { pickFor = null },
        )
    }
    newFor?.let { track ->
        NameDialog(
            title = "Новый плейлист",
            initial = "",
            confirm = "Создать",
            onOk = { name ->
                val id = vm.createPlaylist(name)
                vm.addToPlaylist(id, track)
                newFor = null
            },
            onCancel = { newFor = null },
        )
    }
    lyricsFor?.let { track ->
        LyricsDialog(vm, track.title, track.artist) { lyricsFor = null }
    }
}
