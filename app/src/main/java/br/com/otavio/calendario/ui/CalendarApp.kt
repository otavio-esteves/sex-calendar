package br.com.otavio.calendario.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.pager.*
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlinx.coroutines.flow.drop
import androidx.core.view.WindowCompat
import br.com.otavio.calendario.domain.*
import java.time.YearMonth
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun CalendarApp(model: CalendarModel, onImport: () -> Unit, onExport: () -> Unit) {
    val theme = (model.popup as? Popup.Themes)?.let {
        remember(it) { mutableStateOf(model.preferences) }
    }
    val settings = theme?.value ?: model.preferences
    val view = LocalView.current
    LaunchedEffect(view, settings.dark) {
        val window = (view.context as? android.app.Activity)?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !settings.dark
            isAppearanceLightNavigationBars = !settings.dark
        }
    }
    MaterialTheme(colorScheme = remember(settings) { colors(settings) }) {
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
        val compact = maxHeight < 690.dp
        val wide = maxWidth > 740.dp
        val narrow = maxWidth / LocalDensity.current.fontScale < 310.dp
        val landscape = maxHeight < 420.dp && maxWidth > 530.dp
        val page = Modifier.widthIn(max = 872.dp).fillMaxWidth().padding(horizontal = 16.dp)
        Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(page.padding(vertical = if (compact) 2.dp else 7.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Symbol(Icons.Default.Menu, "Abrir menu", { model.show(Popup.Menu) })
                Box(Modifier.weight(1f), Alignment.Center) {
                    Label(model.words.title, size = when {
                            wide -> 27
                            narrow -> 18
                            else -> 22
                        }, weight = 700, spacing = -.045f, align = TextAlign.Center)
                }
                if (model.protected) Symbol(Icons.Default.Lock, "Bloquear agora", model::lock)
                else Spacer(Modifier.width(48.dp))
            }
            HorizontalDivider(page, color = scheme.outline)
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                val available = maxHeight
                Column(page) {
                    val statistics = model.statistics
                    val motion = remember { Animatable(0f) }
                    var lastScreen by remember { mutableStateOf(statistics) }
                    LaunchedEffect(statistics) {
                        if (statistics != lastScreen) {
                            lastScreen = statistics
                            motion.snapTo(if (statistics) 1f else -1f)
                            motion.animateTo(0f, tween(200, easing = LinearOutSlowInEasing))
                        }
                    }
                    val history = model.history
                    val today = model.today
                    val stats = remember(history, today) { lazy { Statistics(history, today) } }
                    // Mantém apenas uma página em composição e movimenta sua camada de desenho.
                    Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                        key(statistics) {
                            val scroll = rememberScrollState()
                            if (!statistics) {
                                LaunchedEffect(model.month) { scroll.scrollTo(0) }
                            }
                            Column(Modifier.fillMaxSize().graphicsLayer {
                                translationX = 18.dp.toPx() * motion.value
                            }.verticalScroll(scroll)) {
                                if (statistics) StatisticsPage(model, stats)
                                else MonthPage(model, compact, wide, available)
                            }
                        }
                    }
                    Box(Modifier.widthIn(max = 420.dp).fillMaxWidth().align(Alignment.CenterHorizontally)) {
                        NoticeHost(model)
                    }
                }
            }
            Dock(model, compact, narrow, landscape)
        }
    }
}

private const val FIRST_YEAR = 100
private const val MONTH_COUNT = (10_000 - FIRST_YEAR) * 12
private val monthFormat = DateTimeFormatter.ofPattern("MMMM uuuu", pt)
private val shortMonthFormat = DateTimeFormatter.ofPattern("MMM uuuu", pt)
private val dayNames = weekdays.map { it.uppercase(pt) }
private val YearMonth.page get() = (year - FIRST_YEAR) * 12 + monthValue - 1
private fun monthAt(page: Int) = YearMonth.of(FIRST_YEAR + page / 12, page % 12 + 1)

@Composable
private fun MonthPage(model: CalendarModel, compact: Boolean, wide: Boolean, height: Dp) {
    val scheme = MaterialTheme.colorScheme
    val month = model.month
    val pager = rememberPagerState(initialPage = month.page, pageCount = { MONTH_COUNT })
    LaunchedEffect(month) {
        if (pager.settledPage != month.page || pager.isScrollInProgress) {
            pager.animateScrollToPage(month.page, animationSpec = tween(300, easing = FastOutSlowInEasing))
        }
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.drop(1).collect { page ->
            model.month = monthAt(page)
        }
    }

    val rows = remember(month) { month.weekCount() }
    val minimum = if (compact) 46.dp else 52.dp
    val maxRow = if (wide) 108.dp else 88.dp
    val header = if (compact) 56.dp else 66.dp
    val footer = if (model.history.isEmpty()) 72.dp else 52.dp
    val noticeSpace = if (height > 460.dp) 72.dp else 8.dp
    val weekdaysHeight = if (compact) 34.dp else 40.dp
    val gridHeight = (height - header - footer - weekdaysHeight - noticeSpace)
        .coerceIn(minimum * rows, maxRow * rows) + weekdaysHeight
    Row(Modifier.fillMaxWidth().heightIn(min = header), verticalAlignment = Alignment.CenterVertically) {
        BoxWithConstraints(Modifier.weight(1f)) {
            val short = maxWidth < 158.dp || LocalDensity.current.fontScale > 1.2f
            val title = remember(month, short) {
                month.format(if (short) shortMonthFormat else monthFormat).replaceFirstChar { it.titlecase(pt) }
            }
            AnimatedContent(targetState = title, transitionSpec = {
                fadeIn(tween(170)).togetherWith(fadeOut(tween(100)))
            }, label = "Mês") {
                Label(it, size = if (wide) 32 else if (short) 19 else 23, weight = 600, spacing = -.04f)
            }
        }
        Symbol(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Mês anterior",
            { model.month = month.minusMonths(1) }, month.page > 0)
        Symbol(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Próximo mês",
            { model.month = month.plusMonths(1) }, month.page < MONTH_COUNT - 1)
        val todayMonth = YearMonth.from(model.today)
        val active = month == todayMonth
        OutlinedButton(
            onClick = {
                model.refresh()
                model.month = YearMonth.from(model.today)
            },
            border = BorderStroke(1.dp, if (active) scheme.outline else scheme.primary),
            contentPadding = PaddingValues(horizontal = 12.dp),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = if (active) scheme.surface else scheme.blush)
        ) {
            Label("Hoje", size = 14, weight = 600, color = if (active) scheme.onSurface else scheme.primary)
        }
    }
    HorizontalPager(
        state = pager,
        modifier = Modifier.fillMaxWidth().height(gridHeight),
        pageSpacing = 12.dp,
        userScrollEnabled = !model.busy
    ) { index ->
        CalendarGrid(model, monthAt(index), weekdaysHeight, gridHeight)
    }
    MonthSummary(model, month)
}

@Composable
private fun CalendarGrid(model: CalendarModel, month: YearMonth, weekdaysHeight: Dp, height: Dp) {
    val scheme = MaterialTheme.colorScheme
    val dates = remember(month) { month.grid().chunked(7) }
    val compact = (height - weekdaysHeight) / dates.size < 61.dp
    Surface(Modifier.fillMaxSize(), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, scheme.outline)) {
        Column {
            Row(Modifier.fillMaxWidth().height(weekdaysHeight), verticalAlignment = Alignment.CenterVertically) {
                dayNames.forEach { day ->
                    Box(Modifier.weight(1f), Alignment.Center) {
                        Label(day, size = 11, weight = 600, color = scheme.onSurfaceVariant, spacing = .05f)
                    }
                }
            }
            dates.forEach { week ->
                HorizontalDivider(color = scheme.outline)
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    week.forEachIndexed { index, date ->
                        if (index > 0) VerticalDivider(color = scheme.outline)
                        val count = model.history[date] ?: 0
                        DayCell(
                            date, count, date == model.today, date in earliestDate..model.today,
                            date.month == month.month, compact, model.words,
                            if (date == model.markedDay) model.pulse else 0,
                            Modifier.weight(1f)
                        ) { model.show(Popup.Entry(date)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate, count: Int, current: Boolean, enabled: Boolean, inMonth: Boolean,
    compact: Boolean, words: Words, pulse: Int, modifier: Modifier, onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val description = remember(date, count, current, words) {
        date.longDate() + (if (current) ", hoje" else "") + (if (count > 0) ", ${words.count(count)}" else "")
    }
    val textColor = when {
        current -> scheme.onPrimary
        !enabled -> lerp(scheme.onSurfaceVariant, scheme.surface, .37f)
        !inMonth -> scheme.onSurfaceVariant
        else -> scheme.onSurface
    }
    val marked = count > 0
    val background = if (marked) lerp(scheme.surface, scheme.primary, .055f) else scheme.surface
    Column(
        modifier.fillMaxHeight().background(background)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                if (!enabled) disabled()
                else onClick {
                    onClick()
                    true
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val scale = LocalDensity.current.fontScale
        val diameter = if (compact) 23.dp else 30.dp
        Spacer(Modifier.height(if (compact) 1.dp else 5.dp))
        Box(Modifier.size(diameter).background(if (current) scheme.primary else Color.Transparent, CircleShape),
            Alignment.Center) {
            Label(date.dayOfMonth.toString(), size = if (scale > 1.2f && compact) 13 else 15, weight = if (current) 700 else 500, color = textColor)
        }
        if (marked) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                DayBadge(count, compact, pulse)
            }
        }
    }
}

@Composable
private fun DayBadge(count: Int, compact: Boolean, pulse: Int) {
    val scheme = MaterialTheme.colorScheme
    val tint = lerp(scheme.surface, scheme.primary, .13f)
    val beat = remember { Animatable(1f) }
    LaunchedEffect(pulse) {
        if (pulse > 0) {
            beat.snapTo(.7f)
            beat.animateTo(1f, spring(dampingRatio = .55f, stiffness = 500f))
        }
    }
    Row(
        Modifier.graphicsLayer {
            scaleX = beat.value
            scaleY = beat.value
        }.background(tint, CircleShape).padding(horizontal = if (count >= 10) 4.dp else 6.dp)
            .height(if (compact) 18.dp else 23.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val narrow = LocalDensity.current.fontScale > 1.2f
        if (!narrow || count == 1) Heart(if (compact) 11 else 13)
        if (count > 1) Label(count.toString(), size = if (narrow) 11 else 12, weight = 700, color = scheme.primary)
    }
}

@Composable
private fun MonthSummary(model: CalendarModel, month: YearMonth) {
    val scheme = MaterialTheme.colorScheme
    val history = model.history
    val today = model.today
    val total = remember(history, month, today) { history.monthTotal(month, today) }
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Heart(15)
        Spacer(Modifier.width(7.dp))
        AnimatedContent(total, modifier = Modifier.weight(1f), label = "Total",
            transitionSpec = { fadeIn(tween(150)).togetherWith(fadeOut(tween(90))) }) {
            Label(model.words.count(it), size = 14, weight = 600)
        }
        Row(Modifier.background(scheme.surface, CircleShape).border(1.dp, scheme.outline, CircleShape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            if (model.protected) Icon(Icons.Default.Lock, null, Modifier.size(13.dp), scheme.onSurfaceVariant)
            else Box(Modifier.size(6.dp).background(scheme.onSurfaceVariant, CircleShape))
            Label(if (model.protected) "Com senha" else "Sem senha", size = 12, weight = 500, color = scheme.onSurfaceVariant)
        }
    }
    if (history.isEmpty()) {
        Label("Toque em um dia para registrar ou editar.", Modifier.fillMaxWidth().wrapContentWidth(),
            size = 13, color = scheme.onSurfaceVariant)
    }
}

@Composable
private fun Dock(model: CalendarModel, compact: Boolean, narrow: Boolean, landscape: Boolean) {
    val modifier = Modifier.padding(horizontal = 16.dp, vertical = if (compact) 6.dp else 10.dp)
    if (landscape) {
        Row(modifier.widthIn(max = 840.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuickAction(model, Modifier.weight(1f))
            Navigation(model, narrow = false)
        }
    } else {
        Column(modifier.widthIn(max = 420.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally) {
            QuickAction(model)
            Spacer(Modifier.height(if (compact) 8.dp else 12.dp))
            Navigation(model, narrow)
        }
    }
}

@Composable
private fun QuickAction(model: CalendarModel, modifier: Modifier = Modifier) {
    Action(model.words.action, { model.quickAdd() }, modifier, enabled = !model.busy,
        heart = true, pulse = model.pulse)
}

@Composable
private fun Navigation(model: CalendarModel, narrow: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, scheme.outline)) {
        Row(Modifier.selectableGroup().padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            NavTab("Calendário", !model.statistics, narrow, { model.statistics = false }) { color ->
                Icon(Icons.Default.DateRange, null, Modifier.size(19.dp), color)
            }
            NavTab("Estatísticas", model.statistics, narrow, { model.statistics = true }) { color ->
                Canvas(Modifier.size(19.dp)) {
                    val width = 3.5.dp.toPx()
                    for (index in 0..2) {
                        val bar = size.height * chartBars[index]
                        drawRoundRect(color, Offset(index * (size.width - width) / 2, size.height - bar),
                            Size(width, bar), CornerRadius(width / 2))
                    }
                }
            }
        }
    }
}

private val chartBars = floatArrayOf(.44f, .94f, .67f)

@Composable
private fun RowScope.NavTab(
    text: String, selected: Boolean, narrow: Boolean, onClick: () -> Unit, icon: @Composable (Color) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val background by animateColorAsState(if (selected) scheme.blush else scheme.surface,
        tween(190), label = "Fundo da aba")
    val color by animateColorAsState(if (selected) scheme.primary else scheme.onSurfaceVariant,
        tween(190), label = "Ícone da aba")
    val modifier = Modifier.weight(1f, fill = false).heightIn(min = 48.dp)
        .clip(RoundedCornerShape(16.dp)).background(background)
        .selectable(selected = selected, role = Role.Tab, onClick = onClick)
    if (narrow) {
        Column(modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            icon(color)
            Label(text, size = 12, weight = 600, color = color, align = TextAlign.Center)
        }
    } else {
        Row(modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            icon(color)
            Label(text, size = 14, weight = if (selected) 700 else 500, color = color)
        }
    }
}
