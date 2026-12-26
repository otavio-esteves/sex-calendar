package br.com.otavio.calendario.ui

import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.otavio.calendario.domain.*
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.*

sealed interface Popup {
    data object Menu : Popup
    data object Themes : Popup
    data object Privacy : Popup
    data object Password : Popup
    data object Export : Popup
    data class Entry(val date: LocalDate) : Popup
    data class Repeat(val date: LocalDate) : Popup
    data class Verify(val bytes: ByteArray) : Popup
    data class Preview(val imported: Session) : Popup
}

enum class Feedback { Saved, Removed, Warning, Error }

class Notice(
    val message: String,
    val kind: Feedback = Feedback.Saved,
    val undo: (() -> Unit)? = null
) {
    val started = SystemClock.elapsedRealtime()
    val duration = if (undo == null) 4_000L else 12_000L
}

class CalendarModel(private val repository: HistoryRepository) : ViewModel() {
    var preferences by mutableStateOf(repository.preferences())
        private set
    var session by mutableStateOf<Session?>(null)
        private set
    var recovering by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var fileSaved by mutableStateOf(false)
        private set
    var error by mutableStateOf("")
        private set
    var today by mutableStateOf(LocalDate.now())
        private set
    var month by mutableStateOf(YearMonth.from(today))
    var statistics by mutableStateOf(false)
    var period by mutableStateOf(Period.Month)
    var popup by mutableStateOf<Popup?>(null)
        private set
    var notice by mutableStateOf<Notice?>(null)
        private set
    var pulse by mutableIntStateOf(0)
        private set
    var markedDay by mutableStateOf<LocalDate?>(null)
        private set
    private var lockPending = false
    val words by derivedStateOf { Words(preferences) }
    val history get() = session?.history.orEmpty()
    val protected get() = session?.protection != null

    init { unlock() }

    fun refresh() {
        today = LocalDate.now()
    }

    fun show(next: Popup?) {
        if (busy) return
        error = ""
        fileSaved = false
        popup = next
    }

    fun lock() {
        if (busy) {
            lockPending = true
            return
        }
        if (!protected) return
        markedDay = null
        session = null
        notice = null
        statistics = false
        month = YearMonth.from(today)
        show(null)
    }

    private fun <T> run(message: String, work: () -> T, done: (T) -> Unit) {
        if (busy) return
        error = ""
        fileSaved = false
        busy = true
        viewModelScope.launch {
            val result = try {
                withContext(Dispatchers.IO) { work() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (session != null && popup == null) notify(message, Feedback.Error)
                else error = message
                null
            }
            busy = false
            if (result != null) done(result)
            if (lockPending) {
                lockPending = false
                lock()
            }
        }
    }

    fun unlock(password: String? = null) {
        run("Senha incorreta ou histórico danificado.", {
            try {
                repository.load(password)
            } catch (required: PasswordRequired) {
                null
            }
        }) { session = it }
    }

    fun retry() {
        recovering = false
        unlock()
    }

    fun recover() {
        recovering = true
        error = ""
    }

    private fun notify(message: String, kind: Feedback = Feedback.Saved, undo: (() -> Unit)? = null) {
        notice = Notice(message, kind, undo)
    }

    fun dismiss(current: Notice) {
        if (notice === current) notice = null
    }

    fun undo(current: Notice) {
        if (!busy && notice === current) current.undo?.invoke()
    }

    private fun mark(date: LocalDate) {
        markedDay = date
        pulse++
    }

    fun savePreferences(value: Preferences) {
        run("Não foi possível salvar o tema.", { repository.savePreferences(value) }) {
            preferences = value
            show(null)
            notify("Tema salvo.")
        }
    }

    private fun save(updated: Session, done: () -> Unit = {}) {
        run("Não foi possível salvar o histórico.", { repository.save(updated) }) {
            session = updated
            notice = null
            markedDay = null
            show(null)
            done()
        }
    }

    fun quickAdd(date: LocalDate = today) {
        refresh()
        if (today != date) {
            show(null)
            notify("O dia mudou. Toque novamente para registrar hoje.", Feedback.Warning)
            return
        }
        val previous = history[today] ?: 0
        if (previous == MAX_COUNT) {
            notify("Limite de ${words.count(MAX_COUNT)} por dia.", Feedback.Warning)
        } else if (previous > 0 && popup !is Popup.Repeat) {
            show(Popup.Repeat(today))
        } else {
            val before = session ?: return
            val updated = history.edit(date, date, previous + 1, today)
            save(before.copy(history = updated)) {
                month = YearMonth.from(date)
                mark(date)
                notify("${words.count(previous + 1)} hoje") {
                    save(before) { notify("Registro desfeito.") }
                }
            }
        }
    }

    fun edit(source: LocalDate, target: LocalDate, count: Int) {
        refresh()
        val current = session ?: return
        val updated = try {
            history.edit(source, target, count, today)
        } catch (invalid: IllegalArgumentException) {
            error = "Confira a data e o limite de 99 por dia."
            return
        }
        save(current.copy(history = updated)) {
            month = YearMonth.from(target)
            mark(target)
            val label = if (target == today) "hoje" else "em ${target.shortDate()}"
            notify("${words.count(updated.getValue(target))} $label") {
                save(current) {
                    month = YearMonth.from(source)
                    notify("Alteração desfeita.")
                }
            }
        }
    }

    fun delete(date: LocalDate) {
        val before = session ?: return
        val count = history[date] ?: return
        save(before.copy(history = history - date)) {
            month = YearMonth.from(date)
            notify("Exclusão de ${words.count(count)} · ${date.shortDate()}", Feedback.Removed) {
                save(before) { notify("Registro restaurado.") }
            }
        }
    }

    fun changePassword(current: String, next: String?) {
        val active = session ?: return
        run("Confira a senha atual e tente novamente.", {
            if (protected) repository.load(current)
            val updated = active.copy(protection = next?.let(repository::protect))
            repository.save(updated)
            updated
        }) {
            session = it
            notice = null
            show(null)
            notify(if (protected) "Senha salva." else "Senha removida.")
        }
    }

    fun read(password: String? = null, open: () -> ByteArray) {
        val message = if (password == null) "Arquivo inválido. Escolha um backup válido, sem datas futuras."
            else "Senha incorreta, backup danificado ou com datas futuras."
        run(message, {
            val bytes = open()
            try {
                Popup.Preview(repository.import(bytes, password))
            } catch (required: PasswordRequired) {
                Popup.Verify(bytes)
            }
        }) { show(it) }
    }

    fun restore(imported: Session, keep: Boolean) {
        val protection = session?.protection ?: imported.protection.takeIf { keep }
        save(imported.copy(protection = protection)) {
            recovering = false
            statistics = false
            month = YearMonth.from(today)
            notify("Histórico importado.")
        }
    }

    fun write(output: (ByteArray) -> Unit) {
        run("Não foi possível salvar o arquivo.", {
            output(if (recovering) repository.original() else repository.export())
        }) {
            if (popup == Popup.Export) show(null)
            if (popup == null && !recovering) notify("Backup salvo.")
            else fileSaved = true
        }
    }
}
