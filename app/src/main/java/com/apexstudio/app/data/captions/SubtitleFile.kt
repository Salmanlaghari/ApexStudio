// app/src/main/java/com/apexstudio/app/data/captions/SubtitleFile.kt
package com.apexstudio.app.data.captions


data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

enum class SubtitleFormat {
    SRT, VTT, ASS
}

object SubtitleFile {
    const val MAX_CUES = 5000
    const val MAX_TEXT_CHARS = 2_000_000

    fun parse(text: String): List<SubtitleCue> {
        if (text.isBlank()) throw IllegalArgumentException("Input text is blank")
        if (text.length > MAX_TEXT_CHARS) throw IllegalArgumentException("Input text exceeds MAX_TEXT_CHARS")

        val clean = text.removePrefix("\uFEFF")
        val format = detectFormat(clean)
        val cues = when (format) {
            SubtitleFormat.SRT -> parseSrt(clean)
            SubtitleFormat.VTT -> parseVtt(clean)
            SubtitleFormat.ASS -> parseAss(clean)
        }

        if (cues.isEmpty()) throw IllegalArgumentException("No valid cues found")
        if (cues.size > MAX_CUES) throw IllegalArgumentException("Number of cues exceeds MAX_CUES")

        val validated = cues.map { cue ->
            if (cue.startMs < 0 || cue.endMs < 0) throw IllegalArgumentException("Negative timestamp")
            if (cue.endMs <= cue.startMs) throw IllegalArgumentException("End time must be greater than start time")
            cue
        }.filter { it.text.isNotBlank() }
            .sortedWith(compareBy({ it.startMs }, { it.endMs }))

        if (validated.isEmpty()) throw IllegalArgumentException("All cues have empty text")
        return validated
    }

    fun write(cues: List<SubtitleCue>, format: SubtitleFormat): String {
        if (cues.isEmpty()) throw IllegalArgumentException("Cue list is empty")
        if (cues.size > MAX_CUES) throw IllegalArgumentException("Number of cues exceeds MAX_CUES")
        val sorted = cues.sortedWith(compareBy({ it.startMs }, { it.endMs }))
        for (cue in sorted) {
            if (cue.startMs < 0 || cue.endMs < 0) throw IllegalArgumentException("Negative timestamp")
            if (cue.endMs <= cue.startMs) throw IllegalArgumentException("End time must be greater than start time")
            if (cue.text.isBlank()) throw IllegalArgumentException("Cue text is blank")
        }

        return when (format) {
            SubtitleFormat.SRT -> writeSrt(sorted)
            SubtitleFormat.VTT -> writeVtt(sorted)
            SubtitleFormat.ASS -> writeAss(sorted)
        }
    }

    private fun detectFormat(text: String): SubtitleFormat {
        val trimmed = text.trim()
        if (trimmed.startsWith("\uFEFF")) {
            // BOM
            if (trimmed.substring(1).trimStart().startsWith("WEBVTT")) return SubtitleFormat.VTT
        } else if (trimmed.startsWith("WEBVTT")) {
            return SubtitleFormat.VTT
        }
        if (trimmed.contains("[Script Info]") && trimmed.contains("[Events]")) return SubtitleFormat.ASS
        return SubtitleFormat.SRT
    }

    // ----------------- SRT -----------------
    private fun parseSrt(text: String): List<SubtitleCue> {
        val blocks = text.split(Regex("(\r\n|\r|\n){2,}")).map { it.trim() }.filter { it.isNotEmpty() }
        val cues = mutableListOf<SubtitleCue>()
        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }.toList()
            if (lines.isEmpty()) continue
            var lineIdx = 0
            // optional index line
            if (lines[0].matches(Regex("^\\d+$"))) lineIdx++
            if (lineIdx >= lines.size) continue // pure index/blank block, skip
            val timeLine = lines[lineIdx]
            val timeMatch = Regex("^(\\d{1,2}:\\d{2}:\\d{2}(?:[.,]\\d{3})?|\\d{2}:\\d{2}(?:[.,]\\d{3})?)\\s*-->\\s*(\\d{1,2}:\\d{2}:\\d{2}(?:[.,]\\d{3})?|\\d{2}:\\d{2}(?:[.,]\\d{3})?)").find(timeLine)
            if (timeMatch == null) {
                throw IllegalArgumentException("Invalid SRT timing line: $timeLine")
            }
            val startMs = parseSrtTime(timeMatch.groupValues[1])
            val endMs = parseSrtTime(timeMatch.groupValues[2])
            val textLines = lines.drop(lineIdx + 1).joinToString("\n")
            val cleanText = stripSimpleHtmlTags(textLines).trim()
            cues.add(SubtitleCue(startMs, endMs, cleanText))
        }
        return cues
    }

    private fun parseSrtTime(timeStr: String): Long {
        // HH:MM:SS,mmm or MM:SS,mmm (with . or ,)
        val normalized = timeStr.replace(',', '.')
        val parts = normalized.split(':')
        var hours = 0L
        var minutes = 0L
        var seconds = 0L
        var millis = 0L
        if (parts.size == 3) {
            hours = parts[0].toLong()
            minutes = parts[1].toLong()
            val secParts = parts[2].split('.')
            seconds = secParts[0].toLong()
            millis = if (secParts.size > 1) (secParts[1] + "000").take(3).toLong() else 0L
        } else if (parts.size == 2) {
            minutes = parts[0].toLong()
            val secParts = parts[1].split('.')
            seconds = secParts[0].toLong()
            millis = if (secParts.size > 1) (secParts[1] + "000").take(3).toLong() else 0L
        } else {
            throw IllegalArgumentException("Invalid time format: $timeStr")
        }
        return ((hours * 60 + minutes) * 60 + seconds) * 1000 + millis
    }

    private fun formatSrtTime(ms: Long): String {
        val hours = ms / 3_600_000
        val minutes = (ms % 3_600_000) / 60_000
        val seconds = (ms % 60_000) / 1000
        val millis = ms % 1000
        return String.format("%02d:%02d:%02d,%03d", hours, minutes, seconds, millis)
    }

    private fun writeSrt(cues: List<SubtitleCue>): String {
        val sb = StringBuilder()
        for ((index, cue) in cues.withIndex()) {
            sb.append(index + 1).append('\n')
            sb.append(formatSrtTime(cue.startMs)).append(" --> ").append(formatSrtTime(cue.endMs)).append('\n')
            sb.append(cue.text).append("\n\n")
        }
        return sb.toString()
    }

    // ----------------- VTT -----------------
    private fun parseVtt(text: String): List<SubtitleCue> {
        val lines = text.trim().lines().map { it.trim() }.toList()
        if (lines.isEmpty() || !lines[0].startsWith("WEBVTT")) {
            throw IllegalArgumentException("Missing WEBVTT header")
        }
        val cues = mutableListOf<SubtitleCue>()
        var i = 1
        while (i < lines.size) {
            val line = lines[i]
            if (line.isEmpty()) { i++; continue }
            if (line.startsWith("NOTE") || line.startsWith("STYLE") || line.startsWith("REGION")) {
                // skip block until blank line
                i++
                while (i < lines.size && lines[i].isNotEmpty()) i++
                continue
            }
            // optional cue identifier
            var timeLine: String
            if (line.contains("-->")) {
                timeLine = line
            } else {
                i++
                if (i >= lines.size) break
                timeLine = lines[i]
                if (!timeLine.contains("-->")) {
                    throw IllegalArgumentException("Expected timing line after identifier")
                }
            }
            val timeMatch = Regex("^(\\d{1,2}:\\d{2}:\\d{2}(?:\\.\\d{3})?|\\d{2}:\\d{2}(?:\\.\\d{3})?)\\s*-->\\s*(\\d{1,2}:\\d{2}:\\d{2}(?:\\.\\d{3})?|\\d{2}:\\d{2}(?:\\.\\d{3})?)").find(timeLine)
            if (timeMatch == null) {
                throw IllegalArgumentException("Invalid VTT timing line: $timeLine")
            }
            val startMs = parseVttTime(timeMatch.groupValues[1])
            val endMs = parseVttTime(timeMatch.groupValues[2])
            i++
            val textLines = mutableListOf<String>()
            while (i < lines.size && lines[i].isNotEmpty()) {
                textLines.add(lines[i])
                i++
            }
            val rawText = textLines.joinToString("\n")
            val cleanText = processVttText(rawText).trim()
            cues.add(SubtitleCue(startMs, endMs, cleanText))
        }
        return cues
    }

    private fun parseVttTime(timeStr: String): Long {
        // HH:MM:SS.mmm or MM:SS.mmm
        val parts = timeStr.split(':')
        if (parts.size != 2 && parts.size != 3) throw IllegalArgumentException("Invalid VTT time: $timeStr")
        val hours = if (parts.size == 3) parts[0].toLong() else 0L
        val minutes = parts[parts.size - 2].toLong()
        val secParts = parts[parts.size - 1].split('.')
        val seconds = secParts[0].toLong()
        val millis = if (secParts.size > 1) (secParts[1] + "000").take(3).toLong() else 0L
        return ((hours * 60 + minutes) * 60 + seconds) * 1000 + millis
    }

    private fun formatVttTime(ms: Long): String {
        val hours = ms / 3_600_000
        val minutes = (ms % 3_600_000) / 60_000
        val seconds = (ms % 60_000) / 1000
        val millis = ms % 1000
        return String.format("%02d:%02d:%02d.%03d", hours, minutes, seconds, millis)
    }

    private fun processVttText(text: String): String {
        var result = text
        // Remove timestamp tags like <00:00:01.000>
        result = result.replace(Regex("<\\d{2}:\\d{2}:\\d{2}\\.\\d{3}>"), "")
        // Remove <c...> </c> <v ...> </v> and any other tags
        result = result.replace(Regex("<[^>]*>"), "")
        // Decode entities
        // Decode &amp; LAST: "&amp;lt;" is the literal text "&lt;",
        // not "<" (double-decode would corrupt round-trips).
        result = result.replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
        return result
    }

    private fun escapeVttText(text: String): String {
        return text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
    }

    private fun writeVtt(cues: List<SubtitleCue>): String {
        val sb = StringBuilder()
        sb.append("WEBVTT\n\n")
        for (cue in cues) {
            sb.append(formatVttTime(cue.startMs)).append(" --> ").append(formatVttTime(cue.endMs)).append('\n')
            sb.append(escapeVttText(cue.text)).append("\n\n")
        }
        return sb.toString()
    }

    // ----------------- ASS -----------------
    private fun parseAss(text: String): List<SubtitleCue> {
        val lines = text.lines().map { it.trim() }.toList()
        var inEvents = false
        var formatLine: String? = null
        val formatFields: MutableList<String> = mutableListOf()
        val cues = mutableListOf<SubtitleCue>()
        for (line in lines) {
            if (line.startsWith("[") && line.endsWith("]")) {
                inEvents = line.equals("[Events]", ignoreCase = true)
                continue
            }
            if (inEvents) {
                if (line.startsWith("Format:", ignoreCase = true)) {
                    formatLine = line.substringAfter(":").trim()
                    formatFields.addAll(formatLine.split(",").map { it.trim().lowercase() })
                    continue
                }
                if (line.startsWith("Dialogue:", ignoreCase = true)) {
                    if (formatFields.isEmpty()) throw IllegalArgumentException("ASS Format line not found before Dialogue")
                    val dialogue = line.substringAfter(":").trim()
                    val textIdx0 = formatFields.indexOf("text")
                    val parts = splitAssDialogue(dialogue, formatFields.size, textIdx0)
                    if (parts.size != formatFields.size) {
                        throw IllegalArgumentException("Dialogue field count mismatch")
                    }
                    val startIdx = formatFields.indexOf("start")
                    val endIdx = formatFields.indexOf("end")
                    val textIdx = formatFields.indexOf("text")
                    if (startIdx < 0 || endIdx < 0 || textIdx < 0) {
                        throw IllegalArgumentException("Format missing Start, End, or Text")
                    }
                    val startMs = parseAssTime(parts[startIdx])
                    val endMs = parseAssTime(parts[endIdx])
                    val rawText = parts[textIdx]
                    val cleanText = processAssText(rawText).trim()
                    cues.add(SubtitleCue(startMs, endMs, cleanText))
                }
            }
        }
        if (cues.isEmpty()) throw IllegalArgumentException("No valid ASS cues found")
        return cues
    }

    private fun splitAssDialogue(line: String, expectedFields: Int, textIdx: Int): List<String> {
        // Commas inside {...} override blocks are not field separators.
        // Extra commas beyond the field count belong to the Text field,
        // wherever Format placed it.
        val raw = mutableListOf<String>()
        var current = StringBuilder()
        var inBrace = false
        for (c in line) {
            if (c == '{') inBrace = true
            else if (c == '}') inBrace = false
            if (c == ',' && !inBrace) {
                raw.add(current.toString().trim())
                current = StringBuilder()
            } else {
                current.append(c)
            }
        }
        raw.add(current.toString().trim())
        if (raw.size <= expectedFields) return raw
        val extra = raw.size - expectedFields
        val mergeStart = if (textIdx in 0 until expectedFields) textIdx else expectedFields - 1
        val merged = raw.subList(mergeStart, mergeStart + extra + 1).joinToString(",")
        return raw.subList(0, mergeStart) + merged + raw.subList(mergeStart + extra + 1, raw.size)
    }

    private fun parseAssTime(timeStr: String): Long {
        // H:MM:SS.cc (centiseconds)
        val parts = timeStr.split(':')
        if (parts.size != 3) throw IllegalArgumentException("Invalid ASS time: $timeStr")
        val hours = parts[0].toLong()
        val minutes = parts[1].toLong()
        val secParts = parts[2].split('.')
        val seconds = secParts[0].toLong()
        val centis = (secParts[1] + "00").take(2).toLong()
        return ((hours * 60 + minutes) * 60 + seconds) * 1000 + centis * 10
    }

    private fun formatAssTime(ms: Long): String {
        val hours = ms / 3_600_000
        val minutes = (ms % 3_600_000) / 60_000
        val seconds = (ms % 60_000) / 1000
        val centis = (ms % 1000) / 10
        return String.format("%d:%02d:%02d.%02d", hours, minutes, seconds, centis)
    }

    private fun processAssText(text: String): String {
        var result = text
        // Replace \N and \n with newline
        result = result.replace("\\N", "\n").replace("\\n", "\n")
        // Strip override blocks {...}
        result = result.replace(Regex("\\{[^}]*\\}"), "")
        // Replace \h with space
        result = result.replace("\\h", " ")
        return result
    }

    private fun writeAss(cues: List<SubtitleCue>): String {
        val sb = StringBuilder()
        sb.append("[Script Info]\n")
        sb.append("Title: ApexStudio captions\n")
        sb.append("ScriptType: v4.00+\n")
        sb.append("WrapStyle: 0\n")
        sb.append("ScaledBorderAndShadow: yes\n")
        sb.append("YCbCr Matrix: None\n\n")
        sb.append("[V4+ Styles]\n")
        sb.append("Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding\n")
        sb.append("Style: Default,Arial,20,&H00FFFFFF,&H000000FF,&H00000000,&H00000000,0,0,0,0,100,100,0,0,1,2,0,2,10,10,10,1\n\n")
        sb.append("[Events]\n")
        sb.append("Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n")
        for (cue in cues) {
            sb.append("Dialogue: 0,")
            sb.append(formatAssTime(cue.startMs)).append(',')
            sb.append(formatAssTime(cue.endMs)).append(',')
            sb.append("Default,,0000,0000,0000,,")
            // Escape text: replace newlines with \N, remove braces
            var text = cue.text.replace("\n", "\\N")
            text = text.replace(Regex("\\{.*?\\}"), "") // remove any braces
            sb.append(text).append('\n')
        }
        return sb.toString()
    }

    private fun stripSimpleHtmlTags(text: String): String {
        // Remove tags like <i>, </b>, <font ...>, etc.
        return text.replace(Regex("<[^>]*>"), "")
    }
}
