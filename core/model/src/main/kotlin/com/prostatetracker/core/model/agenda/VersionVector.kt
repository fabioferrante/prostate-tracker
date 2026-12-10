package com.prostatetracker.core.model.agenda

/**
 * Relação de ordem causal formal (Lamport/Fidge/Mattern) entre dois [VersionVector]s.
 */
enum class VersionVectorRelation {
    /** Este vetor é estritamente anterior ao outro ($V_L < V_R$; o outro domina causalmente). */
    BEFORE,

    /** Este vetor é estritamente posterior ao outro ($V_L > V_R$; este domina causalmente). */
    AFTER,

    /** Ambos os vetores são idênticos ($V_L = V_R$). */
    EQUAL,

    /** Os vetores divergiram sem ancestralidade comum ($V_L \parallel V_R$). */
    CONCURRENT,
}

/**
 * Exceção lançada quando um [VersionVector] excede o teto de [VersionVector.MAX_ENTRIES] entradas.
 *
 * Garantia G2 (Bloco B.3.2): o limite nunca poda nem descarta entradas válidas; operações
 * que excederem 64 entradas são bloqueadas explicitamente com erro.
 */
class VersionVectorLimitExceededException(
    val actualSize: Int,
    val maxEntries: Int = VersionVector.MAX_ENTRIES,
) : IllegalStateException(
    "VersionVector exceeded maximum allowed entries ($actualSize > $maxEntries); refusing to truncate or drop entries",
)

/**
 * Vetor de versão causal 100% JVM puro aplicado exclusivamente a `AgendaEvent` (Bloco B.3.2 — G2).
 */
data class VersionVector(
    val entries: Map<String, Long> = emptyMap(),
) {
    init {
        if (entries.size > MAX_ENTRIES) {
            throw VersionVectorLimitExceededException(actualSize = entries.size, maxEntries = MAX_ENTRIES)
        }
        for ((deviceId, counter) in entries) {
            require(deviceId.isNotBlank()) { "VersionVector deviceId key must not be blank" }
            require(counter > 0L) { "VersionVector counter for device '$deviceId' must be > 0, was $counter" }
        }
    }

    val isEmpty: Boolean
        get() = entries.isEmpty()

    val isNotEmpty: Boolean
        get() = entries.isNotEmpty()

    val size: Int
        get() = entries.size

    /**
     * Incrementa exclusivamente o contador lógico do [deviceId] informado.
     * Lança [VersionVectorLimitExceededException] se adicionar novo dispositivo exceder [MAX_ENTRIES].
     */
    fun increment(deviceId: String): VersionVector {
        require(deviceId.isNotBlank()) { "deviceId must not be blank when incrementing VersionVector" }
        val current = entries[deviceId] ?: 0L
        if (current == 0L && entries.size >= MAX_ENTRIES) {
            throw VersionVectorLimitExceededException(actualSize = entries.size + 1, maxEntries = MAX_ENTRIES)
        }
        require(current < Long.MAX_VALUE) { "VersionVector counter overflow for device '$deviceId'" }
        val updated = LinkedHashMap<String, Long>(entries.size + 1)
        updated.putAll(entries)
        updated[deviceId] = current + 1L
        return VersionVector(updated)
    }

    /**
     * Compara este vetor (`this` = $V_L$) contra [other] ($V_R$) na ordem parcial causal.
     */
    fun compareToCausal(other: VersionVector): VersionVectorRelation {
        val allKeys = LinkedHashSet<String>(entries.size + other.entries.size)
        allKeys.addAll(entries.keys)
        allKeys.addAll(other.entries.keys)

        var localGreater = false
        var remoteGreater = false

        for (key in allKeys) {
            val localVal = entries[key] ?: 0L
            val remoteVal = other.entries[key] ?: 0L
            if (localVal > remoteVal) {
                localGreater = true
            } else if (remoteVal > localVal) {
                remoteGreater = true
            }
            if (localGreater && remoteGreater) {
                return VersionVectorRelation.CONCURRENT
            }
        }

        return when {
            !localGreater && !remoteGreater -> VersionVectorRelation.EQUAL
            localGreater -> VersionVectorRelation.AFTER
            else -> VersionVectorRelation.BEFORE
        }
    }

    /**
     * Calcula o supremo (máximo elemento a elemento) entre este vetor e [other].
     * Lança [VersionVectorLimitExceededException] se a união exceder [MAX_ENTRIES] sem descartar entradas.
     */
    fun join(other: VersionVector): VersionVector {
        val merged = LinkedHashMap<String, Long>(entries.size + other.entries.size)
        for ((key, value) in entries) {
            merged[key] = value
        }
        for ((key, value) in other.entries) {
            val existing = merged[key]
            if (existing == null || value > existing) {
                merged[key] = value
            }
        }
        if (merged.size > MAX_ENTRIES) {
            throw VersionVectorLimitExceededException(actualSize = merged.size, maxEntries = MAX_ENTRIES)
        }
        return VersionVector(merged)
    }

    /**
     * Serializa o vetor em JSON canônico determinístico com chaves ordenadas lexicograficamente
     * e escape JSON completo, sem dependências externas.
     */
    fun toCanonicalJson(): String {
        if (entries.isEmpty()) return "{}"
        val sortedKeys = entries.keys.sorted()
        return buildString {
            append('{')
            sortedKeys.forEachIndexed { index, key ->
                if (index > 0) append(',')
                appendJsonEscapedString(this, key)
                append(':')
                append(entries.getValue(key))
            }
            append('}')
        }
    }

    companion object {
        const val MAX_ENTRIES: Int = 64

        val EMPTY: VersionVector = VersionVector(emptyMap())

        fun of(entries: Map<String, Long>): VersionVector =
            if (entries.isEmpty()) EMPTY else VersionVector(LinkedHashMap(entries))

        /**
         * Desserializa um objeto JSON `{"deviceId": counter, ...}` em [VersionVector].
         * Rejeita estritamente JSON malformado, chaves vazias ou duplicadas, valores `<= 0`
         * e vetores com mais de [MAX_ENTRIES] entradas (lançando [VersionVectorLimitExceededException]).
         */
        fun fromJson(raw: String): VersionVector {
            val parser = StrictJsonObjectParser(raw)
            val parsed = parser.parseObject()
            if (parsed.size > MAX_ENTRIES) {
                throw VersionVectorLimitExceededException(actualSize = parsed.size, maxEntries = MAX_ENTRIES)
            }
            return of(parsed)
        }

        private fun appendJsonEscapedString(sb: StringBuilder, value: String) {
            sb.append('"')
            for (ch in value) {
                when (ch) {
                    '"' -> sb.append("\\\"")
                    '\\' -> sb.append("\\\\")
                    '\b' -> sb.append("\\b")
                    '\u000C' -> sb.append("\\f")
                    '\n' -> sb.append("\\n")
                    '\r' -> sb.append("\\r")
                    '\t' -> sb.append("\\t")
                    else -> {
                        if (ch.code < 0x20) {
                            sb.append(String.format("\\u%04x", ch.code))
                        } else {
                            sb.append(ch)
                        }
                    }
                }
            }
            sb.append('"')
        }
    }

    private class StrictJsonObjectParser(
        private val input: String,
    ) {
        private var pos: Int = 0

        fun parseObject(): Map<String, Long> {
            skipWhitespace()
            if (pos >= input.length || input[pos] != '{') {
                throw IllegalArgumentException("VersionVector JSON must start with '{'")
            }
            pos++ // consume '{'
            skipWhitespace()

            val result = LinkedHashMap<String, Long>()
            if (pos < input.length && input[pos] == '}') {
                pos++ // consume '}'
                skipWhitespace()
                if (pos != input.length) {
                    throw IllegalArgumentException("Unexpected trailing content in VersionVector JSON")
                }
                return result
            }

            while (true) {
                skipWhitespace()
                val key = parseString()
                if (key.isBlank()) {
                    throw IllegalArgumentException("VersionVector JSON key must not be blank")
                }
                if (result.containsKey(key)) {
                    throw IllegalArgumentException("Duplicate deviceId key '$key' in VersionVector JSON")
                }

                skipWhitespace()
                if (pos >= input.length || input[pos] != ':') {
                    throw IllegalArgumentException("Expected ':' after key in VersionVector JSON at index $pos")
                }
                pos++ // consume ':'

                skipWhitespace()
                val value = parsePositiveLong()
                result[key] = value
                if (result.size > MAX_ENTRIES) {
                    throw VersionVectorLimitExceededException(actualSize = result.size, maxEntries = MAX_ENTRIES)
                }

                skipWhitespace()
                if (pos >= input.length) {
                    throw IllegalArgumentException("Unterminated VersionVector JSON object")
                }
                when (input[pos]) {
                    ',' -> {
                        pos++ // consume ','
                    }
                    '}' -> {
                        pos++ // consume '}'
                        skipWhitespace()
                        if (pos != input.length) {
                            throw IllegalArgumentException("Unexpected trailing content in VersionVector JSON")
                        }
                        return result
                    }
                    else -> throw IllegalArgumentException(
                        "Expected ',' or '}' in VersionVector JSON at index $pos, found '${input[pos]}'",
                    )
                }
            }
        }

        private fun parseString(): String {
            if (pos >= input.length || input[pos] != '"') {
                throw IllegalArgumentException("Expected '\"' for string key at index $pos")
            }
            pos++ // consume opening '"'
            val sb = StringBuilder()
            while (pos < input.length) {
                val ch = input[pos++]
                when {
                    ch == '"' -> return sb.toString()
                    ch == '\\' -> {
                        if (pos >= input.length) {
                            throw IllegalArgumentException("Incomplete escape sequence in VersionVector JSON")
                        }
                        val esc = input[pos++]
                        when (esc) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > input.length) {
                                    throw IllegalArgumentException("Incomplete unicode escape in VersionVector JSON")
                                }
                                val hex = input.substring(pos, pos + 4)
                                val codePoint = hex.toIntOrNull(16)
                                    ?: throw IllegalArgumentException("Invalid unicode escape '\\u$hex'")
                                sb.append(codePoint.toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Invalid escape character '\\$esc' in VersionVector JSON")
                        }
                    }
                    ch.code < 0x20 -> {
                        throw IllegalArgumentException("Unescaped control character in VersionVector JSON string")
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated string in VersionVector JSON")
        }

        private fun parsePositiveLong(): Long {
            val start = pos
            if (pos < input.length && input[pos] == '-') {
                throw IllegalArgumentException("VersionVector counter must be strictly positive at index $pos")
            }
            while (pos < input.length && input[pos] in '0'..'9') {
                pos++
            }
            if (pos == start) {
                throw IllegalArgumentException("Expected positive integer counter at index $pos")
            }
            if (pos < input.length && (input[pos] == '.' || input[pos] == 'e' || input[pos] == 'E')) {
                throw IllegalArgumentException("Floating-point values are not allowed in VersionVector JSON")
            }
            val token = input.substring(start, pos)
            if (token.length > 1 && token.startsWith('0')) {
                throw IllegalArgumentException("Leading zeros are not allowed in VersionVector JSON numbers")
            }
            val value = token.toLongOrNull()
                ?: throw IllegalArgumentException("Invalid Long counter '$token' in VersionVector JSON")
            if (value <= 0L) {
                throw IllegalArgumentException("VersionVector counter must be > 0, was $value")
            }
            return value
        }

        private fun skipWhitespace() {
            while (pos < input.length && (input[pos] == ' ' || input[pos] == '\t' || input[pos] == '\n' || input[pos] == '\r')) {
                pos++
            }
        }
    }
}
