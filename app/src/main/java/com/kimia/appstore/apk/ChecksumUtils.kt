package com.kimia.appstore.apk

import java.io.File
import java.security.MessageDigest

object ChecksumUtils {
    private val sha256Pattern = Regex("^[0-9a-fA-F]{64}$")

    fun isSha256(value: String?): Boolean = value != null && sha256Pattern.matches(value)

    fun sha256(bytes: ByteArray): String = digest(MessageDigest.getInstance("SHA-256").digest(bytes))

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (read > 0) digest.update(buffer, 0, read)
            }
        }
        return digest(digest.digest())
    }

    private fun digest(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }
}
