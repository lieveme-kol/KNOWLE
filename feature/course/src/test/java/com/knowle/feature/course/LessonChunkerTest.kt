package com.knowle.feature.course

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LessonChunkerTest {
    @Test
    fun keepsShortTextAsSingleLesson() {
        assertEquals(listOf(0 to 11), LessonChunker.split("hello world", 100))
    }

    @Test
    fun splitsLongTextWithoutGapsOrOverlaps() {
        val source = "0123456789".repeat(25)
        val chunks = LessonChunker.split(source, 80)

        assertTrue(chunks.size > 1)
        assertEquals(0, chunks.first().first)
        assertEquals(source.length, chunks.last().second)
        chunks.zipWithNext().forEach { (left, right) ->
            assertEquals(left.second, right.first)
        }
        chunks.forEach { (start, end) ->
            assertTrue(end > start)
            assertTrue(end - start <= 80)
        }
        assertEquals(source, chunks.joinToString("") { (start, end) -> source.substring(start, end) })
    }

    @Test
    fun prefersParagraphBoundariesWhenAvailable() {
        val source = "a".repeat(55) + "\n\n" + "b".repeat(55)
        val chunks = LessonChunker.split(source, 80)

        assertEquals(2, chunks.size)
        assertEquals(57, chunks.first().second)
    }

    @Test
    fun delimiterAtHardBoundaryNeverMakesChunkTooLarge() {
        val source = "a".repeat(80) + ". " + "b".repeat(30)
        val chunks = LessonChunker.split(source, 80)
        assertTrue(chunks.all { (start, end) -> end - start <= 80 })
        assertEquals(source, chunks.joinToString("") { (start, end) -> source.substring(start, end) })
    }

    @Test
    fun rejectsNonPositiveChunkSize() {
        try {
            LessonChunker.split("text", 0)
            throw AssertionError("Expected invalid chunk size to fail")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }
}
