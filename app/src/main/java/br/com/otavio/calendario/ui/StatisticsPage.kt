package br.com.otavio.calendario.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import br.com.otavio.calendario.domain.*
import java.text.NumberFormat
import java.time.format.DateTimeFormatter

private val units = listOf("Semana", "Mês", "Ano")
private val periods = listOf("Semanas", "Meses", "Anos")

@Composable
fun StatisticsPage(model: CalendarModel) {
    val scheme = MaterialTheme.colorScheme
    val stats = remember(model.history, model.today) { Statistics(model.history, model.today) }
    val words = model.words
    val first = stats.first
    val muted = scheme.onSurfaceVariant
    Spacer(Modifier.height(22.dp))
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
    Label("As médias incluem períodos parciais. Como funciona?", size = 13, color = muted,
        modifier = Modifier.clickable { details = !details }.padding(vertical = 12.dp))
    if (details) {
        val lengths = Period.entries.joinToString(" · ") { "${periods[it.ordinal]} ${stats.periods(it)}" }
        Label("Desde ${first.longDate()}, dividimos o total por todas as semanas, meses ou anos do calendário, " +
            "inclusive os incompletos e os sem registros. A semana começa no domingo.\n$lengths", size = 13, color = muted)
    }
    val unit = model.period
    val plural = words.plural.replaceFirstChar { it.titlecase(pt) }
    Panel("Evolução ${if (words.vulgar) "das" else "dos"} ${words.plural}") {
        Row(Modifier.fillMaxWidth().background(scheme.background, CircleShape).padding(3.dp)) {
            Period.entries.forEach { item ->
                val selected = unit == item
                Box(Modifier.weight(1f).clip(CircleShape)
                    .background(if (selected) scheme.blush else scheme.background)
                    .selectable(selected) { model.period = item }.height(38.dp), Alignment.Center) {
                    Label(periods[item.ordinal], size = 13, weight = if (selected) 600 else 400, color = if (selected) scheme.primary else muted)
                }
            }
        }
        Trend(stats, unit, words)
    }
    Panel("$plural por dia da semana") {
        val peak = stats.weekdays.max()
        stats.weekdays.forEachIndexed { index, count ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Label(weekdays[index], size = 13, modifier = Modifier.width(34.dp))
                Box(Modifier.weight(1f).height(9.dp).background(scheme.background, CircleShape)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(count.toFloat() / peak).background(scheme.primary, CircleShape))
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
    Label(comparison, size = 13, color = muted)
    Row(Modifier.fillMaxWidth().height(156.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        bars.forEach { bar ->
            val last = bar == bars.last()
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom) {
                Label(bar.count.toString(), size = 13, weight = 600)
                Box(Modifier.fillMaxWidth(.68f).height(105.dp * (bar.count.toFloat() / peak))
                    .background(if (last) scheme.primary else lerp(scheme.surface, scheme.primary, .48f),
                        RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp)))
                Label(label(bar, "\n"), size = 11, weight = if (last) 600 else 400, color = if (last) scheme.primary else muted)
            }
        }
    }
    Label("${units[unit.ordinal]} atual em andamento · última barra parcial.", size = 13, color = muted)
}
