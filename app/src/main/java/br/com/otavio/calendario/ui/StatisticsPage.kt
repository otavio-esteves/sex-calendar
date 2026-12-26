package br.com.otavio.calendario.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.geometry.*
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.unit.dp
import br.com.otavio.calendario.domain.*
import java.text.NumberFormat
import java.time.format.DateTimeFormatter

private val units = listOf("Semana", "Mês", "Ano")
private val periods = listOf("Semanas", "Meses", "Anos")

@Composable
fun StatisticsPage(model: CalendarModel) {
    val scheme = MaterialTheme.colorScheme
    val history = model.history
    val today = model.today
    val computed by produceState<Statistics?>(null, history, today) {
        value = withContext(Dispatchers.Default) { Statistics(history, today) }
    }
    val stats = computed ?: return
    val words = model.words
    val first = stats.first
    val muted = scheme.onSurfaceVariant
    Spacer(Modifier.height(18.dp))
    Label(if (first == null) "Estatísticas" else "Média de ${words.plural}", size = 26, weight = 600, spacing = -.04f)
    if (first == null) {
        Label(words.empty, color = muted, modifier = Modifier.padding(top = 32.dp))
        return
    }
    val days = if (stats.days == 1L) "dia" else "dias"
    Label("${words.count(stats.total)} em ${stats.days} $days de histórico", size = 13, color = muted,
        modifier = Modifier.padding(top = 6.dp, bottom = 16.dp))
    val format = remember { NumberFormat.getNumberInstance(pt).apply { maximumFractionDigits = 2 } }
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Period.entries.forEach { unit ->
            Surface(Modifier.weight(1f), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, scheme.outline)) {
                Column(Modifier.padding(vertical = 13.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Label("Por ${units[unit.ordinal].lowercase(pt)}", size = 12, color = muted)
                    Label(format.format(stats.total.toDouble() / stats.periods(unit)), size = 25, weight = 600, spacing = -.04f)
                }
            }
        }
    }
    var details by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .clickable { details = !details }, verticalAlignment = Alignment.CenterVertically) {
        Label("Como calculamos as médias?", size = 13, weight = 500, color = muted)
        val rotation by animateFloatAsState(if (details) 180f else 0f, tween(180), label = "Detalhes")
        Icon(androidx.compose.material.icons.Icons.Default.KeyboardArrowDown, null,
            Modifier.size(20.dp).graphicsLayer { rotationZ = rotation }, muted)
    }
    AnimatedVisibility(details) {
        val lengths = Period.entries.joinToString(" · ") { "${periods[it.ordinal]} ${stats.periods(it)}" }
        Label("Desde ${first.longDate()}, dividimos o total por todas as semanas, meses ou anos do calendário, " +
            "inclusive os incompletos e os sem registros. A semana começa no domingo.\n$lengths", size = 13, color = muted)
    }
    val unit = model.period
    val plural = words.plural.replaceFirstChar { it.titlecase(pt) }
    Panel("Evolução ${if (words.vulgar) "das" else "dos"} ${words.plural}") {
        Row(Modifier.fillMaxWidth().selectableGroup().background(scheme.background, CircleShape).padding(3.dp)) {
            Period.entries.forEach { item ->
                val selected = unit == item
                val fill by animateColorAsState(if (selected) scheme.blush else scheme.background,
                    tween(180), label = "Período")
                Box(Modifier.weight(1f).clip(CircleShape).background(fill)
                    .selectable(selected, role = Role.Tab) { model.period = item }.heightIn(min = 42.dp),
                    Alignment.Center) {
                    Label(periods[item.ordinal], size = 13, weight = if (selected) 600 else 400, color = if (selected) scheme.primary else muted)
                }
            }
        }
        Trend(stats, unit, words)
    }
    Panel("$plural por dia da semana") {
        val weekdaysData = remember(stats) { stats.weekdays }
        val peak = weekdaysData.max()
        val growth = chartProgress(stats)
        weekdaysData.forEachIndexed { index, count ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Label(weekdays[index], size = 13, modifier = Modifier.width(34.dp))
                Canvas(Modifier.weight(1f).height(10.dp)) {
                    val radius = CornerRadius(size.height / 2)
                    drawRoundRect(scheme.background, cornerRadius = radius)
                    val width = size.width * count / peak * growth.value
                    if (width > 0f) drawRoundRect(scheme.primary, size = Size(width, size.height),
                        cornerRadius = radius)
                }
                Label(count.toString(), size = 13, weight = 600, modifier = Modifier.width(36.dp).wrapContentWidth(Alignment.End))
            }
        }
    }
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun Panel(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.padding(top = 18.dp).fillMaxWidth(), shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 17.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Label(title, size = 18, weight = 600, spacing = -.025f)
            content()
        }
    }
}

@Composable
private fun Trend(stats: Statistics, unit: Period, words: Words) {
    val bars = remember(stats, unit) { stats.trend(unit) }
    val scheme = MaterialTheme.colorScheme
    val muted = scheme.onSurfaceVariant
    val peak = bars.maxOf { it.count }.coerceAtLeast(1)
    val year = unit != Period.Year && bars.first().start.year != bars.last().start.year
    fun label(bar: Bar, separator: String): String {
        val base = when (unit) {
            Period.Week -> bar.start.format(DateTimeFormatter.ofPattern("dd/MM"))
            Period.Month -> bar.start.format(DateTimeFormatter.ofPattern("MMMM", pt)).take(3)
            Period.Year -> bar.start.year.toString()
        }
        return if (year) "$base$separator${bar.start.year}" else base
    }
    val comparison = if (!stats.canCompare(unit)) {
        "A comparação aparece após dois períodos completos."
    } else {
        val a = bars[bars.size - 3]
        val b = bars[bars.size - 2]
        val delta = b.count - a.count
        val change = when {
            delta == 0 -> "Sem mudança"
            delta > 0 -> "↑ ${words.count(delta)} a mais"
            else -> "↓ ${words.count(-delta)} a menos"
        }
        "$change entre ${label(a, " ")} e ${label(b, " ")} · ${a.count} → ${b.count}"
    }
    var selectedBar by remember(stats, unit) { mutableStateOf<Bar?>(null) }
    val detail = selectedBar?.let { bar ->
        val period = label(bar, " ")
        val partial = if (bar == bars.last()) " · Em andamento" else ""
        "$period · ${words.count(bar.count)}$partial"
    }
    Box(Modifier.fillMaxWidth().heightIn(min = 36.dp), contentAlignment = Alignment.CenterStart) {
        Label(detail ?: comparison, size = 13, weight = if (detail == null) 400 else 600,
            color = if (detail == null) muted else scheme.primary,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
    val growth = chartProgress(bars)
    val axisHeight = if (year) 37.dp else 23.dp
    val past = lerp(scheme.surface, scheme.primary, .5f)
    val textScale = LocalDensity.current.fontScale
    val chartHeight = if (textScale > 1.2f) 156.dp else 132.dp
    Box(Modifier.fillMaxWidth().height(chartHeight + axisHeight)) {
        Canvas(Modifier.fillMaxWidth().height(chartHeight)) {
            val baseline = size.height
            val available = baseline - 24.dp.toPx()
            for (i in 0..2) {
                val y = baseline - i * available / 2
                drawLine(scheme.outline, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
        }
        Row(Modifier.fillMaxSize()) {
            bars.forEachIndexed { index, bar ->
                val last = index == bars.lastIndex
                val active = selectedBar == bar
                val fraction = bar.count.toFloat() / peak
                val accent = if (last || active) scheme.primary else past
                val caption = label(bar, "\n")
                val description = "${label(bar, " ")} · ${words.count(bar.count)}" +
                    if (last) " · Em andamento" else ""
                Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp))
                    .selectable(active) { selectedBar = if (active) null else bar }
                    .clearAndSetSemantics {
                        contentDescription = description
                        this.selected = active
                        onClick {
                            selectedBar = if (active) null else bar
                            true
                        }
                    }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        Canvas(Modifier.fillMaxSize()) {
                            val top = 24.dp.toPx()
                            val height = (size.height - top) * fraction * growth.value
                            val width = (size.width * .61f).coerceAtMost(42.dp.toPx())
                            val left = (size.width - width) / 2
                            if (height > 0f) {
                                val radius = minOf(7.dp.toPx(), height / 2)
                                clipRect {
                                    drawRoundRect(accent, Offset(left, size.height - height),
                                        Size(width, height + radius), CornerRadius(radius))
                                }
                            }
                        }
                        Label(bar.count.toString(), size = 13, weight = 600,
                            color = if (active) scheme.primary else scheme.onSurface,
                            modifier = Modifier.align(Alignment.BottomCenter).offset {
                                val amount = (chartHeight - 24.dp).toPx() * fraction * growth.value
                                androidx.compose.ui.unit.IntOffset(0, -(amount + 3.dp.toPx()).toInt())
                            })
                    }
                    Box(Modifier.height(axisHeight), contentAlignment = Alignment.Center) {
                        Label(caption, size = 11, weight = if (last || active) 700 else 500,
                            color = if (last || active) scheme.primary else muted)
                    }
                }
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Box(Modifier.size(8.dp).background(scheme.primary, CircleShape))
        Label("${units[unit.ordinal]} atual em andamento", size = 12, color = muted)
    }
}

@Composable
private fun chartProgress(key: Any): State<Float> {
    val animation = remember(key) { Animatable(0f) }
    LaunchedEffect(animation) {
        animation.animateTo(1f, tween(430, easing = FastOutSlowInEasing))
    }
    return animation.asState()
}
