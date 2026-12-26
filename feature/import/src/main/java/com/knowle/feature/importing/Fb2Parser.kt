package com.knowle.feature.importing

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.util.ArrayDeque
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
    private data class SectionNode(
        val title: StringBuilder = StringBuilder(),
        val startOffset: Long,
        val depth: Int,
        val children: MutableList<SectionNode> = mutableListOf(),
        var endOffset: Long = 0L
    )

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
            var description: String? = null
            val authorParts = mutableListOf<String>()
            val body = StringBuilder()
            val rootSections = mutableListOf<SectionNode>()
            val sectionStack = ArrayDeque<SectionNode>()
            var inTitleInfo = false
            var inBody = false
            var captureBookTitle = false
            var captureAuthor = false
            var captureAnnotation = false
            var captureLanguage = false
            var chapterTitleDepth = -1
            var chapterTitleTarget: SectionNode? = null
            var documentDepth = 0

            while (parser.eventType != XmlPullParser.END_DOCUMENT) {
                when (parser.eventType) {
                    XmlPullParser.START_TAG -> {
                        documentDepth++
                        when (parser.name) {
                            "title-info" -> inTitleInfo = true
                            "book-title" -> if (inTitleInfo) captureBookTitle = true
                            "author" -> if (inTitleInfo) captureAuthor = true
                            "first-name", "middle-name", "last-name", "nickname" ->
                                if (captureAuthor) authorParts.add("")
                            "lang" -> if (inTitleInfo) captureLanguage = true
                            "annotation" -> if (inTitleInfo) captureAnnotation = true
                            "body" -> inBody = true
                            "section" -> if (inBody) {
                                val node = SectionNode(
                                    startOffset = body.length.toLong(),
                                    depth = documentDepth
                                )
                                val parent = sectionStack.peekLast()
                                if (parent == null) rootSections += node else parent.children += node
                                sectionStack.addLast(node)
                            }
                            "title" -> if (inBody && sectionStack.isNotEmpty()) {
                                chapterTitleDepth = documentDepth
                                chapterTitleTarget = sectionStack.peekLast()
                            }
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
                        if (chapterTitleDepth >= 0) chapterTitleTarget?.title?.append(value)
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
                            "annotation" -> captureAnnotation = false
                            "title-info" -> inTitleInfo = false
                            "title" -> if (chapterTitleDepth == documentDepth) {
                                chapterTitleDepth = -1
                                chapterTitleTarget = null
                            }
                            "section" -> if (
                                sectionStack.isNotEmpty() &&
                                sectionStack.peekLast().depth == documentDepth
                            ) {
                                sectionStack.removeLast().endOffset = body.length.toLong()
                            }
                            "body" -> inBody = false
                        }
                        documentDepth--
                    }
                }
                parser.next()
            }

            val chapters = buildChapterRanges(rootSections, body.length.toLong())
            val author = authorParts.map { it.trim() }.filter { it.isNotBlank() }
                .joinToString(" ").ifBlank { null }
            if (title.isBlank()) throw IllegalArgumentException("В FB2 не найдено название книги")
            if (body.isBlank()) throw IllegalArgumentException("В FB2 не найден текст книги")
            return ParsedFb2(
                title.trim(),
                author,
                language,
                description?.trim()?.ifBlank { null },
                body.toString(),
                chapters
            )
        }
    }

    /**
     * Produces non-overlapping leaf ranges that cover all text inside a section tree.
     * Text belonging directly to a parent section (before, between or after child sections)
     * is attached to the nearest child lesson instead of being silently discarded.
     */
    private fun buildChapterRanges(
        roots: List<SectionNode>,
        sourceLength: Long
    ): List<ParsedChapter> {
        val result = mutableListOf<ParsedChapter>()

        fun addRange(name: String, start: Long, end: Long) {
            if (end > start) {
                result += ParsedChapter(
                    title = name.ifBlank { "Раздел ${result.size + 1}" },
                    position = result.size,
                    startOffset = start,
                    endOffset = end
                )
            }
        }

        fun flatten(node: SectionNode, rangeStart: Long, rangeEnd: Long) {
            val children = node.children.sortedBy { it.startOffset }
            if (children.isEmpty()) {
                addRange(node.title.toString().trim(), rangeStart, rangeEnd)
                return
            }
            children.forEachIndexed { index, child ->
                val childStart = if (index == 0) rangeStart else child.startOffset
                val childEnd = if (index == children.lastIndex) rangeEnd
                    else children[index + 1].startOffset
                flatten(child, childStart, childEnd)
            }
        }

        var cursor = 0L
        roots.sortedBy { it.startOffset }.forEach { root ->
            if (root.startOffset > cursor) {
                addRange(if (cursor == 0L) "Введение" else "Дополнительный материал", cursor, root.startOffset)
            }
            flatten(root, root.startOffset, root.endOffset)
            cursor = root.endOffset
        }
        if (cursor < sourceLength) {
            addRange(if (cursor == 0L) "Полный текст" else "Дополнительный материал", cursor, sourceLength)
        }
        if (result.isEmpty() && sourceLength > 0L) addRange("Полный текст", 0L, sourceLength)
        return result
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
