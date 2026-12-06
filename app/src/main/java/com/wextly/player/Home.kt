package com.wextly.player

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar

private val Gray = Color(0xFF9A9A9F)

private class HomeCard(
    val id: String,
    val title: String,
    val subtitle: String,
    val cover: Track?,
    val onClick: () -> Unit,
)

private fun greeting(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..11 -> "Доброе утро"
        in 12..17 -> "Добрый день"
        in 18..22 -> "Добрый вечер"
        else -> "Доброй ночи"
    }
}

/** «Мой вкус»: недавнее, избранное и частое, а если этого мало, то и остальные треки. */
private fun buildMix(lib: LibraryData): List<Track> {
    val result = LinkedHashMap<String, Track>()
    (lib.tracksFor(LIST_RECENT) + lib.tracksFor(LIST_FAV) + lib.tracksFor(LIST_TOP))
        .forEach { result[it.id] = it }
    if (result.size < 20) lib.tracks.forEach { if (result.size < 50) result.putIfAbsent(it.id, it) }
    return result.values.toList()
}

private fun artistsLine(tracks: List<Track>): String {
    val artists = tracks.map { it.artist }.filter { it.isNotBlank() }.distinct()
    if (artists.isEmpty()) return "${tracks.size} треков"
    val shown = artists.take(2).joinToString(", ")
    val rest = artists.size - 2
    return if (rest > 0) "$shown и ещё $rest" else shown
}

private fun firstWithArt(tracks: List<Track>): Track? =
    tracks.firstOrNull { it.artPath != null || it.artUrl != null } ?: tracks.firstOrNull()

@Composable
fun HomeScreen(
    vm: PlayerViewModel,
    onOpenList: (String) -> Unit,
    onGoLibrary: () -> Unit,
    onGoSearch: () -> Unit,
) {
    val library by vm.library.collectAsState()
    val ui by vm.ui.collectAsState()
    val settings by vm.settings.collectAsState()
    val waveOn by vm.waveActive.collectAsState()
    val inset = LocalBottomInset.current
    val style = LocalStyle.current

    val mix = remember(library) { buildMix(library) }
    val recent = remember(library) { library.tracksFor(LIST_RECENT) }
    val lastTrack = remember(library) {
        library.last.maxByOrNull { it.value }?.key?.let { id -> library.tracks.firstOrNull { it.id == id } }
    }

    val cards = remember(library, mix, lastTrack) {
        val list = mutableListOf<HomeCard>()
        if (mix.isNotEmpty()) {
            list.add(
                HomeCard("mix", "Для вас", artistsLine(mix), firstWithArt(mix)) {
                    vm.playTracks(mix.shuffled(), 0, "Для вас")
                }
            )
        }
        if (lastTrack != null) {
            list.add(
                HomeCard("radio", "Вкус по треку", lastTrack.artist, lastTrack) {
                    vm.startRadio(lastTrack)
                }
            )
        }
        listOf(LIST_RECENT, LIST_FAV, LIST_TOP).forEach { id ->
            val tracks = library.tracksFor(id)
            if (tracks.isNotEmpty()) {
                list.add(HomeCard(id, library.listName(id), artistsLine(tracks), firstWithArt(tracks)) { onOpenList(id) })
            }
        }
        library.playlists.forEach { playlist ->
            val tracks = library.tracksFor(playlist.id)
            list.add(
                HomeCard(
                    playlist.id,
                    playlist.name,
                    if (tracks.isEmpty()) "Пока пусто" else artistsLine(tracks),
                    firstWithArt(tracks),
                ) { onOpenList(playlist.id) }
            )
        }
        list
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(280.dp),
            contentAlignment = Alignment.Center,
        ) {
            HalftoneHeart(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(1.15f),
                color = LocalStyle.current.text,
            )
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "${greeting()},\nзвуки для вас",
                    style = MaterialTheme.typography.headlineLarge,
                )
                Spacer(Modifier.height(6.dp))
                Text("Моя волна", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Gray)
            }
            Spacer(Modifier.width(12.dp))
            PlayButton(
                isPlaying = waveOn && ui.isPlaying,
                onClick = {
                    if (waveOn && ui.hasMedia) vm.togglePlay() else vm.startWave()
                },
                size = 92.dp,
            )
        }

        Spacer(Modifier.height(18.dp))
        // Настроение волны
        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            WAVE_MOODS.forEach { (key, label) ->
                GhostButton(
                    label,
                    {
                        vm.updateSettings { it.copy(waveMood = key) }
                        if (waveOn) vm.startWave()
                    },
                    accent = settings.waveMood == key,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        // Знакомое или новое
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Знакомое", fontSize = 14.sp, color = Gray)
            Slider(
                value = settings.waveNovelty,
                onValueChange = { v -> vm.updateSettings { it.copy(waveNovelty = v) } },
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                colors = accentSliderColors(),
            )
            Text("Новое", fontSize = 14.sp, color = Gray)
        }

        Spacer(Modifier.height(20.dp))

        if (cards.isEmpty()) {
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Здесь появятся подборки из твоей музыки.", color = Gray)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton("Добавить файлы", onGoLibrary, icon = Icons.Filled.FolderOpen)
                    GhostButton("Найти музыку", onGoSearch, icon = Icons.Filled.Search)
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(cards, key = { it.id }) { card ->
                    HomeCardView(card, Modifier.animateItem())
                }
            }
        }

        if (recent.isNotEmpty()) {
            Spacer(Modifier.height(28.dp))
            Text(
                "Недавно",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(Modifier.height(10.dp))
            Column(
                Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                recent.take(5).forEachIndexed { index, track ->
                    TrackRow(
                        track = track,
                        isFavorite = track.id in library.favorites,
                        isCurrent = track.id == ui.mediaId,
                        onClick = { vm.playTracks(recent, index, "Недавно играло") },
                        onMore = { vm.playNext(track) },
                    )
                }
            }
        }
        Spacer(Modifier.height(inset))
    }
}

@Composable
private fun HomeCardView(card: HomeCard, modifier: Modifier = Modifier) {
    val style = LocalStyle.current
    Column(
        modifier
            .width(280.dp)
            .bounceClick(card.onClick),
    ) {
        HalftoneCover(
            artPath = card.cover?.artPath,
            artUrl = card.cover?.artUrl,
            modifier = Modifier
                .size(280.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF0F0F10)),
            cols = 34,
            fallback = style.accent,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            card.title,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            card.subtitle,
            color = Gray,
            fontSize = 17.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
