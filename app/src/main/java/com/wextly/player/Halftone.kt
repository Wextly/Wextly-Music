package com.wextly.player

import android.graphics.Bitmap
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.pow
import kotlin.math.sqrt

/** Пульсирующее сердце из точек (растровая графика, как на главном экране образца). */
@Composable
fun HalftoneHeart(modifier: Modifier = Modifier, color: Color = Color.White) {
    val transition = rememberInfiniteTransition(label = "heart")
    val pulse by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )
    Canvas(modifier) {
        val cols = 44
        val cell = size.width / cols
        val rows = (size.height / cell).toInt()
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val x = (c + 0.5f) / cols * 2f - 1f
                val y = 1f - (r + 0.5f) / rows * 2f
                // Формула сердца: (x² + y² - 1)³ - x²·y³ <= 0 означает «внутри»
                val hx = x * 1.3f
                val hy = (y + 0.1f) * 1.3f
                val v = (hx * hx + hy * hy - 1f).pow(3) - hx * hx * hy * hy * hy
                if (v <= 0f) {
                    val depth = (-v).coerceIn(0f, 0.5f) / 0.5f
                    val side = 1f - (x + 1f) / 2f * 0.55f // слева точки крупнее
                    val radius = cell * 0.5f * (0.22f + 0.78f * depth) * side * pulse
                    drawCircle(
                        color = color,
                        radius = radius,
                        center = Offset((c + 0.5f) * cell, (r + 0.5f) * cell),
                    )
                }
            }
        }
    }
}

private fun sampleColors(bitmap: Bitmap, cols: Int): IntArray {
    val scaled = Bitmap.createScaledBitmap(bitmap, cols, cols, true)
    val pixels = IntArray(cols * cols)
    scaled.getPixels(pixels, 0, cols, 0, 0, cols, cols)
    return pixels
}

/** Обложка, нарисованная цветными точками: чем светлее место, тем крупнее точка. */
@Composable
fun HalftoneCover(
    artPath: String?,
    artUrl: String?,
    modifier: Modifier = Modifier,
    cols: Int = 30,
    fallback: Color = Color.White,
) {
    val context = LocalContext.current
    val model: Any? = if (artPath != null) File(artPath) else artUrl
    var pixels by remember(model, cols) { mutableStateOf<IntArray?>(null) }

    LaunchedEffect(model, cols) {
        pixels = null
        if (model != null) {
            val request = ImageRequest.Builder(context)
                .data(model)
                .size(160)
                .allowHardware(false)
                .build()
            val result = context.imageLoader.execute(request)
            val bitmap = (result as? SuccessResult)?.drawable?.toBitmap()
            if (bitmap != null) {
                pixels = withContext(Dispatchers.Default) { sampleColors(bitmap, cols) }
            }
        }
    }

    Canvas(modifier) {
        val data = pixels
        val cell = size.width / cols
        val rows = (size.height / cell).toInt()
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val center = Offset((c + 0.5f) * cell, (r + 0.5f) * cell)
                if (data != null && r < cols) {
                    val p = data[r * cols + c]
                    val red = (p shr 16) and 0xFF
                    val green = (p shr 8) and 0xFF
                    val blue = p and 0xFF
                    val luminance = (0.299f * red + 0.587f * green + 0.114f * blue) / 255f
                    val radius = cell * 0.5f * (0.12f + 0.88f * luminance)
                    drawCircle(Color(red, green, blue), radius, center)
                } else {
                    // Пока обложка грузится или её нет: мягкое пятно из точек
                    val dx = (c - cols / 2f) / (cols / 2f)
                    val dy = (r - rows / 2f) / (rows / 2f)
                    val d = sqrt(dx * dx + dy * dy)
                    val radius = cell * 0.5f * (1f - d * 0.85f).coerceAtLeast(0.08f)
                    drawCircle(fallback.copy(alpha = 0.55f), radius, center)
                }
            }
        }
    }
}
