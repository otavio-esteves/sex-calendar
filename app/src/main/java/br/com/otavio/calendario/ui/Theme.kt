package br.com.otavio.calendario.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import br.com.otavio.calendario.R
import br.com.otavio.calendario.domain.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

val pt = Locale.forLanguageTag("pt-BR")
private val longDateFormat = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' uuuu", pt)
private val shortDateFormat = DateTimeFormatter.ofPattern("dd/MM/uuuu", pt)
val weekdays = listOf("Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb")
fun LocalDate.longDate(): String = format(longDateFormat)
fun LocalDate.shortDate(): String = format(shortDateFormat)

class Words(settings: Preferences) {
    val title = if (settings.discreet) "Calendário" else "Calendário Sexual"
    val vulgar = settings.vulgar && !settings.discreet
    val singular = when {
        settings.discreet -> "registro"
        vulgar -> "transa"
        else -> "encontro"
    }
    val plural = singular + "s"
    val action = when {
        settings.discreet -> "Registrar hoje"
        vulgar -> "Transei hoje"
        else -> "Registrar sexo hoje"
    }
    val empty = when {
        settings.discreet -> "Adicione o primeiro registro no calendário para ver as estatísticas."
        vulgar -> "Registre a primeira transa no calendário para ver as estatísticas."
        else -> "Registre o primeiro encontro no calendário para ver as estatísticas."
    }
    fun count(value: Int) = "$value ${if (value == 1) singular else plural}"
}

fun Palette.color(dark: Boolean): Color = when (this) {
    Palette.Coral -> if (dark) Color(0xffff9285) else Color(0xffb43e39)
    Palette.Uva -> if (dark) Color(0xffc7abff) else Color(0xff7753aa)
    Palette.Mar -> if (dark) Color(0xff88c4ff) else Color(0xff286aab)
    Palette.Verde -> if (dark) Color(0xff7fd9b7) else Color(0xff22765d)
}

fun colors(settings: Preferences): ColorScheme {
    val accent = settings.palette.color(settings.dark)
    return if (settings.dark) darkColorScheme(
        primary = accent, onPrimary = Color(0xff211b20), background = Color(0xff1b191c),
        onBackground = Color(0xfff8f4f2), surface = Color(0xff272429),
        onSurface = Color(0xfff8f4f2), onSurfaceVariant = Color(0xffc1b9b8),
        outline = Color(0xff403c41), error = Color(0xffffaaa0)
    ) else lightColorScheme(
        primary = accent, onPrimary = Color.White, background = Color(0xfffaf8f4),
        onBackground = Color(0xff322b29), surface = Color(0xfffffefa),
        onSurface = Color(0xff322b29), onSurfaceVariant = Color(0xff6e6560),
        outline = Color(0xffe9e3dc), error = Color(0xffa02e2b)
    )
}

val ColorScheme.blush get() = lerp(surface, primary, .09f)
@OptIn(ExperimentalTextApi::class)
private val font = FontFamily(*listOf(400, 500, 600, 700).map { weight ->
    Font(R.font.dm_sans, FontWeight(weight),
        variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
}.toTypedArray())

@Composable
fun Label(text: String, modifier: Modifier = Modifier, size: Int = 15, weight: Int = 400,
          color: Color = LocalContentColor.current, spacing: Float = 0f, align: TextAlign? = null) {
    Text(text, modifier, color, fontFamily = font, fontWeight = FontWeight(weight),
        fontSize = size.sp, lineHeight = (size * 1.3f).sp, letterSpacing = spacing.em, textAlign = align)
}

@Composable
fun Action(text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
           enabled: Boolean = true, heart: Boolean = false, pulse: Int = 0) {
    val scheme = MaterialTheme.colorScheme
    Button(onClick, modifier.fillMaxWidth().heightIn(min = if (heart) 54.dp else 48.dp),
        enabled, shape = CircleShape, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)) {
        if (heart) {
            PulseHeart(19, scheme.onPrimary, pulse)
            Spacer(Modifier.width(10.dp))
        }
        Label(text, size = if (heart) 16 else 15, weight = 600)
    }
}

@Composable
fun Symbol(icon: ImageVector, name: String, onClick: () -> Unit, enabled: Boolean = true) {
    IconButton(onClick, enabled = enabled) {
        Icon(icon, name, Modifier.size(23.dp))
    }
}

internal val heartPath = Path().apply {
    moveTo(50f, 97f)
    listOf(10 to 57, 3 to 45, 0 to 32, 2 to 20, 9 to 10, 19 to 4, 30 to 3, 41 to 7,
        50 to 16, 59 to 7, 70 to 3, 81 to 4, 91 to 10, 98 to 20, 100 to 32, 97 to 45, 90 to 57)
        .forEach { (x, y) -> lineTo(x.toFloat(), y.toFloat()) }
    close()
}

@Composable
fun Heart(dp: Int, color: Color = MaterialTheme.colorScheme.primary) {
    Canvas(Modifier.size(dp.dp)) {
        val scale = size.width / 100f
        drawContext.canvas.save()
        drawContext.canvas.scale(scale, scale)
        drawPath(heartPath, color)
        drawContext.canvas.restore()
    }
}
