package com.knowle.feature.reader

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

data class ReaderSection(val title: String, val text: String)

object Fb2ReaderParser {
    private const val MAX_BYTES = 80 * 1024 * 1024

    fun parse(source: InputStream, zipped: Boolean): List<ReaderSection> {
        val bytes = source.use { readBounded(it) }
        val fb2 = if (zipped) extract(bytes) else bytes
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(fb2), null)
        val sections = mutableListOf<ReaderSection>()
        var currentTitle = ""
        var currentText = StringBuilder()
        var inBody = false
        var inSection = false
        var captureTitle = false
        var captureText = false
        var depth = 0
        var sectionDepth = -1
        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> {
                    depth++
                    when (parser.name.lowercase()) {
                        "body" -> inBody = true
                        "section" -> if (inBody && !inSection) {
                            inSection = true
                            sectionDepth = depth
                            currentTitle = ""
                            currentText = StringBuilder()
                        }
                        "title" -> if (inSection) captureTitle = true
                        "p", "subtitle", "text-author", "date", "v" -> if (inSection) captureText = true
                    }
                }
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> if (inSection) {
                    val value = parser.text.orEmpty()
                    if (captureTitle) currentTitle += value
                    else if (captureText) currentText.append(value)
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name.lowercase()) {
                        "title" -> captureTitle = false
                        "p", "subtitle", "text-author", "date", "v" -> {
                            if (captureText) currentText.append("\n\n")
                            captureText = false
                        }
                        "section" -> if (inSection && depth == sectionDepth) {
                            val text = currentText.toString().trim()
                            if (text.isNotBlank()) sections += ReaderSection(currentTitle.trim().ifBlank { "Раздел ${sections.size + 1}" }, text)
                            inSection = false
                        }
                        "body" -> inBody = false
                    }
                    depth--
                }
            }
            parser.next()
        }
        if (sections.isEmpty()) throw IllegalArgumentException("В FB2 не удалось найти текст для чтения")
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