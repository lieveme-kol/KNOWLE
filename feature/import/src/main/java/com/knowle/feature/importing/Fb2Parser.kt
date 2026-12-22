package com.knowle.feature.importing

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.util.zip.ZipInputStream

data class ParsedChapter(
    val title: String,
    val position: Int,
    val startOffset: Long,
    val endOffset: Long
)

data class ParsedFb2(
    val title: String,
    val author: String?,
    val language: String?,
    val description: String?,
    val plainText: String,
    val chapters: List<ParsedChapter>
)

class Fb2Parser {
    fun parse(input: InputStream, zipped: Boolean = false): ParsedFb2 {
        val sourceBytes = readBounded(input, MAX_ARCHIVE_BYTES)
        val source = if (zipped) extractFb2(sourceBytes) else {
            require(sourceBytes.size <= MAX_FB2_BYTES) { "FB2 превышает допустимый размер 80 МБ" }
            sourceBytes
        }
        source.inputStream().use { stream ->
            val parser = Xml.newPullParser().apply {
                setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
                setInput(stream, null)
            }
            var title = ""
            var language: String? = null
            var author: String? = null
            var description: String? = null
            val authorParts = mutableListOf<String>()
            val body = StringBuilder()
            val chapters = mutableListOf<ParsedChapter>()
            var inTitleInfo = false
            var inAnnotation = false
            var inBody = false
            var inSection = false
            var sectionDepth = 0
            var captureBookTitle = false
            var captureAuthor = false
            var captureAnnotation = false
            var captureLanguage = false
            var captureChapterTitle = false
            var chapterTitle = StringBuilder()
            var chapterStart = 0L
            var depth = 0

            while (parser.eventType != XmlPullParser.END_DOCUMENT) {
                when (parser.eventType) {
                    XmlPullParser.START_TAG -> {
                        depth++
                        when (parser.name) {
                            "title-info" -> inTitleInfo = true
                            "book-title" -> if (inTitleInfo) captureBookTitle = true
                            "author" -> if (inTitleInfo) captureAuthor = true
                            "first-name", "middle-name", "last-name", "nickname" ->
                                if (captureAuthor) authorParts.add("")
                            "lang" -> if (inTitleInfo) captureLanguage = true
                            "annotation" -> if (inTitleInfo) {
                                inAnnotation = true
                                captureAnnotation = true
                            }
                            "body" -> inBody = true
                            "section" -> if (inBody) {
                                inSection = true
                                sectionDepth = depth
                                chapterStart = body.length.toLong()
                                chapterTitle = StringBuilder()
                            }
                            "title" -> if (inSection && depth >= sectionDepth + 1) captureChapterTitle = true
                        }
                    }
                    XmlPullParser.TEXT, XmlPullParser.CDSECT -> {
                        val value = parser.text.orEmpty()
                        if (captureBookTitle) title += value
                        else if (captureLanguage) language = (language.orEmpty() + value).trim()
                        else if (captureAuthor && authorParts.isNotEmpty()) {
                            authorParts[authorParts.lastIndex] = authorParts.last() + value
                        }
                        if (captureAnnotation) description = (description.orEmpty() + value)
                        if (captureChapterTitle) chapterTitle.append(value)
                        if (inBody && value.isNotBlank()) {
                            if (body.isNotEmpty() && !body.endsWith("\n")) body.append(' ')
                            body.append(value.trim())
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        when (parser.name) {
                            "book-title" -> captureBookTitle = false
                            "lang" -> captureLanguage = false
                            "author" -> captureAuthor = false
                            "annotation" -> { inAnnotation = false; captureAnnotation = false }
                            "title-info" -> inTitleInfo = false
                            "title" -> if (captureChapterTitle) captureChapterTitle = false
                            "section" -> if (inSection && depth == sectionDepth) {
                                val chapterName = chapterTitle.toString().trim().ifBlank { "Раздел ${chapters.size + 1}" }
                                val end = body.length.toLong()
                                if (end > chapterStart) chapters.add(
                                    ParsedChapter(chapterName, chapters.size, chapterStart, end)
                                )
                                inSection = false
                            }
                            "body" -> inBody = false
                        }
                        depth--
                    }
                }
                parser.next()
            }
            author = authorParts.map { it.trim() }.filter { it.isNotBlank() }.joinToString(" ").ifBlank { null }
            if (title.isBlank()) throw IllegalArgumentException("В FB2 не найдено название книги")
            if (body.isBlank()) throw IllegalArgumentException("В FB2 не найден текст книги")
            return ParsedFb2(title.trim(), author, language, description?.trim()?.ifBlank { null }, body.toString(), chapters)
        }
    }

    private fun extractFb2(archiveBytes: ByteArray): ByteArray {
        ZipInputStream(archiveBytes.inputStream()).use { zip ->
            var found: ByteArray? = null
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory && entry.name.endsWith(".fb2", ignoreCase = true)) {
                    require(found == null) { "В ZIP-архиве найдено несколько FB2-файлов" }
                    found = readBounded(zip, MAX_FB2_BYTES)
                }
                zip.closeEntry()
            }
            return found ?: throw IllegalArgumentException("В ZIP-архиве не найден файл FB2")
        }
    }

    private fun readBounded(input: InputStream, maxBytes: Int): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= maxBytes) { "Файл превышает допустимый размер ${maxBytes / (1024 * 1024)} МБ" }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private companion object {
        const val MAX_ARCHIVE_BYTES = 80 * 1024 * 1024
        const val MAX_FB2_BYTES = 80 * 1024 * 1024
    }
}
