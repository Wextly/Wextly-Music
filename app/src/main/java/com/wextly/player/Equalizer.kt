package com.wextly.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

val VIZ_STYLES = listOf(
    "bars" to "Полосы",
    "mirror" to "Зеркало",
    "capsules" to "Капсулы",
    "wave" to "Волна",
    "dots" to "Точки",
)

private class VizSpec(
    val count: Int,
    val width: Dp,
    val gap: Dp,
    val radius: Dp,
    val alignEnd: Boolean,
)

private val SPECS = mapOf(
    "bars" to VizSpec(28, 5.dp, 4.dp, 3.dp, true),
    "mirror" to VizSpec(28, 5.dp, 4.dp, 3.dp, false),
    "capsules" to VizSpec(9, 20.dp, 8.dp, 10.dp, true),
    "wave" to VizSpec(40, 3.dp, 3.dp, 2.dp, false),
    "dots" to VizSpec(28, 6.dp, 4.dp, 3.dp, false),
)

private fun idleValue(style: String): Float = if (style == "dots") -1f else 5f

private fun nextValue(style: String, index: Int, t: Float): Float = when (style) {
    "wave" -> 6f + 34f * abs(sin(t * 3f + index * 0.45f)) * (0.6f + 0.4f * Random.nextFloat())
    "dots" -> Random.nextFloat() * 2f - 1f
    "capsules" -> 14f + Random.nextFloat() * 30f
    else -> 6f + Random.nextFloat() * 36f
}

/** Декоративный эквалайзер: это анимация под музыку, а не настоящий спектр звука. */
@Composable
fun EqualizerView(
    playing: Boolean,
    style: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val spec = SPECS[style] ?: SPECS.getValue("bars")
    val areaHeight = 48.dp
    val values = remember(style) {
        mutableStateListOf<Float>().apply { repeat(spec.count) { add(idleValue(style)) } }
    }

    LaunchedEffect(playing, style) {
        val start = System.nanoTime()
        while (true) {
            val t = (System.nanoTime() - start) / 1_000_000_000f
            for (i in 0 until spec.count) {
                values[i] = if (playing) nextValue(style, i, t) else idleValue(style)
            }
            delay(if (playing) 170L else 600L)
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(areaHeight),
        horizontalArrangement = Arrangement.spacedBy(spec.gap, Alignment.CenterHorizontally),
        verticalAlignment = if (spec.alignEnd) Alignment.Bottom else Alignment.CenterVertically,
    ) {
        for (i in 0 until spec.count) {
            val v by animateFloatAsState(
                targetValue = values[i],
                animationSpec = tween(160),
                label = "viz",
            )
            if (style == "dots") {
                Box(Modifier.width(spec.width).height(areaHeight)) {
                    val y = (areaHeight - spec.width) * (1f - (v + 1f) / 2f)
                    Box(
                        Modifier
                            .offset(y = y)
                            .size(spec.width)
                            .clip(CircleShape)
                            .background(color)
                    )
                }
            } else {
                Box(
                    Modifier
                        .width(spec.width)
                        .height(v.dp)
                        .clip(RoundedCornerShape(spec.radius))
                        .background(color)
                )
            }
        }
    }
}
