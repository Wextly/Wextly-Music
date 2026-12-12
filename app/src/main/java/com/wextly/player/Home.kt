package com.wextly.player

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar

private val Gray = Color(0xFF9A9AA5)

/** Карточка в карусели. */
private class HomeCard(
    val id: String,
    val title: String,
    val subtitle: String,
    val cover: Track?,
    val onClick: () -> Unit,
)

/** Плитка быстрого доступа (две в ряд). */
private class QuickItem(
    val id: String,
    val title: String,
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

/** «Для вас»: недавнее, избранное и частое, а если этого мало, то и остальные треки. */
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

    val mix = remember(library) { buildMix(library) }
    val recent = remember(library) { library.tracksFor(LIST_RECENT) }
    val lastTrack = remember(library) {
        library.last.maxByOrNull { it.value }?.key?.let { id -> library.tracks.firstOrNull { it.id == id } }
    }

    val quick = remember(library) {
        val list = mutableListOf<QuickItem>()
        listOf(LIST_FAV, LIST_RECENT, LIST_TOP, LIST_ALL).forEach { id ->
            val tracks = library.tracksFor(id)
            list.add(QuickItem(id, library.listName(id), firstWithArt(tracks)) { onOpenList(id) })
        }
        library.playlists.take(4).forEach { playlist ->
            val tracks = library.tracksFor(playlist.id)
            list.add(QuickItem(playlist.id, playlist.name, firstWithArt(tracks)) { onOpenList(playlist.id) })
        }
        list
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

    val moodLabel = WAVE_MOODS.firstOrNull { it.first == settings.waveMood }?.second ?: "Любое"

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        // ---------- заголовок ----------
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
            Text(greeting(), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Gray)
            Text("Что послушаем?", style = MaterialTheme.typography.headlineLarge)
        }

        Spacer(Modifier.height(18.dp))
        WaveCard(
            active = waveOn,
            playing = ui.isPlaying,
            moodLabel = moodLabel,
            onClick = { if (waveOn && ui.hasMedia) vm.togglePlay() else vm.startWave() },
        )

        // ---------- настроение и «знакомое / новое» ----------
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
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
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Знакомое", fontSize = 13.sp, color = Gray)
            Slider(
                value = settings.waveNovelty,
                onValueChange = { v -> vm.updateSettings { it.copy(waveNovelty = v) } },
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                colors = accentSliderColors(),
            )
            Text("Новое", fontSize = 13.sp, color = Gray)
        }

        if (cards.isEmpty()) {
            Spacer(Modifier.height(10.dp))
            Column(
                Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Здесь появятся подборки из твоей музыки.", color = Gray)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton("Добавить файлы", onGoLibrary, icon = Icons.Filled.FolderOpen)
                    GhostButton("Найти музыку", onGoSearch, icon = Icons.Filled.Search)
                }
            }
        } else {
            // ---------- быстрый доступ ----------
            Spacer(Modifier.height(18.dp))
            quick.chunked(2).forEach { pair ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pair.forEach { item -> QuickTile(item, Modifier.weight(1f)) }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
            }

            // ---------- подборки ----------
            Spacer(Modifier.height(10.dp))
            Text(
                "Подборки",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(Modifier.height(12.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(cards, key = { it.id }) { card ->
                    HomeCardView(card, Modifier.animateItem())
                }
            }
        }

        if (recent.isNotEmpty()) {
            Spacer(Modifier.height(26.dp))
            Text(
                "Недавно",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(Modifier.height(12.dp))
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

/** Большая карточка «Моя волна»: градиент цвета акцента и живые волны. */
@Composable
private fun WaveCard(active: Boolean, playing: Boolean, moodLabel: String, onClick: () -> Unit) {
    val accent = LocalStyle.current.accent
    val second = shiftHue(accent, 50f)
    // На светлом градиенте текст делаем тёмным, чтобы он читался
    val content = if (accent.luminance() > 0.55f) Color.Black else Color.White
    Box(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .height(196.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(Brush.linearGradient(listOf(accent, second)))
            .bounceClick(onClick),
    ) {
        WaveLines(Modifier.fillMaxSize(), color = content, active = active && playing)
        Column(
            Modifier
                .align(Alignment.TopStart)
                .padding(22.dp),
        ) {
            Text(
                "МОЯ ВОЛНА",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = content.copy(alpha = 0.75f),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (active) "Играет" else "Запустить",
                style = MaterialTheme.typography.headlineMedium,
                color = content,
            )
            Text(moodLabel, fontSize = 16.sp, color = content.copy(alpha = 0.85f))
        }
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp)
                .size(64.dp)
                .clip(CircleShape)
                .background(content),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (active && playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = if (content == Color.White) Color.Black else Color.White,
                modifier = Modifier.size(34.dp),
            )
        }
    }
}

@Composable
private fun QuickTile(item: QuickItem, modifier: Modifier = Modifier) {
    val style = LocalStyle.current
    Row(
        modifier
            .height(62.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF16161D).copy(alpha = style.panelAlpha))
            .bounceClick(item.onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TrackArt(
            artPath = item.cover?.artPath,
            artUrl = item.cover?.artUrl,
            modifier = Modifier.size(62.dp),
            corner = 20.dp,
            iconSize = 24.dp,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            item.title,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
        )
    }
}

@Composable
private fun HomeCardView(card: HomeCard, modifier: Modifier = Modifier) {
    Column(
        modifier
            .width(168.dp)
            .bounceClick(card.onClick),
    ) {
        TrackArt(
            artPath = card.cover?.artPath,
            artUrl = card.cover?.artUrl,
            modifier = Modifier.size(168.dp),
            corner = 26.dp,
            iconSize = 54.dp,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            card.title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            card.subtitle,
            color = Gray,
            fontSize = 14.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
