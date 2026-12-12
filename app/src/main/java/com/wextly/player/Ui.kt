package com.wextly.player

import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import kotlinx.coroutines.delay

private val Gray = Color(0xFF8E8E98)

/** Крупные «плотные» заголовки. */
private val AppTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black,
        fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-0.8).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black,
        fontSize = 32.sp, lineHeight = 36.sp, letterSpacing = (-0.6).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black,
        fontSize = 25.sp, lineHeight = 29.sp, letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.ExtraBold,
        fontSize = 22.sp, lineHeight = 26.sp, letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold,
        fontSize = 17.sp, lineHeight = 21.sp,
    ),
)

@Composable
fun WextlyApp(vm: PlayerViewModel, updates: UpdateViewModel) {
    val settings by vm.settings.collectAsState()
    val ui by vm.ui.collectAsState()
    val library by vm.library.collectAsState()
    val updateState by updates.state.collectAsState()
    val context = LocalContext.current

    // Цвет интерфейса: с обложки играющего трека или выбранный в настройках. Меняется плавно.
    val chosenAccent = Color(settings.accent)
    val coverColor = rememberCoverColor(ui.artPath, ui.artUrl, chosenAccent)
    val accentTarget = if (settings.dynamicAccent && ui.hasMedia) coverColor else chosenAccent
    val accent by animateColorAsState(accentTarget, tween(600), label = "accent")
    val base by animateColorAsState(Color(settings.bgColor), tween(300), label = "base")
    val textColor by animateColorAsState(Color(settings.textColor), tween(300), label = "text")
    val style = Style(
        accent, settings.panelOpacity, settings.buttonOpacity, settings.cornerDp.dp, textColor,
    )
    val hasUpdate = updateState is UpdateState.Available || updateState is UpdateState.ReadyToInstall

    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomInset = (if (ui.hasMedia) 208.dp else 124.dp) + navInset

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
    var showPlayer by remember { mutableStateOf(false) }
    var openList by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(ui.hasMedia) {
        if (!ui.hasMedia) showPlayer = false
    }
    BackHandler(enabled = showPlayer || tab != 0) {
        if (showPlayer) showPlayer = false else tab = 0
    }

    val mediaId = ui.mediaId
    val isFavorite = mediaId != null && mediaId in library.favorites

    CompositionLocalProvider(
        LocalStyle provides style,
        LocalBottomInset provides bottomInset,
        LocalContentColor provides textColor,
    ) {
        MaterialTheme(
            colorScheme = darkColorScheme(
                primary = accent,
                background = base,
                surface = Color(0xFF17171F),
                onBackground = textColor,
                onSurface = textColor,
            ),
            typography = AppTypography,
        ) {
            Box(Modifier.fillMaxSize()) {
                AppBackground(settings, base, accent, gifLoader)

                // ---------- экраны с плавной сменой ----------
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = {
                            val forward = targetState > initialState
                            (fadeIn(tween(300)) +
                                slideInHorizontally(tween(340)) { if (forward) it / 8 else -it / 8 }) togetherWith
                                (fadeOut(tween(180)) +
                                    slideOutHorizontally(tween(340)) { if (forward) -it / 8 else it / 8 })
                        },
                        label = "tabs",
                    ) { t ->
                        when (t) {
                            0 -> HomeScreen(
                                vm = vm,
                                onOpenList = { id ->
                                    openList = id
                                    tab = 1
                                },
                                onGoLibrary = { tab = 1 },
                                onGoSearch = { tab = 2 },
                            )
                            1 -> LibraryScreen(
                                vm = vm,
                                openList = openList,
                                onOpenList = { openList = it },
                                onPlayed = {},
                            )
                            2 -> SearchScreen(vm, onPlayed = {})
                            else -> SettingsScreen(vm, updates)
                        }
                    }
                }

                // ---------- плавающие плашки ----------
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AnimatedVisibility(
                        visible = ui.hasMedia && !showPlayer,
                        enter = slideInVertically(tween(340)) { it / 2 } + fadeIn(tween(300)),
                        exit = slideOutVertically(tween(260)) { it / 2 } + fadeOut(tween(200)),
                    ) {
                        MiniPill(
                            vm = vm,
                            ui = ui,
                            isFavorite = isFavorite,
                            accent = accent,
                            onOpen = { showPlayer = true },
                        )
                    }
                    NavPill(tab = tab, hasUpdate = hasUpdate) { tab = it }
                }

                // ---------- большой плеер выезжает снизу ----------
                AnimatedVisibility(
                    visible = showPlayer,
                    enter = slideInVertically(tween(440, easing = FastOutSlowInEasing)) { it } +
                        fadeIn(tween(300)),
                    exit = slideOutVertically(tween(380, easing = FastOutSlowInEasing)) { it } +
                        fadeOut(tween(260)),
                ) {
                    Box(Modifier.fillMaxSize()) {
                        AppBackground(settings, base, accent, gifLoader, strength = 1.6f)
                        PlayerScreen(vm) { showPlayer = false }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppBackground(
    settings: AppSettings,
    base: Color,
    accent: Color,
    gifLoader: ImageLoader,
    strength: Float = 1f,
) {
    val bgUri = settings.bgImageUri
    if (settings.bgType == "image" && bgUri != null) {
        Box(Modifier.fillMaxSize()) {
            AsyncImage(
                model = bgUri,
                contentDescription = null,
                imageLoader = gifLoader,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)))
            AuroraBackground(base, accent, Modifier.fillMaxSize(), strength * 0.6f, solid = false)
        }
    } else {
        AuroraBackground(base, accent, Modifier.fillMaxSize(), strength)
    }
}

/** Нижнее меню-«таблетка»: подсветка плавно «переезжает» к выбранному значку. */
@Composable
private fun NavPill(tab: Int, hasUpdate: Boolean, onSelect: (Int) -> Unit) {
    val style = LocalStyle.current
    val items = listOf(
        Icons.Filled.Home to "Главная",
        Icons.Filled.LibraryMusic to "Библиотека",
        Icons.Filled.Search to "Поиск",
        Icons.Filled.Settings to "Настройки",
    )
    val index by animateFloatAsState(
        tab.toFloat(),
        spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "navIndex",
    )
    val shape = RoundedCornerShape(34.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(shape)
            .background(Color(0xFF13131A).copy(alpha = 0.94f))
            .border(1.dp, Color.White.copy(alpha = 0.07f), shape)
            .drawBehind {
                val pad = 6.dp.toPx()
                val cell = (size.width - 2 * pad) / items.size
                drawRoundRect(
                    color = style.accent.copy(alpha = 0.24f),
                    topLeft = Offset(pad + index * cell, pad),
                    size = Size(cell, size.height - 2 * pad),
                    cornerRadius = CornerRadius(size.height / 2),
                )
            }
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { i, (icon, label) ->
            NavItem(
                icon, label,
                selected = tab == i,
                badge = hasUpdate && i == 3,
                modifier = Modifier.weight(1f),
            ) { onSelect(i) }
        }
    }
}

@Composable
private fun NavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    badge: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val tint by animateColorAsState(
        if (selected) LocalStyle.current.text else Gray,
        tween(250),
        label = "navTint",
    )
    val scale by animateFloatAsState(
        if (selected) 1.1f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "navScale",
    )
    Column(
        modifier
            .height(56.dp)
            .bounceClick(onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box {
            Icon(
                icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier
                    .size(26.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
            )
            if (badge) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFF5D7A))
                )
            }
        }
        Text(label, color = tint, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Мини-плеер: цвет подстроен под обложку, внизу тонкая полоска прогресса. */
@Composable
private fun MiniPill(
    vm: PlayerViewModel,
    ui: PlayerUi,
    isFavorite: Boolean,
    accent: Color,
    onOpen: () -> Unit,
) {
    var position by remember { mutableLongStateOf(0L) }
    LaunchedEffect(ui.isPlaying, ui.mediaId) {
        position = vm.position()
        while (ui.isPlaying) {
            delay(500)
            position = vm.position()
        }
    }
    val target = if (ui.durationMs > 0) (position.toFloat() / ui.durationMs).coerceIn(0f, 1f) else 0f
    val progress by animateFloatAsState(target, tween(450), label = "miniProgress")
    val shape = RoundedCornerShape(32.dp)
    val text = LocalStyle.current.text

    Box(
        Modifier
            .fillMaxWidth()
            .height(72.dp)
            .clip(shape)
            .background(lerp(Color(0xFF16161D), accent, 0.30f))
            .border(1.dp, Color.White.copy(alpha = 0.09f), shape)
            .bounceClick(onOpen),
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrackArt(ui.artPath, ui.artUrl, Modifier.size(54.dp), 24.dp, 24.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    ui.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    ui.artist,
                    fontSize = 13.sp,
                    color = text.copy(alpha = 0.65f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = { ui.mediaId?.let { vm.toggleFavorite(it) } }) {
                Icon(
                    if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = "Избранное",
                    tint = if (isFavorite) Color(0xFFFF5D7A) else text,
                )
            }
            IconButton(onClick = { vm.togglePlay() }) {
                Icon(
                    if (ui.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (ui.isPlaying) "Пауза" else "Играть",
                    tint = text,
                    modifier = Modifier.size(30.dp),
                )
            }
            IconButton(onClick = { vm.next() }) {
                Icon(Icons.Filled.SkipNext, contentDescription = "Далее", tint = text)
            }
        }
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(progress)
                .height(3.dp)
                .background(accent)
        )
    }
}
