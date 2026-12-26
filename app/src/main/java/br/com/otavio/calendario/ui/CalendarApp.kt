package br.com.otavio.calendario.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.core.view.WindowCompat
import br.com.otavio.calendario.domain.*
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@Composable
fun CalendarApp(model: CalendarModel, onImport: () -> Unit, onExport: () -> Unit) {
    val theme = (model.popup as? Popup.Themes)?.let {
        remember(it) { mutableStateOf(model.preferences) }
    }
    val settings = theme?.value ?: model.preferences
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !settings.dark
            isAppearanceLightNavigationBars = !settings.dark
        }
    }
    MaterialTheme(colorScheme = colors(settings)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
                if (model.session == null) {
                    Unlock(model, onImport, onExport)
                } else {
                    MainView(model)
                }
                Dialogs(model, theme, onImport, onExport)
            }
        }
    }
}

@Composable
private fun MainView(model: CalendarModel) {
    val scheme = MaterialTheme.colorScheme
    BackHandler(model.statistics) { model.statistics = false }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val height = maxHeight
        val compact = height < 740.dp
        val wide = maxWidth > 740.dp
        val page = Modifier.widthIn(max = 872.dp).fillMaxWidth().padding(horizontal = 16.dp)
        Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(page.weight(1f).verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth().padding(vertical = if (compact) 6.dp else 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Symbol(Icons.Default.Menu, "Abrir menu", { model.show(Popup.Menu) })
                    Box(Modifier.weight(1f), Alignment.Center) {
                        Label(model.words.title, size = if (wide) 28 else 22, weight = 700, spacing = -.045f)
                    }
                    if (model.protected) Symbol(Icons.Default.Lock, "Bloquear agora", model::lock)
                    else Spacer(Modifier.width(48.dp))
                }
                HorizontalDivider(color = scheme.outline)
                if (model.statistics) {
                    StatisticsPage(model)
                } else {
                    MonthPage(model, compact, wide, height)
                }
            }
            Dock(model, compact)
        }
    }
}

@Composable
private fun MonthPage(model: CalendarModel, compact: Boolean, wide: Boolean, height: androidx.compose.ui.unit.Dp) {
    val scheme = MaterialTheme.colorScheme
    val month = model.month
    val dates = remember(month) { month.grid() }
    val rows = dates.size / 7
    val cellHeight = when {
        wide -> ((height - 455.dp) / rows).coerceIn(66.dp, 106.dp)
        compact -> ((height - 331.dp) / rows).coerceIn(46.dp, 77.dp)
        else -> ((height - 425.dp) / rows).coerceIn(59.dp, 88.dp)
    }
    val title = month.format(DateTimeFormatter.ofPattern("MMMM uuuu", pt))
        .replaceFirstChar { it.titlecase(pt) }
    Row(Modifier.fillMaxWidth().padding(vertical = if (compact) 6.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Label(title, size = if (wide) 34 else 23, weight = 600, modifier = Modifier.weight(1f), spacing = -.04f)
        Symbol(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Mês anterior", { model.month = month.minusMonths(1) },
            month > YearMonth.from(earliestDate))
        Symbol(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Próximo mês", { model.month = month.plusMonths(1) },
            month.year < 9999 || month.monthValue < 12)
        OutlinedButton({ model.refresh()
            model.month = YearMonth.from(model.today) },
            border = BorderStroke(1.dp, scheme.outline), contentPadding = PaddingValues(horizontal = 12.dp)) {
            Label("Hoje", size = 14, weight = 500, color = scheme.onSurface)
        }
    }

    Surface(shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, scheme.outline)) {
        Column {
            Row(Modifier.fillMaxWidth().height(if (compact) 34.dp else 42.dp),
                verticalAlignment = Alignment.CenterVertically) {
                weekdays.forEach { day ->
                    Box(Modifier.weight(1f), Alignment.Center) {
                        Label(day.uppercase(pt), size = 11, weight = 600, color = scheme.onSurfaceVariant, spacing = .05f)
                    }
                }
            }
            dates.chunked(7).forEach { week ->
                HorizontalDivider(color = scheme.outline)
                Row(Modifier.fillMaxWidth().height(cellHeight)) {
                    week.forEachIndexed { index, date ->
                        if (index > 0) VerticalDivider(color = scheme.outline)
                        val count = model.history[date] ?: 0
                        val enabled = date in earliestDate..model.today
                        val current = date == model.today
                        val description = date.longDate() + (if (current) ", hoje" else "") +
                            (if (count > 0) ", ${model.words.count(count)}" else "")
                        val numberColor = when {
                            current -> scheme.onPrimary
                            !enabled -> lerp(scheme.onSurfaceVariant, scheme.surface, .4f)
                            YearMonth.from(date) != month -> scheme.onSurfaceVariant
                            else -> scheme.onSurface
                        }
                        Column(Modifier.weight(1f).fillMaxHeight()
                            .background(if (count > 0) scheme.blush else scheme.surface)
                            .clickable(enabled = enabled) { model.show(Popup.Entry(date)) }
                            .clearAndSetSemantics {
                                contentDescription = description
                                if (!enabled) disabled()
                                else onClick {
                                    model.show(Popup.Entry(date))
                                    true
                                }
                            },
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            val small = cellHeight < 59.dp
                            Spacer(Modifier.height(if (small) 2.dp else 4.dp))
                            Box(Modifier.size(if (small) 24.dp else 30.dp)
                                .background(if (current) scheme.primary else Color.Transparent, CircleShape),
                                Alignment.Center) {
                                Label(date.dayOfMonth.toString(), size = 15, weight = if (current) 600 else 400, color = numberColor)
                            }
                            if (count > 0) {
                                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Heart(if (small) 14 else 16)
                                    if (count > 1) Label(count.toString(), size = 12, weight = 600, color = scheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    val total = model.history.filterKeys { it <= model.today && YearMonth.from(it) == month }.values.sum()
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Heart(15)
        Spacer(Modifier.width(5.dp))
        Label(model.words.count(total), size = 13, modifier = Modifier.weight(1f))
        if (model.protected) Icon(Icons.Default.Lock, null, Modifier.size(14.dp), scheme.onSurfaceVariant)
        Spacer(Modifier.width(5.dp))
        Label("Local · " + if (model.protected) "Com senha" else "Sem senha", size = 12, color = scheme.onSurfaceVariant)
    }
    if (model.history.isEmpty()) {
        Label("Toque em um dia para registrar ou editar.", size = 12, color = scheme.onSurfaceVariant,
            modifier = Modifier.alignCenter())
    }
}

private fun Modifier.alignCenter() = fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally)

@Composable
private fun Dock(model: CalendarModel, compact: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.widthIn(max = 452.dp).fillMaxWidth().padding(horizontal = 16.dp)
        .padding(top = 8.dp, bottom = if (compact) 12.dp else 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        model.notice?.let { notice ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).background(scheme.onSurface, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Label(notice.message, size = 14, color = scheme.background, modifier = Modifier.weight(1f))
                notice.undo?.let { undo ->
                    TextButton(undo, enabled = !model.busy) { Label("Desfazer", size = 14, weight = 600, color = scheme.background) }
                }
            }
        }
        if (model.error.isNotBlank() && model.popup == null) Label(model.error, size = 14, color = scheme.error)
        Action(model.words.action, { model.quickAdd() }, enabled = !model.busy, heart = true)
        Spacer(Modifier.height(12.dp))
        Surface(Modifier.widthIn(max = 312.dp).fillMaxWidth(), shape = CircleShape,
            border = BorderStroke(1.dp, scheme.outline)) {
            BoxWithConstraints(Modifier.padding(4.dp)) {
                val half = maxWidth / 2
                val offset by animateDpAsState(if (model.statistics) half else 0.dp, label = "aba")
                val height = if (compact) 48.dp else 54.dp
                Box(Modifier.offset { IntOffset(offset.roundToPx(), 0) }.size(half, height).background(scheme.blush, CircleShape))
                Row {
                    listOf("Calendário", "Estatísticas").forEachIndexed { index, label ->
                        val selected = model.statistics == (index == 1)
                        val color = if (selected) scheme.primary else scheme.onSurfaceVariant
                        Column(Modifier.weight(1f).height(height).clip(CircleShape)
                            .selectable(selected) { model.statistics = index == 1 },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center) {
                            if (index == 0) Icon(Icons.Default.DateRange, null, Modifier.size(22.dp), color)
                            else Row(Modifier.height(20.dp), verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                listOf(9, 19, 14).forEach {
                                    Box(Modifier.size(4.dp, it.dp).background(color, CircleShape))
                                }
                            }
                            Label(label, size = 13, weight = if (selected) 600 else 400, color = color)
                        }
                    }
                }
            }
        }
    }
}
