package com.wextly.player

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

/** Яркий цвет, который преобладает на обложке. null, если обложка серая или пустая. */
private fun vibrantColor(bitmap: Bitmap): Color? {
    val size = 24
    val scaled = Bitmap.createScaledBitmap(bitmap, size, size, true)
    val pixels = IntArray(size * size)
    scaled.getPixels(pixels, 0, size, 0, 0, size, size)
    var r = 0.0
    var g = 0.0
    var b = 0.0
    var total = 0.0
    val hsv = FloatArray(3)
    for (p in pixels) {
        android.graphics.Color.colorToHSV(p, hsv)
        val weight = (hsv[1] * hsv[2] + 0.02f).toDouble() // насыщенные и яркие места важнее
        r += ((p shr 16) and 0xFF) * weight
        g += ((p shr 8) and 0xFF) * weight
        b += (p and 0xFF) * weight
        total += weight
    }
    if (total <= 0.0) return null
    val average = android.graphics.Color.rgb((r / total).toInt(), (g / total).toInt(), (b / total).toInt())
    val out = FloatArray(3)
    android.graphics.Color.colorToHSV(average, out)
    if (out[1] < 0.12f) return null
    out[1] = out[1].coerceAtLeast(0.5f)
    out[2] = out[2].coerceIn(0.62f, 0.95f)
    return Color(android.graphics.Color.HSVToColor(out))
}

/** Цвет обложки; пока не загрузилась (или она серая), плавно держится запасной. */
@Composable
fun rememberCoverColor(artPath: String?, artUrl: String?, fallback: Color): Color {
    val context = LocalContext.current
    val model: Any? = if (artPath != null) File(artPath) else artUrl
    var color by remember(model) { mutableStateOf<Color?>(null) }

    LaunchedEffect(model) {
        color = null
        if (model != null) {
            val request = ImageRequest.Builder(context)
                .data(model)
                .size(48)
                .allowHardware(false)
                .build()
            val bitmap = (context.imageLoader.execute(request) as? SuccessResult)?.drawable?.toBitmap()
            if (bitmap != null) {
                color = withContext(Dispatchers.Default) { vibrantColor(bitmap) }
            }
        }
    }
    val animated by animateColorAsState(color ?: fallback, tween(700), label = "coverColor")
    return animated
}

fun shiftHue(color: Color, degrees: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(color.toArgb(), hsv)
    hsv[0] = (hsv[0] + degrees + 360f) % 360f
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/** Фон: тёмная основа и два мягких цветных свечения (верх слева и низ справа). */
@Composable
fun AuroraBackground(
    base: Color,
    accent: Color,
    modifier: Modifier = Modifier,
    strength: Float = 1f,
    solid: Boolean = true,
) {
    val second = shiftHue(accent, 45f)
    Box(
        modifier
            .then(if (solid) Modifier.background(base) else Modifier)
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.34f * strength), Color.Transparent),
                        center = Offset(size.width * 0.15f, 0f),
                        radius = size.width * 1.2f,
                    )
                )
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(second.copy(alpha = 0.18f * strength), Color.Transparent),
                        center = Offset(size.width * 0.95f, size.height * 0.9f),
                        radius = size.width * 1.0f,
                    )
                )
            }
    )
}

/** Мерцающая заглушка, пока грузятся данные. */
@Composable
fun ShimmerBox(modifier: Modifier = Modifier, corner: Dp = 16.dp) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val x by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing)),
        label = "shimmerX",
    )
    Box(
        modifier
            .clip(RoundedCornerShape(corner))
            .drawBehind {
                val w = size.width
                drawRect(
                    Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.05f),
                            Color.White.copy(alpha = 0.16f),
                            Color.White.copy(alpha = 0.05f),
                        ),
                        start = Offset(w * (x * 3f - 1f), 0f),
                        end = Offset(w * (x * 3f), size.height),
                    )
                )
            }
    )
}

/** Бегущие волны для карточки «Моя волна»: быстрее и выше, пока музыка играет. */
@Composable
fun WaveLines(modifier: Modifier = Modifier, color: Color, active: Boolean) {
    val transition = rememberInfiniteTransition(label = "waves")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing)),
        label = "phase",
    )
    val amplitude by animateFloatAsState(if (active) 1f else 0.4f, tween(700), label = "amplitude")
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        for (layer in 0 until 4) {
            val path = Path()
            val amp = h * (0.10f + 0.04f * layer) * amplitude
            val freq = 1.6f + layer * 0.55f
            val direction = if (layer % 2 == 0) 1f else -1f
            val baseY = h * (0.40f + layer * 0.09f)
            path.moveTo(0f, baseY)
            var x = 0f
            while (x <= w) {
                val y = baseY + amp * sin(x / w * freq * 2f * PI.toFloat() + phase * direction + layer)
                path.lineTo(x, y)
                x += 6f
            }
            drawPath(
                path = path,
                color = color.copy(alpha = 0.22f + 0.12f * layer),
                style = Stroke(width = 3.dp.toPx() + layer, cap = StrokeCap.Round),
            )
        }
    }
}

/** Полоса перемотки: толстая, с пружинящим «бегунком», который растёт при касании. */
@Composable
fun SeekBar(
    fraction: Float,
    onChange: (Float) -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val style = LocalStyle.current
    var dragging by remember { mutableStateOf(false) }
    val thumb by animateDpAsState(
        if (dragging) 22.dp else 14.dp,
        spring(dampingRatio = 0.6f, stiffness = 400f),
        label = "thumb",
    )
    val second = shiftHue(style.accent, 40f)

    Box(
        modifier
            .fillMaxWidth()
            .height(36.dp)
            .pointerInput(Unit) {
                detectTapGestures { position ->
                    onChange((position.x / size.width).coerceIn(0f, 1f))
                    onFinished()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = {
                        dragging = false
                        onFinished()
                    },
                    onDragCancel = { dragging = false },
                ) { change, _ ->
                    onChange((change.position.x / size.width).coerceIn(0f, 1f))
                    change.consume()
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val cy = size.height / 2
            val stroke = 6.dp.toPx()
            val x = (w * fraction.coerceIn(0f, 1f))
            drawLine(
                color = style.text.copy(alpha = 0.16f),
                start = Offset(0f, cy),
                end = Offset(w, cy),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            if (x > 0f) {
                drawLine(
                    brush = Brush.horizontalGradient(listOf(style.accent, second), 0f, w),
                    start = Offset(0f, cy),
                    end = Offset(x, cy),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
            drawCircle(color = style.text, radius = thumb.toPx() / 2, center = Offset(x, cy))
        }
    }
}
