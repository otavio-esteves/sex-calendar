package br.com.otavio.calendario.data

import android.content.Context
import android.util.AtomicFile
import br.com.otavio.calendario.domain.*
import java.io.File
import java.io.FileNotFoundException
import java.security.SecureRandom
import java.time.LocalDate

class LocalRepository(context: Context) : HistoryRepository {
    private val file = AtomicFile(File(context.filesDir, "history.json"))
    private val settings = context.getSharedPreferences("themes", Context.MODE_PRIVATE)

    override fun preferences() = Preferences(
        palette = Palette.entries.firstOrNull { it.name == settings.getString("palette", null) }
            ?: Palette.Coral,
        dark = settings.getBoolean("dark", false),
        vulgar = settings.getBoolean("vulgar", false),
        discreet = settings.getBoolean("discreet", false)
    )

    override fun savePreferences(value: Preferences) {
        check(settings.edit()
            .putString("palette", value.palette.name)
            .putBoolean("dark", value.dark)
            .putBoolean("vulgar", value.vulgar)
            .putBoolean("discreet", value.discreet)
            .commit())
    }

    override fun load(password: String?): Session {
        val bytes = try {
            file.readFully()
        } catch (missing: FileNotFoundException) {
            if (file.baseFile.exists()) throw missing
            return Session(emptyMap())
        }
        return Backup.decode(bytes, password)
    }

    override fun save(session: Session) {
        val bytes = Backup.encode(session)
        val stream = file.startWrite()
        try {
            stream.write(bytes)
            file.finishWrite(stream)
        } catch (error: Exception) {
            file.failWrite(stream)
            throw error
        }
        check(file.readFully().contentEquals(bytes))
    }

    override fun protect(password: String): Protection =
        Backup.protect(password, SecureRandom().generateSeed(16))

    override fun export(): ByteArray = if (file.baseFile.exists()) original()
        else Backup.encode(Session(emptyMap()))

    override fun import(bytes: ByteArray, password: String?): Session =
        Backup.decode(bytes, password, LocalDate.now())

    override fun original(): ByteArray = file.readFully()
}
