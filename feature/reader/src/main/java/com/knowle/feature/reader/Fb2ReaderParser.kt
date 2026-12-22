package com.knowle.feature.reader

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.ArrayDeque
import java.util.zip.ZipInputStream

data class ReaderSection(val title: String, val text: String, val depth: Int = 0)

object Fb2ReaderParser {
    private const val MAX_BYTES = 80 * 1024 * 1024

    private data class SectionBuilder(
        var title: String = "",
        val text: StringBuilder = StringBuilder(),
        val depth: Int,
        val children: MutableList<ReaderSection> = mutableListOf()
    )

    fun parse(source: InputStream, zipped: Boolean): List<ReaderSection> {
        val bytes = source.use { readBounded(it) }
        val fb2 = if (zipped) extract(bytes) else bytes
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(ByteArrayInputStream(fb2), null)

        val sections = mutableListOf<ReaderSection>()
        val stack = ArrayDeque<SectionBuilder>()
        var inBody = false
        var titleDepth = -1
        var paragraphDepth = -1
        var paragraphTag = ""
        var documentDepth = 0

        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> {
                    documentDepth++
                    when (parser.name.lowercase()) {
                        "body" -> inBody = true
                        "section" -> if (inBody) {
                            stack.addLast(SectionBuilder(depth = (stack.size).coerceAtMost(12)))
                        }
                        "title" -> if (stack.isNotEmpty()) titleDepth = documentDepth
                        "p", "subtitle", "text-author", "date", "v" -> {
                            if (stack.isNotEmpty() && paragraphDepth == -1) {
                                paragraphDepth = documentDepth
                                paragraphTag = parser.name.lowercase()
                            }
                        }
                    }
                }
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> if (stack.isNotEmpty()) {
                    val value = parser.text.orEmpty()
                    if (titleDepth >= 0) {
                        stack.last().title += value
                    } else if (paragraphDepth >= 0) {
                        stack.last().text.append(value)
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name.lowercase()
                    if (tag == "title" && titleDepth == documentDepth) titleDepth = -1
                    if (tag == paragraphTag && paragraphDepth == documentDepth) {
                        if (stack.isNotEmpty()) stack.last().text.append("\\n\\n")
                        paragraphDepth = -1
                        paragraphTag = ""
                    }
                    if (tag == "section" && stack.isNotEmpty()) {
                        val completed = stack.removeLast()
                        val bodyText = completed.text.toString().trim()
                        if (completed.title.isNotBlank() || bodyText.isNotBlank()) {
                            val current = ReaderSection(
                                title = completed.title.trim().ifBlank { "Раздел ${sections.size + 1}" },
                                text = bodyText,
                                depth = completed.depth
                            )
                            val subtree = listOf(current) + completed.children
                            if (stack.isNotEmpty()) stack.last().children.addAll(subtree)
                            else sections.addAll(subtree)
                        }
                    }
                    if (tag == "body") inBody = false
                    documentDepth--
                }
            }
            parser.next()
        }

        if (sections.isEmpty()) throw IllegalArgumentException("В FB2 не удалось найти разделы для чтения")
        return sections
    }

    private fun extract(bytes: ByteArray): ByteArray {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var result: ByteArray? = null
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory && entry.name.endsWith(".fb2", true)) {
                    require(result == null) { "В архиве найдено несколько FB2-файлов" }
                    result = readBounded(zip)
                }
                zip.closeEntry()
            }
            return result ?: throw IllegalArgumentException("В ZIP не найден FB2-файл")
        }
    }

    private fun readBounded(input: InputStream): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= MAX_BYTES) { "Файл превышает лимит 80 МБ" }
            out.write(buffer, 0, count)
        }
        return out.toByteArray()
    }
}
