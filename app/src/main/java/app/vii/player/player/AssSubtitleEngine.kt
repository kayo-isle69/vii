package app.vii.player.player

import app.vii.player.data.model.SubtitleFormat

data class StyledCue(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val alignment: Int = 2, // ASS numpad alignment: 1-3 bottom, 4-6 middle, 7-9 top
    val italic: Boolean = false,
    val bold: Boolean = false,
    val colorArgb: Long? = null,
)

/**
 * In-app ASS/SSA, SRT, and WebVTT subtitle parser & timed cue engine.
 * Supports anime ASS styling (alignment tags, bold/italic, BGR colors, line breaks)
 * and user delay offsets without requiring any external player app.
 */
object AssSubtitleEngine {
    private val assColorRegex = Regex("""&H([0-9A-Fa-f]{6,8})&?""")
    private val overrideBlockRegex = Regex("""\{([^}]*)\}""")
    private val htmlTagRegex = Regex("""<[^>]+>""")

    fun parse(content: String, format: SubtitleFormat): List<StyledCue> = when (format) {
        SubtitleFormat.ASS, SubtitleFormat.SSA -> parseAss(content)
        SubtitleFormat.SRT, SubtitleFormat.VTT -> parseSrtOrVtt(content)
    }.sortedBy { it.startMs }

    fun activeCuesAt(
        cues: List<StyledCue>,
        positionMs: Long,
        delayMs: Long = 0L,
    ): List<StyledCue> {
        val shifted = positionMs - delayMs
        return cues.filter { shifted in it.startMs..it.endMs }
    }

    private fun parseAss(content: String): List<StyledCue> {
        val styleColors = mutableMapOf<String, Long>()
        val styleAlignments = mutableMapOf<String, Int>()
        val styleBold = mutableMapOf<String, Boolean>()
        val styleItalic = mutableMapOf<String, Boolean>()

        var section = ""
        var styleFields: List<String> = emptyList()
        var eventFields: List<String> = emptyList()
        val cues = mutableListOf<StyledCue>()

        for (rawLine in content.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith(";")) continue
            if (line.startsWith("[") && line.endsWith("]")) {
                section = line.lowercase()
                continue
            }
            when {
                section.contains("styles") && line.startsWith("Format:", true) -> {
                    styleFields = line.substringAfter(":").split(",").map { it.trim().lowercase() }
                }
                section.contains("styles") && line.startsWith("Style:", true) -> {
                    val values = line.substringAfter(":").split(",").map { it.trim() }
                    val nameIdx = styleFields.indexOf("name").takeIf { it >= 0 } ?: 0
                    val colorIdx = styleFields.indexOf("primarycolour")
                    val alignIdx = styleFields.indexOf("alignment")
                    val boldIdx = styleFields.indexOf("bold")
                    val italicIdx = styleFields.indexOf("italic")
                    val name = values.getOrNull(nameIdx) ?: continue
                    colorIdx.takeIf { it >= 0 }?.let { values.getOrNull(it) }?.let { c ->
                        parseAssColorToArgb(c)?.let { styleColors[name] = it }
                    }
                    alignIdx.takeIf { it >= 0 }?.let { values.getOrNull(it)?.toIntOrNull() }?.let {
                        styleAlignments[name] = it
                    }
                    boldIdx.takeIf { it >= 0 }?.let { values.getOrNull(it) }?.let {
                        styleBold[name] = it == "-1" || it == "1"
                    }
                    italicIdx.takeIf { it >= 0 }?.let { values.getOrNull(it) }?.let {
                        styleItalic[name] = it == "-1" || it == "1"
                    }
                }
                section == "[events]" && line.startsWith("Format:", true) -> {
                    eventFields = line.substringAfter(":").split(",").map { it.trim().lowercase() }
                }
                section == "[events]" && line.startsWith("Dialogue:", true) -> {
                    val fieldsCount = eventFields.size.takeIf { it > 0 } ?: 10
                    val parts = line.substringAfter(":").split(",", limit = fieldsCount)
                    val startIdx = eventFields.indexOf("start").takeIf { it >= 0 } ?: 1
                    val endIdx = eventFields.indexOf("end").takeIf { it >= 0 } ?: 2
                    val styleIdx = eventFields.indexOf("style").takeIf { it >= 0 } ?: 3
                    val textIdx = eventFields.indexOf("text").takeIf { it >= 0 } ?: (fieldsCount - 1)

                    val startMs = parseAssTimestamp(parts.getOrNull(startIdx).orEmpty()) ?: continue
                    val endMs = parseAssTimestamp(parts.getOrNull(endIdx).orEmpty()) ?: continue
                    val styleName = parts.getOrNull(styleIdx)?.trim().orEmpty()
                    val rawText = parts.getOrNull(textIdx).orEmpty()

                    var align = styleAlignments[styleName] ?: 2
                    var italic = styleItalic[styleName] ?: false
                    var bold = styleBold[styleName] ?: false
                    var color = styleColors[styleName]

                    overrideBlockRegex.findAll(rawText).forEach { match ->
                        val tags = match.groupValues[1]
                        Regex("""\\an([1-9])""").find(tags)?.groupValues?.get(1)?.toIntOrNull()?.let { align = it }
                        if (tags.contains("\\i1")) italic = true
                        if (tags.contains("\\b1")) bold = true
                        Regex("""\\1?c(&H[0-9A-Fa-f]{6,8}&?)""").find(tags)?.groupValues?.get(1)?.let { c ->
                            parseAssColorToArgb(c)?.let { color = it }
                        }
                    }

                    val cleanText = overrideBlockRegex.replace(rawText, "")
                        .replace("\\N", "\n")
                        .replace("\\n", "\n")
                        .replace("\\h", " ")
                        .trim()

                    if (cleanText.isNotEmpty() && endMs > startMs) {
                        cues += StyledCue(
                            startMs = startMs,
                            endMs = endMs,
                            text = cleanText,
                            alignment = align,
                            italic = italic,
                            bold = bold,
                            colorArgb = color,
                        )
                    }
                }
            }
        }
        return cues
    }

    private fun parseSrtOrVtt(content: String): List<StyledCue> {
        val normalized = content.replace("\r\n", "\n").removePrefix("\uFEFF")
        val blocks = normalized.split(Regex("\n{2,}"))
        val cues = mutableListOf<StyledCue>()

        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty() || lines.first().startsWith("WEBVTT", true)) continue
            val timeLineIdx = lines.indexOfFirst { it.contains("-->") }
            if (timeLineIdx < 0) continue

            val times = lines[timeLineIdx].split("-->")
            val startMs = parseSrtTimestamp(times.getOrNull(0).orEmpty()) ?: continue
            val endMs = parseSrtTimestamp(times.getOrNull(1).orEmpty().trim().substringBefore(" ")) ?: continue
            val textLines = lines.drop(timeLineIdx + 1)
            val joined = textLines.joinToString("\n")
            val italic = joined.contains("<i>", true)
            val bold = joined.contains("<b>", true)
            val clean = htmlTagRegex.replace(joined, "").trim()
            if (clean.isNotEmpty() && endMs > startMs) {
                cues += StyledCue(
                    startMs = startMs,
                    endMs = endMs,
                    text = clean,
                    alignment = 2,
                    italic = italic,
                    bold = bold,
                )
            }
        }
        return cues
    }

    internal fun parseAssColorToArgb(raw: String): Long? {
        val hex = assColorRegex.find(raw)?.groupValues?.get(1) ?: return null
        val padded = hex.padStart(8, '0')
        // ASS colors are AABBGGRR where AA is inverted transparency (00 = opaque, FF = transparent).
        val invAlpha = padded.substring(0, 2).toIntOrNull(16) ?: 0
        val blue = padded.substring(2, 4).toIntOrNull(16) ?: return null
        val green = padded.substring(4, 6).toIntOrNull(16) ?: return null
        val red = padded.substring(6, 8).toIntOrNull(16) ?: return null
        val alpha = (255 - invAlpha).coerceIn(0, 255)
        return (alpha.toLong() shl 24) or (red.toLong() shl 16) or (green.toLong() shl 8) or blue.toLong()
    }

    private fun parseAssTimestamp(raw: String): Long? {
        val parts = raw.trim().split(":")
        if (parts.size != 3) return null
        val h = parts[0].toLongOrNull() ?: return null
        val m = parts[1].toLongOrNull() ?: return null
        val secParts = parts[2].split(".")
        val s = secParts.getOrNull(0)?.toLongOrNull() ?: return null
        val cs = secParts.getOrNull(1)?.padEnd(2, '0')?.take(2)?.toLongOrNull() ?: 0L
        return ((h * 3600 + m * 60 + s) * 1000) + (cs * 10)
    }

    private fun parseSrtTimestamp(raw: String): Long? {
        val clean = raw.trim().replace(",", ".")
        val parts = clean.split(":")
        val (h, m, secStr) = when (parts.size) {
            3 -> Triple(parts[0].toLongOrNull() ?: return null, parts[1].toLongOrNull() ?: return null, parts[2])
            2 -> Triple(0L, parts[0].toLongOrNull() ?: return null, parts[1])
            else -> return null
        }
        val secParts = secStr.split(".")
        val s = secParts.getOrNull(0)?.toLongOrNull() ?: return null
        val ms = secParts.getOrNull(1)?.padEnd(3, '0')?.take(3)?.toLongOrNull() ?: 0L
        return ((h * 3600 + m * 60 + s) * 1000) + ms
    }
}
