package net.iegy.mov.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/** Bars waveform; the played part is highlighted. Drawn left→right (audio time never mirrors). */
@Composable
fun Waveform(peaks: FloatArray, progress: Float, onSeek: (Float) -> Unit, modifier: Modifier = Modifier) {
    val on = MaterialTheme.colorScheme.primary
    val off = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    Canvas(
        modifier.fillMaxWidth().height(84.dp)
            .pointerInput(Unit) { detectTapGestures { onSeek((it.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) { detectHorizontalDragGestures { c, _ -> onSeek((c.position.x / size.width).coerceIn(0f, 1f)) } }
    ) {
        val n = peaks.size.coerceAtLeast(1)
        val step = size.width / n
        val bar = step * 0.62f
        for (i in 0 until n) {
            val h = (peaks.getOrElse(i) { 0f } * size.height * 0.95f).coerceAtLeast(4f)
            val x = i * step + (step - bar) / 2
            drawRoundRect(if ((i + 0.5f) / n <= progress) on else off, Offset(x, (size.height - h) / 2), Size(bar, h), CornerRadius(bar / 2))
        }
    }
}
