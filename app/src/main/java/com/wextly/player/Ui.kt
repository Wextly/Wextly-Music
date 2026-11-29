package com.wextly.player

import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder

@Composable
fun WextlyApp(vm: PlayerViewModel, updates: UpdateViewModel) {
    val settings by vm.settings.collectAsState()
    val ui by vm.ui.collectAsState()
    val updateState by updates.state.collectAsState()
    val context = LocalContext.current

    val accent = Color(settings.accent)
    val style = Style(accent, settings.panelOpacity, settings.buttonOpacity, settings.cornerDp.dp)
    val hasUpdate = updateState is UpdateState.Available || updateState is UpdateState.ReadyToInstall

    // Загрузчик картинок с поддержкой анимированных GIF (для фона)
    val gifLoader = remember {
        ImageLoader.Builder(context)
            .components {
                if (Build.VERSION.SDK_INT >= 28) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .build()
    }

    // Короткие сообщения от плеера («Добавлено в очередь» и т.п.)
    LaunchedEffect(Unit) {
        vm.events.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    var tab by remember { mutableIntStateOf(0) }
    BackHandler(enabled = tab != 0) { tab = 0 }

    CompositionLocalProvider(LocalStyle provides style) {
        MaterialTheme(
            colorScheme = darkColorScheme(
                primary = accent,
                background = Color(settings.bgColor),
                surface = Color(0xFF1C1C38),
                onBackground = Color.White,
                onSurface = Color.White,
            ),
        ) {
            Box(Modifier.fillMaxSize().background(Color(settings.bgColor))) {
                val bgUri = settings.bgImageUri
                if (settings.bgType == "image" && bgUri != null) {
                    AsyncImage(
                        model = bgUri,
                        contentDescription = null,
                        imageLoader = gifLoader,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)))
                }

                Scaffold(
                    containerColor = Color.Transparent,
                    contentColor = Color.White,
                    bottomBar = {
                        Column {
                            if (tab != 0 && ui.hasMedia) {
                                MiniPlayer(vm, ui) { tab = 0 }
                            }
                            NavigationBar(
                                containerColor = Color.Black.copy(
                                    alpha = (settings.panelOpacity + 0.1f).coerceAtMost(0.95f)
                                ),
                            ) {
                                val colors = NavigationBarItemDefaults.colors(
                                    indicatorColor = accent.copy(alpha = 0.45f),
                                )
                                NavigationBarItem(
                                    selected = tab == 0,
                                    onClick = { tab = 0 },
                                    colors = colors,
                                    icon = { Icon(Icons.Filled.PlayCircleFilled, contentDescription = null) },
                                    label = { Text("Плеер") },
                                )
                                NavigationBarItem(
                                    selected = tab == 1,
                                    onClick = { tab = 1 },
                                    colors = colors,
                                    icon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                    label = { Text("Поиск") },
                                )
                                NavigationBarItem(
                                    selected = tab == 2,
                                    onClick = { tab = 2 },
                                    colors = colors,
                                    icon = { Icon(Icons.Filled.LibraryMusic, contentDescription = null) },
                                    label = { Text("Библиотека") },
                                )
                                NavigationBarItem(
                                    selected = tab == 3,
                                    onClick = { tab = 3 },
                                    colors = colors,
                                    icon = {
                                        // Точка на значке настроек, если есть новая версия
                                        BadgedBox(badge = { if (hasUpdate) Badge() }) {
                                            Icon(Icons.Filled.Settings, contentDescription = null)
                                        }
                                    },
                                    label = { Text("Настройки") },
                                )
                            }
                        }
                    },
                ) { padding ->
                    Box(Modifier.padding(padding).fillMaxSize()) {
                        when (tab) {
                            0 -> PlayerScreen(vm)
                            1 -> SearchScreen(vm, onPlayed = { tab = 0 })
                            2 -> LibraryScreen(vm, onPlayed = { tab = 0 })
                            else -> SettingsScreen(vm, updates)
                        }
                    }
                }
            }
        }
    }
}

/** Маленький плеер над нижним меню на других вкладках. */
@Composable
private fun MiniPlayer(vm: PlayerViewModel, ui: PlayerUi, onOpen: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color.Black.copy(alpha = LocalStyle.current.panelAlpha))
            .clickable(onClick = onOpen)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TrackArt(ui.artPath, ui.artUrl, Modifier.size(40.dp), 12.dp, 20.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(ui.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                ui.artist,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = { vm.togglePlay() }) {
            Icon(
                if (ui.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (ui.isPlaying) "Пауза" else "Играть",
            )
        }
    }
}
