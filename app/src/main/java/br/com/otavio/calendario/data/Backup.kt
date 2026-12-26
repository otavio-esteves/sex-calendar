package br.com.otavio.calendario.data

import br.com.otavio.calendario.domain.*
import java.time.LocalDate
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.json.*

private class Key(val secret: SecretKey, val salt: ByteArray) : Protection

internal object Backup {
    private val encoder = Base64.getEncoder()
    private val decoder = Base64.getDecoder()

    fun protect(password: String, salt: ByteArray): Protection {
        val spec = PBEKeySpec(password.toCharArray(), salt, 600_000, 256)
        try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return Key(SecretKeySpec(bytes, "AES"), salt)
        } finally {
            spec.clearPassword()
        }
    }

    fun encode(session: Session): ByteArray {
        val records = buildJsonObject {
            session.history.forEach { (date, count) -> put(date.toString(), count) }
        }
        val key = session.protection as Key?
        val history = if (key == null) records else {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key.secret)
            val data = cipher.doFinal(records.toString().encodeToByteArray())
            buildJsonObject {
                put("encrypted", true)
                put("salt", encoder.encodeToString(key.salt))
                put("iv", encoder.encodeToString(cipher.iv))
                put("data", encoder.encodeToString(data))
            }
        }
        return buildJsonObject {
            put("version", 1)
            put("history", history)
        }.toString().encodeToByteArray()
    }

    fun decode(bytes: ByteArray, password: String?, latest: LocalDate? = null): Session {
        val root = parse(bytes)
        require(root["version"] == JsonPrimitive(1))
        val history = root.getValue("history").jsonObject
        if (history["encrypted"] != JsonPrimitive(true)) {
            return Session(records(history, latest))
        }
        fun field(name: String): ByteArray {
            val value = history.getValue(name).jsonPrimitive
            require(value.isString)
            return decoder.decode(value.content)
        }
        val salt = field("salt")
        val iv = field("iv")
        val data = field("data")
        require(salt.size == 16 && iv.size == 12 && data.size >= 16)
        val key = protect(password ?: throw PasswordRequired(), salt) as Key
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key.secret, GCMParameterSpec(128, iv))
        return Session(records(parse(cipher.doFinal(data)), latest), key)
    }

    private fun parse(bytes: ByteArray) =
        Json.parseToJsonElement(bytes.decodeToString(throwOnInvalidSequence = true)).jsonObject

    private fun records(data: JsonObject, latest: LocalDate?): History =
        data.entries.associate { (key, value) ->
            val date = LocalDate.parse(key)
            require(date.toString() == key && date >= earliestDate && date.year <= 9999)
            require(latest == null || date <= latest)
            val count = value.jsonPrimitive.int
            require(value == JsonPrimitive(count) && count in 1..MAX_COUNT)
            date to count
        }
}
