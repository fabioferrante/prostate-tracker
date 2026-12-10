package com.prostatetracker.core.database

import java.security.SecureRandom
import java.util.UUID

/**
 * Gerador RFC 9562 de UUID v7 ordenável cronologicamente (48-bit Unix epoch ms + versão 7 + variante RFC 4122).
 * Evita colisões offline multi-dispositivo e minimiza fragmentação de índices B-Tree no SQLite.
 */
object UuidV7Generator {

    private val secureRandom = SecureRandom()

    fun generate(timestampMs: Long = System.currentTimeMillis()): String {
        require(timestampMs >= 0L) { "timestampMs must be non-negative" }
        val randomBytes = ByteArray(10)
        secureRandom.nextBytes(randomBytes)

        val ts48 = timestampMs and 0x0000_FFFF_FFFF_FFFFL
        val randA = (((randomBytes[0].toInt() and 0x0F) shl 8) or (randomBytes[1].toInt() and 0xFF)).toLong()

        // MSB: 48-bit timestamp | 4-bit version (0111 = 7) | 12-bit rand_a
        val msb = (ts48 shl 16) or (0x7L shl 12) or randA

        // LSB: 2-bit variant (10 = RFC 4122) | 62-bit rand_b
        var lsb = 0L
        for (i in 2 until 10) {
            lsb = (lsb shl 8) or (randomBytes[i].toInt() and 0xFF).toLong()
        }
        lsb = (lsb and 0x3FFF_FFFF_FFFF_FFFFL) or Long.MIN_VALUE

        return UUID(msb, lsb).toString()
    }

    /**
     * Extrai o timestamp Unix (ms) embutido nos 48 bits mais significativos de um UUID v7 válido.
     */
    fun extractTimestampMs(uuidString: String): Long {
        val uuid = UUID.fromString(uuidString)
        require(uuid.version() == 7) { "UUID is not version 7: version=${uuid.version()}" }
        return uuid.mostSignificantBits ushr 16
    }
}
