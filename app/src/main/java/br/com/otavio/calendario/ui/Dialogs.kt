package br.com.otavio.calendario.ui

import android.app.DatePickerDialog
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import android.view.WindowManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import br.com.otavio.calendario.domain.*
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun Dialogs(model: CalendarModel, theme: MutableState<Preferences>?, onImport: () -> Unit, onExport: () -> Unit) {
    val popup = model.popup ?: return
    val words = model.words
    val title = when (popup) {
        Popup.Menu -> "Menu"
        Popup.Themes -> "Temas"
        Popup.Privacy -> "Privacidade"
        Popup.Password -> if (model.protected) "Alterar senha" else "Criar senha"
        Popup.Export -> "Fazer backup"
        is Popup.Entry -> (if (popup.date in model.history) "Editar " else "Registrar ") + words.singular
        is Popup.Repeat -> "Confirmar registro"
        is Popup.Verify, is Popup.Preview -> "Importar backup"
    }
    val close = { model.show(null) }
    val menu = popup == Popup.Menu
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false, securePolicy = SecureFlagPolicy.SecureOn)) {
        Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding()
            .clickable(interactionSource = null, indication = null, onClick = close),
            contentAlignment = if (menu) Alignment.CenterStart else Alignment.Center) {
            val modifier = if (menu) Modifier.widthIn(max = 350.dp).fillMaxWidth(.9f).fillMaxHeight()
                else Modifier.padding(horizontal = 16.dp).widthIn(max = 400.dp).fillMaxWidth()
            val motion = remember { Animatable(0f) }
            LaunchedEffect(menu) {
                motion.snapTo(0f)
                motion.animateTo(1f, tween(220, easing = LinearOutSlowInEasing))
            }
            Surface(modifier.graphicsLayer {
                val progress = motion.value
                if (menu) translationX = (progress - 1f) * size.width
                else {
                    alpha = progress
                    translationY = (1f - progress) * 12.dp.toPx()
                    scaleX = .97f + .03f * progress
                    scaleY = scaleX
                }
            }.clickable(interactionSource = null, indication = null) {},
                shape = if (menu) RoundedCornerShape(topEnd = 22.dp, bottomEnd = 22.dp)
                    else RoundedCornerShape(22.dp)) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Label(title, size = 23, weight = 600, modifier = Modifier.weight(1f), spacing = -.04f)
                        Symbol(Icons.Default.Close, "Fechar", close)
                    }
                    key(popup) {
                        when (popup) {
                            Popup.Menu -> Menu(model, onImport)
                            Popup.Themes -> Themes(model, requireNotNull(theme))
                            Popup.Privacy -> Privacy()
                            Popup.Password -> PasswordSettings(model)
                            Popup.Export -> {
                                Hint(if (model.protected)
                                    "O arquivo será criptografado. Guarde a senha atual para importá-lo, mesmo que você altere a senha depois."
                                else "O arquivo será salvo sem senha. Quem abrir o arquivo poderá ler o histórico. Guarde-o em um local privado.")
                                Action("Salvar backup", onExport, enabled = !model.busy)
                            }
                            is Popup.Entry -> Entry(model, popup.date)
                            is Popup.Repeat -> {
                                val another = if (words.vulgar) "mais uma" else "mais um"
                                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.blush).padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Heart(20)
                                    Label("Você já registrou ${words.count(model.history.getValue(popup.date))} hoje. Quer adicionar $another?",
                                        Modifier.weight(1f), size = 15, weight = 500)
                                }
                                Action("Confirmar", { model.quickAdd(popup.date) }, enabled = !model.busy)
                                TextButton(close, Modifier.fillMaxWidth()) { Label("Cancelar", weight = 500) }
                            }
                            is Popup.Verify -> {
                                var password by remember { mutableStateOf("") }
                                Hint("Digite a senha do arquivo para conferir o conteúdo antes de importar.")
                                PasswordField("Senha do backup", password) { password = it }
                                Action("Ver prévia", { model.read(password) { popup.bytes } },
                                    enabled = password.isNotEmpty() && !model.busy)
                            }
                            is Popup.Preview -> Preview(model, popup.imported, onExport)
                        }
                    }
                    if (model.error.isNotEmpty()) StatusMessage(model.error)
                    if (model.fileSaved) StatusMessage("Arquivo salvo.", error = false)
                    if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun Menu(model: CalendarModel, onImport: () -> Unit) {
    val items = listOf<Pair<String, () -> Unit>>(
        "Fazer backup" to { model.show(Popup.Export) },
        "Importar backup" to onImport,
        "Temas" to { model.show(Popup.Themes) },
        (if (model.protected) "Alterar senha" else "Criar senha") to { model.show(Popup.Password) },
        "Privacidade" to { model.show(Popup.Privacy) }
    )
    val actions = if (model.protected) items + ("Bloquear agora" to model::lock) else items
    val icons = listOf(
        Icons.AutoMirrored.Filled.Send, Icons.Default.Refresh, Icons.Default.Settings,
        Icons.Default.Lock, Icons.Default.Info, Icons.Default.Lock
    )
    actions.forEachIndexed { index, (label, action) ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .clickable(enabled = !model.busy, onClick = action).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            val scheme = MaterialTheme.colorScheme
            Box(Modifier.size(38.dp).background(scheme.blush, RoundedCornerShape(12.dp)), Alignment.Center) {
                Icon(icons[index], null, Modifier.size(19.dp), scheme.primary)
            }
            Spacer(Modifier.width(12.dp))
            Label(label, size = 16, weight = 500, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Hint(text: String) = Label(text, size = 14, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Secondary(text: String, enabled: Boolean = true, action: () -> Unit) {
    OutlinedButton(action, Modifier.fillMaxWidth(), enabled, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
        Label(text, size = 14, weight = 500)
    }
}

@Composable
private fun Entry(model: CalendarModel, source: LocalDate) {
    val words = model.words
    val existing = model.history[source]
    var value by remember { mutableStateOf((existing ?: 1).toString()) }
    var changing by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf(source) }
    val count = value.toIntOrNull() ?: 0
    val other = if (source == target) 0 else model.history[target] ?: 0
    val total = count + other
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Label(source.longDate(), Modifier.weight(1f), size = 15, color = scheme.onSurfaceVariant)
        if (source == model.today) {
            Label("Hoje", Modifier.background(scheme.blush, CircleShape).padding(horizontal = 12.dp, vertical = 5.dp),
                size = 13, weight = 600, color = scheme.primary)
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Label(words.plural.replaceFirstChar { it.titlecase(pt) } + " no dia", size = 15, modifier = Modifier.weight(1f))
        IconButton({ value = (count - 1).toString() }, enabled = count > 1,
            colors = IconButtonDefaults.iconButtonColors(containerColor = scheme.background, contentColor = scheme.primary),
            modifier = Modifier.semantics { contentDescription = "Diminuir" }) { Label("−", size = 23) }
        OutlinedTextField(value, { if (it.length <= 2 && it.all { char -> char in '0'..'9' }) value = it },
            Modifier.width(63.dp).semantics { contentDescription = "Quantidade" },
            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = androidx.compose.ui.text.TextStyle(
                fontSize = 18.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            ), shape = RoundedCornerShape(12.dp))
        IconButton({ value = (count + 1).toString() }, enabled = count < MAX_COUNT,
            colors = IconButtonDefaults.iconButtonColors(containerColor = scheme.background, contentColor = scheme.primary)) {
            Icon(Icons.Default.Add, "Aumentar")
        }
    }
    val changeText = when {
        changing -> "Cancelar mudança de data"
        existing != null -> "Mover para outra data"
        else -> "Alterar data"
    }
    Secondary(changeText) {
        changing = !changing
        target = source
    }
    AnimatedVisibility(changing) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val context = LocalContext.current
            Secondary("Nova data · ${target.shortDate()}") {
                val picker = DatePickerDialog(context, { _, year, month, day ->
                    target = LocalDate.of(year, month + 1, day)
                }, target.year, target.monthValue - 1, target.dayOfMonth)
                val zone = ZoneId.systemDefault()
                picker.datePicker.minDate = earliestDate.atStartOfDay(zone).toInstant().toEpochMilli()
                picker.datePicker.maxDate = model.today.atStartOfDay(zone).toInstant().toEpochMilli()
                picker.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                picker.show()
            }
            val message = when {
                target == source -> "Escolha um dia diferente ou cancele a mudança de data."
                total > MAX_COUNT -> "O total ultrapassa o limite de 99 por dia."
                other > 0 -> "${target.longDate()} · $other + $count = ${words.count(total)}"
                else -> "Destino em ${target.longDate()}."
            }
            if (total > MAX_COUNT) StatusMessage(message) else Hint(message)
        }
    }
    val saveLabel = when {
        !changing -> "Salvar"
        existing != null -> if (other > 0) "Somar e mover" else "Mover"
        other > 0 -> "Somar e salvar"
        else -> "Salvar"
    }
    val valid = count > 0 && total <= MAX_COUNT && target <= model.today && (!changing || target != source)
    Action(saveLabel, { model.edit(source, target, count) }, enabled = valid && !model.busy)
    if (existing != null && !changing) {
        TextButton({ model.delete(source) }, Modifier.fillMaxWidth(), enabled = !model.busy) {
            Label("Excluir dia", color = scheme.error)
        }
    }
}

@Composable
private fun Check(text: String, checked: Boolean, toggle: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox, onValueChange = toggle),
        verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, null, Modifier.size(48.dp))
        Label(text, size = 14)
    }
}

@Composable
private fun Themes(model: CalendarModel, theme: MutableState<Preferences>) {
    var value by theme
    val scheme = MaterialTheme.colorScheme
    Label("Paleta de cores", size = 15, weight = 600)
    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Palette.entries.forEach { item ->
            val selected = value.palette == item
            Column(Modifier.weight(1f).border(1.dp, if (selected) scheme.primary else scheme.outline, RoundedCornerShape(12.dp))
                .selectable(selected, role = Role.RadioButton) { value = value.copy(palette = item) }
                .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(24.dp).background(item.color(false), CircleShape), Alignment.Center) {
                    if (selected) Icon(Icons.Default.Check, null, Modifier.size(16.dp), Color.White)
                }
                Label(item.label, size = 13, weight = if (selected) 600 else 400)
            }
        }
    }
    Label("Modo", size = 15, weight = 600)
    Options("Claro", "Escuro", value.dark) { value = value.copy(dark = it) }
    Label("Linguagem", size = 15, weight = 600)
    Options("Polida", "Vulgar", value.vulgar) { value = value.copy(vulgar = it) }
    Row(Modifier.fillMaxWidth().background(scheme.blush, RoundedCornerShape(12.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Heart(16)
        Label(Words(value).action, size = 14, color = scheme.primary, weight = 600)
    }
    Check("Modo discreto", value.discreet) { value = value.copy(discreet = it) }
    Hint("Usa um título, textos e nomes de arquivo neutros. A proteção por senha é uma configuração separada.")
    Action("Salvar", { model.savePreferences(value) }, enabled = !model.busy)
}

@Composable
private fun Options(first: String, second: String, selected: Boolean, choose: (Boolean) -> Unit) {
    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(first, second).forEachIndexed { index, label ->
            val active = selected == (index == 1)
            val scheme = MaterialTheme.colorScheme
            Box(Modifier.weight(1f).background(if (active) scheme.blush else scheme.surface, CircleShape)
                .border(1.dp, if (active) scheme.primary else scheme.outline, CircleShape)
                .selectable(active, role = Role.RadioButton) { choose(index == 1) }.heightIn(min = 48.dp), Alignment.Center) {
                Label(label, size = 14, weight = if (active) 600 else 400)
            }
        }
    }
}

private fun summary(history: History, words: Words): String {
    if (history.isEmpty()) return "Nenhum dia registrado"
    val first = history.keys.min()
    val last = history.keys.max()
    val range = first.shortDate() + if (first != last) " a ${last.shortDate()}" else ""
    val days = if (history.size == 1) "dia" else "dias"
    return "${history.size} $days · ${words.count(history.values.sum())} · $range"
}

@Composable
private fun Preview(model: CalendarModel, imported: Session, onExport: () -> Unit) {
    var keep by remember { mutableStateOf(imported.protection != null) }
    if (model.session != null) {
        Label("Neste dispositivo", size = 15, weight = 600)
        Hint(summary(model.history, model.words))
    }
    Label("No arquivo", size = 15, weight = 600)
    Hint(summary(imported.history, model.words))
    if (imported.protection != null && !model.protected) {
        Check("Manter a senha do backup neste dispositivo", keep) { keep = it }
    }
    Hint(when {
        model.protected -> "A senha local será mantida."
        keep -> "A senha do arquivo protegerá o histórico neste dispositivo."
        else -> "O histórico importado ficará sem senha neste dispositivo."
    })
    if (model.session != null) Secondary("Salvar backup atual", !model.busy, onExport)
    if (model.session == null) StatusMessage("O histórico deste dispositivo será substituído pelo arquivo.")
    Action("Substituir histórico", { model.restore(imported, keep) }, enabled = !model.busy)
    TextButton({ model.show(null) }) { Label("Cancelar") }
}

@Composable
private fun Privacy() {
    Label("Calendário Sexual · Android", size = 16, weight = 600)
    Hint("O app usa as datas e quantidades que você registra para montar o calendário e calcular estatísticas no aparelho. Os registros e as preferências ficam no armazenamento privado do app.")
    Label("Dados e compartilhamento", weight = 600)
    Hint("O app funciona offline, sem conta, anúncios ou rastreamento. O desenvolvedor não recebe os seus registros. Você escolhe onde salvar cada backup e quem terá acesso a ele.")
    Label("Proteção", weight = 600)
    Hint("Com senha, o histórico e os novos backups são criptografados. Arquivos sem senha podem ser lidos por quem tiver acesso a eles.")
    Label("Exclusão", weight = 600)
    Hint("Exclua um dia no calendário ou apague os dados do app nas configurações do Android para remover todo o histórico. Para excluir os backups, apague os arquivos nos locais em que foram salvos.")
}
