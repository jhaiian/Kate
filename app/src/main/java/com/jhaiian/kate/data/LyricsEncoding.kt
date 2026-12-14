package com.jhaiian.kate.data

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

object LyricsEncoding {
    private const val SAMPLE_BYTES = 4096
    private const val UTF16_ZERO_RATIO = 0.3
    private const val LATIN_TRAIL_RATIO = 0.8
    private const val WIDE_TRAIL_RATIO = 0.9
    private const val HANGUL_RATIO = 0.9
    private const val KANA_RATIO = 0.2
    private const val WIDE_TRAIL_MIN = 0xA1

    private val Windows1252: Charset = Charset.forName("windows-1252")

    private class TrailStats(val pairs: Int, val asciiTrails: Int, val wideTrails: Int)

    fun decode(bytes: ByteArray): String {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        utf16WithoutBom(bytes)?.let { return it }
        strict(bytes, Charsets.UTF_8)?.let { return it }
        return legacy(bytes)
    }

    private fun utf16WithoutBom(bytes: ByteArray): String? {
        val sample = minOf(bytes.size, SAMPLE_BYTES) and 1.inv()
        if (sample < 4) return null
        var evenZeros = 0
        var oddZeros = 0
        for (index in 0 until sample) {
            if (bytes[index].toInt() != 0) continue
            if (index and 1 == 0) evenZeros++ else oddZeros++
        }
        val threshold = sample / 2 * UTF16_ZERO_RATIO
        return when {
            oddZeros >= threshold && evenZeros * 4 < oddZeros -> String(bytes, Charsets.UTF_16LE)
            evenZeros >= threshold && oddZeros * 4 < evenZeros -> String(bytes, Charsets.UTF_16BE)
            else -> null
        }
    }

    private fun legacy(bytes: ByteArray): String {
        val stats = trailStats(bytes)
        if (stats.pairs == 0 || stats.asciiTrails >= stats.pairs * LATIN_TRAIL_RATIO) return String(bytes, Windows1252)
        decodeAs(bytes, "EUC-KR")?.takeIf { share(it, ::isHangul) >= HANGUL_RATIO }?.let { return it }
        decodeAs(bytes, "Shift_JIS")?.takeIf { share(it, ::isKana) >= KANA_RATIO }?.let { return it }
        val wide = stats.wideTrails >= stats.pairs * WIDE_TRAIL_RATIO
        val chinese = if (wide) listOf("GB18030", "Big5") else listOf("Big5", "GB18030")
        return chinese.firstNotNullOfOrNull { decodeAs(bytes, it) } ?: String(bytes, Windows1252)
    }

    private fun trailStats(bytes: ByteArray): TrailStats {
        var pairs = 0
        var ascii = 0
        var wide = 0
        var index = 0
        while (index < bytes.size) {
            if (bytes[index] >= 0) {
                index++
                continue
            }
            pairs++
            val trail = if (index + 1 < bytes.size) bytes[index + 1].toInt() and 0xFF else 0
            if (trail < 0x80) ascii++ else if (trail >= WIDE_TRAIL_MIN) wide++
            index += 2
        }
        return TrailStats(pairs, ascii, wide)
    }

    private fun decodeAs(bytes: ByteArray, name: String): String? =
        runCatching { strict(bytes, Charset.forName(name)) }.getOrNull()

    private fun strict(bytes: ByteArray, charset: Charset): String? = try {
        charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (e: CharacterCodingException) {
        null
    }

    private fun share(text: String, matches: (Char) -> Boolean): Double {
        val nonAscii = text.count { it.code >= 0x80 }
        if (nonAscii == 0) return 0.0
        return text.count(matches).toDouble() / nonAscii
    }

    private fun isHangul(char: Char): Boolean = char in '가'..'힣'

    private fun isKana(char: Char): Boolean = char in '぀'..'ヿ'
}
