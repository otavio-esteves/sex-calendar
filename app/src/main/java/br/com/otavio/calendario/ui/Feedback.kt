package br.com.otavio.calendario.ui

import android.os.SystemClock
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun NoticeHost(model: CalendarModel) {
    val current = model.notice
    val accessibility = LocalAccessibilityManager.current
    val timeout = current?.let {
        accessibility?.calculateRecommendedTimeoutMillis(
            it.duration, containsIcons = true, containsText = true, containsControls = true
        ) ?: it.duration
    }
    LaunchedEffect(current, timeout) {
        if (current != null && timeout != null) {
            val elapsed = SystemClock.elapsedRealtime() - current.started
            delay((timeout - elapsed).coerceAtLeast(0))
            model.dismiss(current)
        }
    }
    AnimatedVisibility(
        visible = current != null,
        enter = fadeIn(tween(150)) + slideInVertically(tween(220)) { it / 3 },
        exit = fadeOut(tween(110)) + slideOutVertically(tween(160)) { it / 4 }
    ) {
        // Mantém o conteúdo durante a animação de saída.
        var displayed by remember { mutableStateOf(current) }
        SideEffect { if (current != null) displayed = current }
        val notice = current ?: displayed ?: return@AnimatedVisibility
        key(notice) {
            NoticeCard(notice, model, timeout ?: notice.duration)
        }
    }
}

@Composable
private fun NoticeCard(notice: Notice, model: CalendarModel, timeout: Long) {
    val scheme = MaterialTheme.colorScheme
    val icon = when (notice.kind) {
        Feedback.Saved -> Icons.Default.Check
        Feedback.Removed -> Icons.Default.Delete
        Feedback.Warning -> Icons.Default.Info
        Feedback.Error -> Icons.Default.Warning
    }
    val accent = when (notice.kind) {
        Feedback.Error, Feedback.Warning -> scheme.error
        Feedback.Removed -> scheme.onSurfaceVariant
        Feedback.Saved -> scheme.primary
    }
    val shape = RoundedCornerShape(18.dp)
    Surface(
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = shape, color = scheme.surface, shadowElevation = 6.dp,
        border = BorderStroke(1.dp, scheme.outline)
    ) {
        Column {
            Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(32.dp).background(lerp(scheme.surface, accent, .12f), CircleShape),
                    Alignment.Center) {
                    Icon(icon, null, Modifier.size(18.dp), accent)
                }
                Label(notice.message, Modifier.weight(1f).padding(horizontal = 10.dp),
                    size = 14, weight = 500)
                if (notice.undo != null) {
                    TextButton({ model.undo(notice) }, enabled = !model.busy,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                        Label("Desfazer", size = 14, weight = 700, color = scheme.primary)
                    }
                } else {
                    Symbol(Icons.Default.Close, "Dispensar aviso", { model.dismiss(notice) })
                }
            }
            if (notice.undo != null) {
                val remaining = remember { mutableFloatStateOf(1f) }
                LaunchedEffect(notice, timeout) {
                    while (remaining.floatValue > 0f) {
                        val elapsed = SystemClock.elapsedRealtime() - notice.started
                        remaining.floatValue = (1f - elapsed.toFloat() / timeout).coerceIn(0f, 1f)
                        delay(100)
                    }
                }
                Canvas(Modifier.fillMaxWidth().padding(start = 15.dp, end = 15.dp, bottom = 5.dp).height(3.dp)) {
                    val corner = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
                    drawRoundRect(scheme.outline, cornerRadius = corner)
                    drawRoundRect(accent, size = size.copy(width = size.width * remaining.floatValue),
                        cornerRadius = corner)
                }
            }
        }
    }
}

@Composable
fun StatusMessage(message: String, error: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    val accent = if (error) scheme.error else scheme.primary
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp))
        .background(lerp(scheme.surface, accent, .09f))
        .semantics { liveRegion = if (error) LiveRegionMode.Assertive else LiveRegionMode.Polite }
        .padding(12.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(if (error) Icons.Default.Info else Icons.Default.Check, null, Modifier.size(19.dp), accent)
        Label(message, Modifier.weight(1f), size = 14, weight = 500, color = accent)
    }
}

@Composable
fun PulseHeart(dp: Int, color: Color, pulse: Int) {
    val beat = remember { Animatable(1f) }
    val wave = remember { Animatable(1f) }
    var last by remember { mutableIntStateOf(pulse) }
    LaunchedEffect(pulse) {
        if (pulse == last) return@LaunchedEffect
        last = pulse
        launch {
            beat.snapTo(.78f)
            beat.animateTo(1.34f, tween(145, easing = LinearOutSlowInEasing))
            beat.animateTo(1f, spring(dampingRatio = .58f, stiffness = 620f))
        }
        wave.snapTo(0f)
        wave.animateTo(1f, tween(460, easing = LinearOutSlowInEasing))
    }
    Canvas(Modifier.size(dp.dp)) {
        val progress = wave.value
        if (progress < 1f) {
            val radius = size.width * (.5f + .7f * progress)
            drawCircle(color.copy(alpha = .48f * (1f - progress)), radius, style = Stroke(1.4.dp.toPx()))
            val dotColor = color.copy(alpha = .85f * (1f - progress))
            val dot = 1.65.dp.toPx() * (1f - progress)
            drawCircle(dotColor, dot, center + Offset(-radius, -radius * .6f))
            drawCircle(dotColor, dot, center + Offset(radius, -radius * .6f))
            drawCircle(dotColor, dot, center + Offset(0f, radius))
        }
        scale(beat.value) {
            scale(size.width / 100f, pivot = Offset.Zero) {
                drawPath(heartPath, color)
            }
        }
    }
}
