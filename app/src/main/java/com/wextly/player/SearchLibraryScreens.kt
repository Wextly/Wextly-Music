package com.wextly.player

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun SearchScreen(vm: PlayerViewModel, onPlayed: () -> Unit) {
    val state by vm.search.collectAsState()
    val library by vm.library.collectAsState()
    val ui by vm.ui.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf<MenuTarget?>(null) }
    var savePicker by remember { mutableStateOf(false) }
    var saveNew by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Поиск", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text("Название или ссылка SoundCloud") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { vm.search(query) }),
            )
            Spacer(Modifier.width(8.dp))
            GhostIconButton(
                Icons.Filled.Search, "Искать", { vm.search(query) },
                size = 52.dp, accent = true,
            )
        }
        Spacer(Modifier.height(8.dp))

        when (val s = state) {
            SearchState.Idle -> Text(
                "Введи название трека или исполнителя либо вставь ссылку на трек или плейлист SoundCloud.",
                color = Color.White.copy(alpha = 0.65f),
            )
            SearchState.Loading -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Ищу…", color = Color.White.copy(alpha = 0.65f))
            }
            is SearchState.Failed -> Text(s.message, color = Color(0xFFFF6B6B))
            is SearchState.Done -> {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "Найдено: ${s.results.size}",
                        color = Color.White.copy(alpha = 0.65f),
                    )
                    if (s.results.size > 1) {
                        GhostButton(
                            "Всё в плейлист", { savePicker = true },
                            icon = Icons.Filled.PlaylistAdd,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(s.results, key = { _, t -> t.id }) { index, track ->
                        TrackRow(
                            track = track,
                            isFavorite = track.id in library.favorites,
                            isCurrent = track.id == ui.mediaId,
                            onClick = {
                                vm.playTracks(s.results, index, "Поиск")
                                onPlayed()
                            },
                            onMore = { menu = MenuTarget(track) },
                        )
                    }
                }

                if (savePicker) {
                    PlaylistPickerDialog(
                        playlists = library.playlists,
                        onPick = {
                            vm.addAllToPlaylist(it.id, s.results)
                            savePicker = false
                        },
                        onNew = {
                            savePicker = false
                            saveNew = true
                        },
                        onCancel = { savePicker = false },
                    )
                }
                if (saveNew) {
                    NameDialog(
                        title = "Новый плейлист",
                        initial = query.take(40),
                        confirm = "Создать",
                        onOk = { name ->
                            val id = vm.createPlaylist(name)
                            vm.addAllToPlaylist(id, s.results)
                            saveNew = false
                        },
                        onCancel = { saveNew = false },
                    )
                }
            }
        }
    }

    TrackMenuHost(vm, menu) { menu = null }
}

private fun listIcon(id: String): ImageVector = when (id) {
    LIST_ALL -> Icons.Filled.LibraryMusic
    LIST_FAV -> Icons.Filled.Favorite
    LIST_RECENT -> Icons.Filled.History
    LIST_TOP -> Icons.Filled.TrendingUp
    else -> Icons.Filled.QueueMusic
}

@Composable
private fun ListCard(name: String, count: Int, icon: ImageVector, onClick: () -> Unit) {
    val style = LocalStyle.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White.copy(alpha = (style.buttonAlpha * 0.9f + 0.02f).coerceAtMost(0.25f)))
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(style.accent.copy(alpha = 0.5f)),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = Color.White)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "Треков: $count",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.65f),
            )
        }
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = Color.White.copy(alpha = 0.5f))
    }
}

@Composable
fun LibraryScreen(vm: PlayerViewModel, onPlayed: () -> Unit) {
    val library by vm.library.collectAsState()
    val settings by vm.settings.collectAsState()
    val ui by vm.ui.collectAsState()

    var openList by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf<MenuTarget?>(null) }
    var showNew by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.addUris(uris)
    }

    // Плейлист могли удалить: тогда возвращаемся к списку
    val current = openList?.takeIf { id -> isSpecialList(id) || library.playlists.any { it.id == id } }
    val listName = if (current != null) library.listName(current) else ""
    val source = current ?: LIST_ALL
    val ordered = library.tracksFor(source).let {
        if (source == LIST_RECENT || source == LIST_TOP) it else sortTracks(it, settings.sortMode)
    }
    val tracks = filterTracks(ordered, query)
    val searching = current == null && query.isNotBlank()

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        if (current == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Библиотека",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f),
                )
                GhostIconButton(
                    Icons.Filled.Add, "Новый плейлист", { showNew = true },
                    size = 44.dp, iconSize = 22.dp, accent = true,
                )
            }
            Spacer(Modifier.height(8.dp))
            GhostButton(
                "Добавить файлы", { picker.launch(arrayOf("audio/*")) },
                icon = Icons.Filled.FolderOpen,
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { openList = null; query = "" }) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Назад")
                }
                Text(
                    listName,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (!isSpecialList(current)) {
                    IconButton(onClick = { showRename = true }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Переименовать")
                    }
                    IconButton(onClick = { showDelete = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Удалить плейлист")
                    }
                }
            }
            Text(
                "Треков: ${library.tracksFor(current).size}",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.65f),
            )
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GhostButton(
                    "Играть",
                    {
                        vm.playTracks(tracks, 0, listName)
                        onPlayed()
                    },
                    icon = Icons.Filled.PlayArrow,
                    enabled = tracks.isNotEmpty(),
                )
                GhostButton(
                    "Перемешать",
                    {
                        vm.playTracks(tracks.shuffled(), 0, listName)
                        onPlayed()
                    },
                    icon = Icons.Filled.Shuffle,
                    enabled = tracks.isNotEmpty(),
                )
                if (current != LIST_RECENT && current != LIST_TOP) {
                    GhostButton(
                        sortLabel(settings.sortMode).replaceFirstChar { it.uppercase() },
                        { vm.updateSettings { it.copy(sortMode = nextSortMode(it.sortMode)) } },
                        icon = Icons.Filled.Sort,
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("Поиск в библиотеке") },
        )
        Spacer(Modifier.height(8.dp))

        if (current == null && !searching) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SPECIAL_LISTS, key = { it.first }) { (id, name) ->
                    ListCard(name, library.tracksFor(id).size, listIcon(id)) { openList = id }
                }
                items(library.playlists, key = { it.id }) { playlist ->
                    ListCard(
                        playlist.name,
                        library.tracksFor(playlist.id).size,
                        listIcon(playlist.id),
                    ) { openList = playlist.id }
                }
                if (library.playlists.isEmpty()) {
                    item {
                        Text(
                            "Создай плейлист кнопкой «+», а треки добавляй через меню ⋮ у любого трека.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.55f),
                        )
                    }
                }
            }
        } else {
            if (tracks.isEmpty()) {
                Text(
                    if (query.isNotBlank()) "Ничего не найдено." else "Здесь пока пусто.",
                    color = Color.White.copy(alpha = 0.65f),
                )
            }
            val queueName = if (searching) "Поиск: $query" else listName
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(tracks, key = { _, t -> t.id }) { index, track ->
                    TrackRow(
                        track = track,
                        isFavorite = track.id in library.favorites,
                        isCurrent = track.id == ui.mediaId,
                        onClick = {
                            vm.playTracks(tracks, index, queueName)
                            onPlayed()
                        },
                        onMore = { menu = MenuTarget(track, source) },
                    )
                }
            }
        }
    }

    TrackMenuHost(vm, menu) { menu = null }

    if (showNew) {
        NameDialog(
            title = "Новый плейлист",
            initial = "",
            confirm = "Создать",
            onOk = {
                vm.createPlaylist(it)
                showNew = false
            },
            onCancel = { showNew = false },
        )
    }
    if (showRename && current != null) {
        NameDialog(
            title = "Переименовать плейлист",
            initial = listName,
            confirm = "Сохранить",
            onOk = {
                vm.renamePlaylist(current, it)
                showRename = false
            },
            onCancel = { showRename = false },
        )
    }
    if (showDelete && current != null) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("Удалить плейлист?") },
            text = { Text("«$listName» будет удалён. Сами треки останутся в библиотеке.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deletePlaylist(current)
                    openList = null
                    showDelete = false
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("Отмена") } },
        )
    }
}
