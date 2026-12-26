package br.com.otavio.calendario.ui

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
    data object Password : Popup
    data object Export : Popup
    data class Entry(val date: LocalDate) : Popup
    data class Repeat(val date: LocalDate) : Popup
    data class Verify(val bytes: ByteArray) : Popup
    data class Preview(val imported: Session) : Popup
}

data class Notice(val message: String, val undo: (() -> Unit)? = null)

class CalendarModel(private val repository: HistoryRepository) : ViewModel() {
    var preferences by mutableStateOf(repository.preferences())
        private set
    var session by mutableStateOf<Session?>(null)
        private set
    var recovering by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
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
    private var timer: Job? = null
    private var lockPending = false
    val words get() = Words(preferences)
    val history get() = session?.history.orEmpty()
    val protected get() = session?.protection != null

    init { unlock() }

    fun refresh() {
        today = LocalDate.now()
    }

    fun show(next: Popup?) {
        if (busy) return
        error = ""
        popup = next
    }

    fun lock() {
        if (busy) {
            lockPending = true
            return
        }
        if (!protected) return
        session = null
        notice = null
        statistics = false
        month = YearMonth.from(today)
        show(null)
    }

    private fun <T> run(message: String, work: () -> T, done: (T) -> Unit) {
        if (busy) return
        error = ""
        busy = true
        viewModelScope.launch {
            val result = try {
                withContext(Dispatchers.IO) { work() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = message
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

    private fun notify(message: String, undo: (() -> Unit)? = null) {
        timer?.cancel()
        notice = Notice(message, undo)
        timer = viewModelScope.launch {
            delay(12_000)
            notice = null
        }
    }

    fun savePreferences(value: Preferences) {
        run("Não foi possível salvar o tema.", { repository.savePreferences(value) }) {
            preferences = value
            show(null)
        }
    }

    private fun save(updated: Session, done: () -> Unit = {}) {
        run("Não foi possível salvar o histórico.", { repository.save(updated) }) {
            session = updated
            notice = null
            show(null)
            done()
        }
    }

    fun quickAdd(date: LocalDate = today) {
        refresh()
        if (today != date) {
            show(null)
            notify("O dia mudou. Toque novamente para registrar hoje.")
            return
        }
        val previous = history[today] ?: 0
        if (previous == MAX_COUNT) {
            notify("Limite de ${words.count(MAX_COUNT)} por dia.")
        } else if (previous > 0 && popup !is Popup.Repeat) {
            show(Popup.Repeat(today))
        } else {
            val before = session ?: return
            val updated = history.edit(date, date, previous + 1, today)
            save(before.copy(history = updated)) {
                month = YearMonth.from(date)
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
            if (target != source) notify("Total em ${target.longDate()} · ${words.count(updated.getValue(target))}")
        }
    }

    fun delete(date: LocalDate) {
        val before = session ?: return
        val count = history[date] ?: return
        save(before.copy(history = history - date)) {
            month = YearMonth.from(date)
            notify("Exclusão de ${words.count(count)} em ${date.shortDate()}.") {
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
            else error = "Arquivo salvo."
        }
    }
}
