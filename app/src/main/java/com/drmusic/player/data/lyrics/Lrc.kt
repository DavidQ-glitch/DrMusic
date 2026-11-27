package com.drmusic.player.data.lyrics

/** Una línea de letra. [timeMs] = null si la letra no está sincronizada. */
data class LyricLine(val timeMs: Long?, val text: String)

data class Lyrics(val lines: List<LyricLine>, val source: Source) {
    enum class Source { LRC_FILE, EMBEDDED, IMPORTED }

    val synced: Boolean get() = lines.isNotEmpty() && lines.all { it.timeMs != null }

    /** Índice de la línea que corresponde a [positionMs] (−1 antes de la primera). */
    fun indexAt(positionMs: Long): Int {
        if (!synced) return -1
        var lo = 0
        var hi = lines.lastIndex
        var ans = -1
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            if (lines[mid].timeMs!! <= positionMs) { ans = mid; lo = mid + 1 } else hi = mid - 1
        }
        return ans
    }
}

/** Parser de .lrc: "[mm:ss.xx]texto", varias marcas por línea y la etiqueta [offset:±ms]. */
object Lrc {
    private val stamp = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val offsetTag = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
    private val metaTag = Regex("""^\[[a-zA-Z]+:.*]$""")

    fun parse(text: String, source: Lyrics.Source): Lyrics? {
        val clean = text.removePrefix(0xFEFF.toChar().toString()) // quita el BOM inicial
        val offset = offsetTag.find(clean)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val timed = mutableListOf<LyricLine>()
        val plain = mutableListOf<LyricLine>()
        clean.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@forEach
            val stamps = stamp.findAll(line).toList()
            if (stamps.isEmpty()) {
                if (!metaTag.matches(line)) plain += LyricLine(null, line)
                return@forEach
            }
            val lyric = line.substring(stamps.last().range.last + 1).trim()
            stamps.forEach { m ->
                val min = m.groupValues[1].toLong()
                val sec = m.groupValues[2].toLong()
                val frac = m.groupValues[3]
                val ms = when (frac.length) { 0 -> 0L; 1 -> frac.toLong() * 100; 2 -> frac.toLong() * 10; else -> frac.take(3).toLong() }
                timed += LyricLine((min * 60_000 + sec * 1000 + ms - offset).coerceAtLeast(0), lyric)
            }
        }
        return when {
            timed.isNotEmpty() -> Lyrics(timed.sortedBy { it.timeMs }, source)
            plain.isNotEmpty() -> Lyrics(plain, source)
            else -> null
        }
    }
}
