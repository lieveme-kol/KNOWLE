package com.knowle.feature.importing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
class Fb2ParserTest {
    private val sample = """<?xml version="1.0" encoding="UTF-8"?>
        <FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0">
          <description><title-info>
            <book-title>Тестовая книга</book-title>
            <author><first-name>Иван</first-name><last-name>Петров</last-name></author>
            <lang>ru</lang><annotation><p>Краткое описание</p></annotation>
          </title-info></description>
          <body><section><title><p>Первая глава</p></title><p>Текст первой главы.</p></section>
          <section><title><p>Вторая глава</p></title><p>Текст второй главы.</p></section></body>
        </FictionBook>"""

    @Test
    fun parsesMetadataTextAndChapters() {
        val result = Fb2Parser().parse(ByteArrayInputStream(sample.toByteArray()))

        assertEquals("Тестовая книга", result.title)
        assertEquals("Иван Петров", result.author)
        assertEquals("ru", result.language)
        assertTrue(result.description.orEmpty().contains("Краткое описание"))
        assertTrue(result.plainText.contains("Текст первой главы."))
        assertEquals(2, result.chapters.size)
        assertEquals("Первая глава", result.chapters.first().title)
        assertTrue(result.chapters.last().endOffset > result.chapters.last().startOffset)
    }

    @Test
    fun nestedSectionsKeepParentTextAndProduceContiguousLeafRanges() {
        val nested = """<?xml version="1.0" encoding="UTF-8"?>
            <FictionBook><description><title-info><book-title>Вложенная книга</book-title></title-info></description>
              <body>
                <section>
                  <title><p>Родительский раздел</p></title>
                  <p>Вводный текст родителя.</p>
                  <section><title><p>Подраздел A</p></title><p>Текст A.</p></section>
                  <p>Связующий текст между подразделами.</p>
                  <section><title><p>Подраздел B</p></title><p>Текст B.</p></section>
                  <p>Заключительный текст родителя.</p>
                </section>
              </body>
            </FictionBook>"""

        val result = Fb2Parser().parse(ByteArrayInputStream(nested.toByteArray()))
        val chapters = result.chapters

        assertEquals(2, chapters.size)
        assertEquals("Подраздел A", chapters[0].title)
        assertEquals("Подраздел B", chapters[1].title)
        assertEquals(0L, chapters.first().startOffset)
        assertEquals(result.plainText.length.toLong(), chapters.last().endOffset)
        chapters.zipWithNext().forEach { (left, right) ->
            assertEquals(left.endOffset, right.startOffset)
        }
        assertEquals(
            result.plainText,
            chapters.joinToString("") { chapter ->
                result.plainText.substring(chapter.startOffset.toInt(), chapter.endOffset.toInt())
            }
        )
        assertTrue(result.plainText.contains("Вводный текст родителя."))
        assertTrue(result.plainText.contains("Связующий текст между подразделами."))
        assertTrue(result.plainText.contains("Заключительный текст родителя."))
    }

    @Test
    fun textOutsideSectionsIsNotDroppedFromChapterRanges() {
        val withPreamble = """<?xml version="1.0" encoding="UTF-8"?>
            <FictionBook><description><title-info><book-title>Книга</book-title></title-info></description>
              <body><p>Предисловие.</p><section><title><p>Глава</p></title><p>Текст главы.</p></section><p>Послесловие.</p></body>
            </FictionBook>"""

        val result = Fb2Parser().parse(ByteArrayInputStream(withPreamble.toByteArray()))

        assertEquals(result.plainText, result.chapters.joinToString("") { chapter ->
            result.plainText.substring(chapter.startOffset.toInt(), chapter.endOffset.toInt())
        })
        assertTrue(result.chapters.first().title == "Введение")
        assertTrue(result.plainText.contains("Предисловие."))
        assertTrue(result.plainText.contains("Послесловие."))
    }

    @Test
    fun parsesFb2InsideZipArchive() {
        val bytes = ByteArrayOutputStream().also { output ->
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry("folder/book.fb2"))
                zip.write(sample.toByteArray())
                zip.closeEntry()
            }
        }.toByteArray()

        val result = Fb2Parser().parse(ByteArrayInputStream(bytes), zipped = true)
        assertEquals("Тестовая книга", result.title)
        assertEquals(2, result.chapters.size)
    }
    @Test
    fun rejectsZipWithoutFb2Entry() {
        val bytes = ByteArrayOutputStream().also { output ->
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry("readme.txt"))
                zip.write("not a book".toByteArray())
                zip.closeEntry()
            }
        }.toByteArray()

        try {
            Fb2Parser().parse(ByteArrayInputStream(bytes), zipped = true)
            fail("Expected archive without FB2 to be rejected")
        } catch (error: IllegalArgumentException) {
            assertTrue(error.message.orEmpty().contains("не найден"))
        }
    }

    @Test
    fun rejectsMalformedXml() {
        val malformed = "<FictionBook><body><section><p>unfinished".toByteArray()
        try {
            Fb2Parser().parse(ByteArrayInputStream(malformed))
            fail("Expected malformed XML to be rejected")
        } catch (_: Exception) {
            // Invalid XML must never be accepted as a book.
        }
    }

}
