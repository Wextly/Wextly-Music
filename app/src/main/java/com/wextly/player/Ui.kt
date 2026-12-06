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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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

private val Gray = Color(0xFF8E8E93)

/** Крупные «плотные» заголовки, как в образце. */
private val AppTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black,
        fontSize = 38.sp, lineHeight = 41.sp, letterSpacing = (-0.8).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black,
        fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = (-0.6).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black,
        fontSize = 26.sp, lineHeight = 30.sp, letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.ExtraBold,
        fontSize = 24.sp, lineHeight = 28.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold,
        fontSize = 18.sp, lineHeight = 22.sp,
    ),
)

@Composable
fun WextlyApp(vm: PlayerViewModel, updates: UpdateViewModel) {
    val settings by vm.settings.collectAsState()
    val ui by vm.ui.collectAsState()
    val library by vm.library.collectAsState()
    val updateState by updates.state.collectAsState()
    val context = LocalContext.current

    // Цвета меняются плавно, а не скачком
    val accent by animateColorAsState(Color(settings.accent), tween(300), label = "accent")
    val background by animateColorAsState(Color(settings.bgColor), tween(300), label = "background")
    val textColor by animateColorAsState(Color(settings.textColor), tween(300), label = "text")
    val style = Style(
        accent, settings.panelOpacity, settings.buttonOpacity, settings.cornerDp.dp, textColor,
    )
    val hasUpdate = updateState is UpdateState.Available || updateState is UpdateState.ReadyToInstall

    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomInset = (if (ui.hasMedia) 196.dp else 112.dp) + navInset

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

    // Если очередь опустела, большой плеер закрываем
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
                background = background,
                surface = Color(0xFF1C1C1E),
                onBackground = textColor,
                onSurface = textColor,
            ),
            typography = AppTypography,
        ) {
            Box(Modifier.fillMaxSize().background(background)) {
                AppBackground(settings, gifLoader)

                // ---------- экраны с плавной сменой ----------
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = {
                            val forward = targetState > initialState
                            (fadeIn(tween(280)) +
                                slideInHorizontally(tween(320)) { if (forward) it / 8 else -it / 8 }) togetherWith
                                (fadeOut(tween(180)) +
                                    slideOutHorizontally(tween(320)) { if (forward) -it / 8 else it / 8 })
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
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AnimatedVisibility(
                        visible = ui.hasMedia && !showPlayer,
                        enter = slideInVertically(tween(320)) { it / 2 } + fadeIn(tween(280)),
                        exit = slideOutVertically(tween(260)) { it / 2 } + fadeOut(tween(200)),
                    ) {
                        MiniPill(
                            ui = ui,
                            isFavorite = isFavorite,
                            onFavorite = { if (mediaId != null) vm.toggleFavorite(mediaId) },
                            onToggle = { vm.togglePlay() },
                            onOpen = { showPlayer = true },
                        )
                    }
                    NavPill(tab = tab, hasUpdate = hasUpdate) { tab = it }
                }

                // ---------- большой плеер выезжает снизу ----------
                AnimatedVisibility(
                    visible = showPlayer,
                    enter = slideInVertically(tween(420, easing = FastOutSlowInEasing)) { it } +
                        fadeIn(tween(300)),
                    exit = slideOutVertically(tween(360, easing = FastOutSlowInEasing)) { it } +
                        fadeOut(tween(260)),
                ) {
                    Box(Modifier.fillMaxSize().background(background)) {
                        AppBackground(settings, gifLoader)
                        PlayerScreen(vm) { showPlayer = false }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppBackground(settings: AppSettings, gifLoader: ImageLoader) {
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
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
        }
    }
}

/** Нижнее меню-«таблетка» с четырьмя значками. */
@Composable
private fun NavPill(tab: Int, hasUpdate: Boolean, onSelect: (Int) -> Unit) {
    val items = listOf(
        Icons.Filled.Home to "Главная",
        Icons.Filled.LibraryMusic to "Библиотека",
        Icons.Filled.Search to "Поиск",
        Icons.Filled.Settings to "Настройки",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(36.dp))
            .background(Color(0xFF1A1A1A))
            .padding(8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, (icon, label) ->
            NavItem(icon, label, selected = tab == index, badge = hasUpdate && index == 3) {
                onSelect(index)
            }
        }
    }
}

@Composable
private fun NavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    badge: Boolean,
    onClick: () -> Unit,
) {
    val fill by animateColorAsState(
        if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent,
        tween(250),
        label = "navFill",
    )
    val tint by animateColorAsState(if (selected) LocalStyle.current.text else Gray, tween(250), label = "navTint")
    val scale by animateFloatAsState(
        if (selected) 1.08f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "navScale",
    )
    Box(
        Modifier
            .size(width = 72.dp, height = 56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(28.dp))
            .background(fill)
            .bounceClick(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(28.dp))
        if (badge) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 12.dp, end = 16.dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFF5D7A))
            )
        }
    }
}

/** Мини-плеер над меню: обложка, название, избранное и пауза. */
@Composable
private fun MiniPill(
    ui: PlayerUi,
    isFavorite: Boolean,
    onFavorite: () -> Unit,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(76.dp)
            .clip(RoundedCornerShape(38.dp))
            .background(Color(0xFF3A3A3C))
            .bounceClick(onOpen)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TrackArt(ui.artPath, ui.artUrl, Modifier.size(56.dp), 28.dp, 24.dp)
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
                style = MaterialTheme.typography.bodyMedium,
                color = LocalStyle.current.text.copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onFavorite) {
            Icon(
                if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = "Избранное",
                tint = if (isFavorite) Color(0xFFFF5D7A) else LocalStyle.current.text,
            )
        }
        IconButton(onClick = onToggle) {
            Icon(
                if (ui.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (ui.isPlaying) "Пауза" else "Играть",
                modifier = Modifier.size(30.dp),
            )
        }
    }
}
