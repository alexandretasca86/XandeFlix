package com.processoagil.jellystream.domain.model

/** Uma legenda (intervalo de tempo + texto), em milissegundos. */
data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String,
)

private val TIME = Regex(
    """(\d{1,2}:\d{2}:\d{2}[.,]\d{1,3}|\d{1,2}:\d{2}[.,]\d{1,3})\s*-->\s*""" +
        """(\d{1,2}:\d{2}:\d{2}[.,]\d{1,3}|\d{1,2}:\d{2}[.,]\d{1,3})""",
)
private val TAG = Regex("<[^>]*>")

/** Converte "HH:MM:SS.mmm" ou "MM:SS.mmm" em milissegundos. */
private fun parseTimestamp(s: String): Long {
    val parts = s.replace(',', '.').split(":")
    return when (parts.size) {
        3 -> parts[0].toLong() * 3_600_000 + parts[1].toLong() * 60_000 + (parts[2].toDouble() * 1000).toLong()
        2 -> parts[0].toLong() * 60_000 + (parts[1].toDouble() * 1000).toLong()
        else -> 0L
    }
}

/** Faz o parse de uma legenda WebVTT (entregue pelo Jellyfin) em uma lista de [SubtitleCue]. */
fun parseVtt(content: String): List<SubtitleCue> {
    val lines = content.replace("\r\n", "\n").replace('\r', '\n').split('\n')
    val cues = mutableListOf<SubtitleCue>()
    var i = 0
    while (i < lines.size) {
        val match = TIME.find(lines[i])
        if (match == null) {
            i++
            continue
        }
        val start = parseTimestamp(match.groupValues[1])
        val end = parseTimestamp(match.groupValues[2])
        i++
        val text = StringBuilder()
        while (i < lines.size && lines[i].isNotBlank()) {
            if (text.isNotEmpty()) text.append('\n')
            text.append(TAG.replace(lines[i], "").trim())
            i++
        }
        if (text.isNotBlank()) cues.add(SubtitleCue(start, end, text.toString()))
    }
    return cues
}
