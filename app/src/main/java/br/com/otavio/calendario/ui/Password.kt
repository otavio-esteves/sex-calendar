package br.com.otavio.calendario.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp

@Composable
fun PasswordField(label: String, password: String, change: (String) -> Unit) {
    OutlinedTextField(password, change, Modifier.fillMaxWidth(), label = { Label(label, size = 14) },
        singleLine = true, visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
}

@Composable
fun Unlock(model: CalendarModel, onImport: () -> Unit, onExport: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.widthIn(max = 400.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Label(model.words.title, size = 32, weight = 600, spacing = -.04f)
        if (model.recovering) {
            Label("Não foi possível abrir o histórico", size = 21, weight = 600)
            Action("Baixar cópia original", onExport, enabled = !model.busy)
            Action("Restaurar um backup", onImport, enabled = !model.busy)
            TextButton(model::retry, enabled = !model.busy) { Label("Tentar novamente") }
        } else if (!model.busy) {
            var password by remember { mutableStateOf("") }
            PasswordField("Senha", password) { password = it }
            Action("Desbloquear", { model.unlock(password) }, enabled = password.isNotEmpty())
            TextButton(model::recover) { Label("Restaurar um backup", size = 14, color = scheme.primary) }
        }
        if (model.error.isNotBlank() && model.popup == null) StatusMessage(model.error)
        if (model.fileSaved) StatusMessage("Arquivo salvo.", error = false)
        if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}

@Composable
fun PasswordSettings(model: CalendarModel) {
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var removing by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Label("A senha protege o histórico neste dispositivo e os novos backups. Guarde-a em segurança. " +
        "O app não recupera senhas esquecidas.", size = 14, color = scheme.onSurfaceVariant)
    if (model.protected) PasswordField("Senha atual", current) { current = it }
    val valid = !model.protected || current.isNotEmpty()
    if (removing) {
        Label("Remover a senha e salvar o histórico sem criptografia neste dispositivo?", size = 14)
        Action("Remover senha", { model.changePassword(current, null) }, enabled = valid && !model.busy)
        TextButton({ removing = false }) { Label("Cancelar") }
    } else {
        PasswordField("Nova senha · Mínimo de 4 caracteres", next) { next = it }
        PasswordField("Confirmar senha", confirm) { confirm = it }
        if (confirm.isNotEmpty() && next != confirm) StatusMessage("As senhas não coincidem.")
        Action("Salvar", { model.changePassword(current, next) },
            enabled = valid && next.length >= 4 && confirm == next && !model.busy)
        if (model.protected) TextButton({ removing = true }, enabled = !model.busy) {
            Label("Remover senha", color = scheme.error)
        }
    }
}
