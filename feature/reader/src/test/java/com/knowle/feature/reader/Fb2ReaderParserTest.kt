package com.knowle.feature.reader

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
class Fb2ReaderParserTest {
    private val sample = """<?xml version="1.0" encoding="UTF-8"?>
        <FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0">
          <description><title-info><book-title>Тестовая книга</book-title></title-info></description>
          <body>
            <section>
              <title><p>Глава первая</p></title>
              <p>Текст родительской главы.</p>
              <section>
                <title><p>Подраздел 1.1</p></title>
                <p>Текст вложенного подраздела.</p>
              </section>
            </section>
            <section><title><p>Глава вторая</p></title><p>Второй текст.</p></section>
          </body>
        </FictionBook>"""

    @Test
    fun parsesTopLevelAndNestedSectionsInReadingOrder() {
        val sections = Fb2ReaderParser.parse(ByteArrayInputStream(sample.toByteArray()), zipped = false)

        assertEquals(3, sections.size)
        assertEquals("Глава первая", sections[0].title)
        assertEquals(0, sections[0].depth)
        assertTrue(sections[0].text.contains("Текст родительской главы."))
        assertEquals("Подраздел 1.1", sections[1].title)
        assertEquals(1, sections[1].depth)
        assertTrue(sections[1].text.contains("Текст вложенного подраздела."))
        assertEquals("Глава вторая", sections[2].title)
        assertEquals(0, sections[2].depth)
    }

    @Test
    fun parsesFb2FromZipArchive() {
        val zipBytes = zipOf("books/sample.fb2" to sample.toByteArray())

        val sections = Fb2ReaderParser.parse(ByteArrayInputStream(zipBytes), zipped = true)

        assertEquals(3, sections.size)
        assertEquals("Подраздел 1.1", sections[1].title)
    }

    @Test
    fun rejectsZipWithoutFb2Entry() {
        val zipBytes = zipOf("readme.txt" to "not a book".toByteArray())

        try {
            Fb2ReaderParser.parse(ByteArrayInputStream(zipBytes), zipped = true)
            fail("Expected ZIP without FB2 to be rejected")
        } catch (error: IllegalArgumentException) {
            assertTrue(error.message.orEmpty().contains("не найден"))
        }
    }

    @Test
    fun rejectsArchiveWithMultipleFb2Entries() {
        val zipBytes = zipOf(
            "one.fb2" to sample.toByteArray(),
            "two.fb2" to sample.toByteArray()
        )

        try {
            Fb2ReaderParser.parse(ByteArrayInputStream(zipBytes), zipped = true)
            fail("Expected multiple FB2 entries to be rejected")
        } catch (error: IllegalArgumentException) {
            assertTrue(error.message.orEmpty().contains("несколько"))
        }
    }

    @Test
    fun rejectsMalformedXml() {
        val malformed = "<FictionBook><body><section><p>unfinished".toByteArray()

        try {
            Fb2ReaderParser.parse(ByteArrayInputStream(malformed), zipped = false)
            fail("Expected malformed XML to be rejected")
        } catch (_: Exception) {
            // Invalid XML must not be accepted as a readable book.
        }
    }

    private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray =
        ByteArrayOutputStream().also { output ->
            ZipOutputStream(output).use { zip ->
                entries.forEach { (name, bytes) ->
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(bytes)
                    zip.closeEntry()
                }
            }
        }.toByteArray()
}
