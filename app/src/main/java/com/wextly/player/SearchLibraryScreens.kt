package com.wextly.player

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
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
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Sort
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Gray = Color(0xFF9A9A9F)

@Composable
fun SearchScreen(vm: PlayerViewModel, onPlayed: () -> Unit) {
    val state by vm.search.collectAsState()
    val library by vm.library.collectAsState()
    val ui by vm.ui.collectAsState()
    val inset = LocalBottomInset.current
    var query by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf<MenuTarget?>(null) }
    var savePicker by remember { mutableStateOf(false) }
    var saveNew by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(top = 16.dp)) {
        Text("Поиск", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = pillFieldColors(),
                placeholder = { Text("Название или ссылка SoundCloud") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = Gray) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { vm.search(query) }),
            )
            Spacer(Modifier.width(8.dp))
            GhostIconButton(
                Icons.Filled.Search, "Искать", { vm.search(query) },
                size = 52.dp, accent = true,
            )
        }
        Spacer(Modifier.height(10.dp))

        when (val s = state) {
            SearchState.Idle -> Text(
                "Введи название или вставь ссылку на трек или плейлист SoundCloud.",
                color = Gray,
            )
            SearchState.Loading -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(6) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ShimmerBox(Modifier.size(52.dp), 16.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            ShimmerBox(Modifier.fillMaxWidth(0.7f).height(14.dp), 7.dp)
                            Spacer(Modifier.height(8.dp))
                            ShimmerBox(Modifier.fillMaxWidth(0.4f).height(12.dp), 6.dp)
                        }
                    }
                }
            }
            is SearchState.Failed -> Text(s.message, color = Color(0xFFFF6B6B))
            is SearchState.Done -> {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Найдено: ${s.results.size}", color = Gray)
                    if (s.results.size > 1) {
                        GhostButton(
                            "Всё в плейлист", { savePicker = true },
                            icon = Icons.Filled.PlaylistAdd,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = inset),
                ) {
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
                            modifier = Modifier.animateItem(),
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

/** Квадратная плитка списка: обложка и подпись на тёмном градиенте. */
@Composable
private fun ListTile(
    name: String,
    count: Int,
    cover: Track?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(26.dp))
            .bounceClick(onClick),
    ) {
        TrackArt(cover?.artPath, cover?.artUrl, Modifier.fillMaxSize(), 26.dp, 48.dp)
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.4f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.78f),
                        )
                    )
                )
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp),
        ) {
            Text(
                name,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text("Треков: $count", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
        }
    }
}

@Composable
fun LibraryScreen(
    vm: PlayerViewModel,
    openList: String?,
    onOpenList: (String?) -> Unit,
    onPlayed: () -> Unit,
) {
    val library by vm.library.collectAsState()
    val settings by vm.settings.collectAsState()
    val ui by vm.ui.collectAsState()
    val inset = LocalBottomInset.current

    var query by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf<MenuTarget?>(null) }
    var showNew by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.addUris(uris)
    }

    // Плейлист могли удалить: тогда возвращаемся к списку
    val currentList = openList?.takeIf { id -> isSpecialList(id) || library.playlists.any { it.id == id } }
    val currentName = if (currentList != null) library.listName(currentList) else ""

    AnimatedContent(
        targetState = currentList,
        transitionSpec = {
            if (targetState != null) {
                (fadeIn(tween(280)) + slideInHorizontally(tween(320)) { it / 6 }) togetherWith
                    (fadeOut(tween(200)) + slideOutHorizontally(tween(320)) { -it / 6 })
            } else {
                (fadeIn(tween(280)) + slideInHorizontally(tween(320)) { -it / 6 }) togetherWith
                    (fadeOut(tween(200)) + slideOutHorizontally(tween(320)) { it / 6 })
            }
        },
        label = "library",
    ) { current ->
        val listName = if (current != null) library.listName(current) else ""
        val source = current ?: LIST_ALL
        val ordered = library.tracksFor(source).let {
            if (source == LIST_RECENT || source == LIST_TOP) it else sortTracks(it, settings.sortMode)
        }
        val tracks = filterTracks(ordered, query)
        val searching = current == null && query.isNotBlank()

        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(top = 16.dp)) {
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
                    IconButton(onClick = {
                        onOpenList(null)
                        query = ""
                    }) {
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
                    color = Gray,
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

            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = pillFieldColors(),
                placeholder = { Text("Поиск в библиотеке") },
            )
            Spacer(Modifier.height(10.dp))

            if (current == null && !searching) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = inset),
                ) {
                    gridItems(SPECIAL_LISTS, key = { it.first }) { (id, name) ->
                        val list = library.tracksFor(id)
                        ListTile(
                            name, list.size,
                            list.firstOrNull { it.artPath != null || it.artUrl != null } ?: list.firstOrNull(),
                            { onOpenList(id) },
                            Modifier.animateItem(),
                        )
                    }
                    gridItems(library.playlists, key = { it.id }) { playlist ->
                        val list = library.tracksFor(playlist.id)
                        ListTile(
                            playlist.name, list.size,
                            list.firstOrNull { it.artPath != null || it.artUrl != null } ?: list.firstOrNull(),
                            { onOpenList(playlist.id) },
                            Modifier.animateItem(),
                        )
                    }
                    if (library.playlists.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                "Создай плейлист кнопкой «+», а треки добавляй через меню ⋮ у любого трека.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Gray,
                            )
                        }
                    }
                }
            } else {
                if (tracks.isEmpty()) {
                    Text(
                        if (query.isNotBlank()) "Ничего не найдено." else "Здесь пока пусто.",
                        color = Gray,
                    )
                }
                val queueName = if (searching) "Поиск: $query" else listName
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = inset),
                ) {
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
                            modifier = Modifier.animateItem(),
                        )
                    }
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
    if (showRename && currentList != null) {
        NameDialog(
            title = "Переименовать плейлист",
            initial = currentName,
            confirm = "Сохранить",
            onOk = {
                vm.renamePlaylist(currentList, it)
                showRename = false
            },
            onCancel = { showRename = false },
        )
    }
    if (showDelete && currentList != null) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("Удалить плейлист?") },
            text = { Text("«$currentName» будет удалён. Сами треки останутся в библиотеке.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deletePlaylist(currentList)
                    onOpenList(null)
                    showDelete = false
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("Отмена") } },
        )
    }
}
