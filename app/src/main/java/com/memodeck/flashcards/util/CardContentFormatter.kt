package com.memodeck.flashcards.util

import androidx.compose.ui.text.AnnotatedString
import androidx.core.text.HtmlCompat
import java.io.File

object CardContentFormatter {

    fun toDisplayAnnotatedString(
        rawHtml: String,
        isFront: Boolean = true,
        revealCloze: Boolean = false
    ): AnnotatedString {
        var processed = rawHtml

        val clozeRegex = Regex("""\{\{c\d+::(.*?)(?:::(.*?))?\}\}""")
        processed = clozeRegex.replace(processed) { match ->
            val answer = match.groupValues[1]
            val hint = match.groupValues.getOrNull(2)?.takeIf { it.isNotBlank() }
            if (revealCloze || !isFront) {
                "[$answer]"
            } else {
                if (hint != null) "[... $hint ...]" else "[...]"
            }
        }

        processed = processed.replace(Regex("""\[sound:[^\]]+\]"""), "").trim()
        processed = processed.replace(Regex("""<img[^>]*>""", RegexOption.IGNORE_CASE), "").trim()

        if (processed.isBlank()) {
            return AnnotatedString(if (isFront) "(See media)" else "(No additional answer text)")
        }

        val spanned = HtmlCompat.fromHtml(processed, HtmlCompat.FROM_HTML_MODE_COMPACT)
        return AnnotatedString(spanned.toString().trim())
    }

    fun extractImageFiles(context: File, rawHtml: String, mediaFilesCsv: String): List<File> {
        val candidates = mutableSetOf<String>()

        val imgRegex = Regex("""src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        imgRegex.findAll(rawHtml).forEach { match ->
            candidates.add(File(match.groupValues[1]).name)
        }

        if (mediaFilesCsv.isNotBlank()) {
            mediaFilesCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach {
                candidates.add(File(it).name)
            }
        }

        val imageExtensions = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")
        return candidates.mapNotNull { fileName ->
            val ext = fileName.substringAfterLast('.', "").lowercase()
            if (ext in imageExtensions) {
                val f = File(context, fileName)
                if (f.exists() && f.isFile) f else null
            } else null
        }
    }

    fun extractAudioFiles(context: File, rawHtml: String, mediaFilesCsv: String): List<File> {
        val candidates = mutableSetOf<String>()

        val soundRegex = Regex("""\[sound:([^\]]+)\]""")
        soundRegex.findAll(rawHtml).forEach { match ->
            candidates.add(File(match.groupValues[1]).name)
        }

        if (mediaFilesCsv.isNotBlank()) {
            mediaFilesCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach {
                candidates.add(File(it).name)
            }
        }

        val audioExtensions = setOf("mp3", "ogg", "wav", "m4a", "aac", "flac")
        return candidates.mapNotNull { fileName ->
            val ext = fileName.substringAfterLast('.', "").lowercase()
            if (ext in audioExtensions) {
                val f = File(context, fileName)
                if (f.exists() && f.isFile) f else null
            } else null
        }
    }
}
