package com.knowle.feature.course

import com.knowle.core.database.KnowleDatabase
import com.knowle.core.database.entity.CourseEntity
import com.knowle.core.database.entity.CourseLessonEntity
import com.knowle.core.database.entity.CourseSourceEntity
import com.knowle.core.database.entity.CourseTopicEntity
import com.knowle.core.database.entity.CourseVersionEntity
import java.io.File
import java.util.UUID

/**
 * Deterministic, offline-first course draft generator.
 * Each lesson keeps exact source provenance; text is chunked to bound memory and future AI requests.
 */
class CourseCreationService(private val database: KnowleDatabase) {
    suspend fun createCourse(title: String, bookIds: List<String>): String {
        val normalizedTitle = title.trim()
        require(normalizedTitle.isNotEmpty()) { "Укажи название курса" }
        val distinctIds = bookIds.distinct()
        require(distinctIds.isNotEmpty()) { "Выбери хотя бы одну книгу" }

        val now = System.currentTimeMillis()
        val courseId = UUID.randomUUID().toString()
        val versionId = UUID.randomUUID().toString()
        val sources = mutableListOf<CourseSourceEntity>()
        val topics = mutableListOf<CourseTopicEntity>()
        val lessons = mutableListOf<CourseLessonEntity>()
        var globalPosition = 0

        distinctIds.forEach { bookId ->
            val book = database.libraryDao().getBook(bookId)
                ?: throw IllegalArgumentException("Одна из выбранных книг больше не найдена")
            val extracted = database.libraryDao().getBookFiles(bookId)
                .firstOrNull { it.fileType == "EXTRACTED_TEXT" }
                ?: throw IllegalStateException("Для книги «${book.title}» нет извлечённого текста")
            val textFile = File(extracted.filePath)
            require(textFile.isFile) { "Не найден текст книги «${book.title}»" }
            val text = textFile.readText(Charsets.UTF_8)
            require(text.isNotBlank()) { "В книге «${book.title}» нет текста для курса" }
            sources += CourseSourceEntity(UUID.randomUUID().toString(), courseId, bookId, now)

            val chapters = database.libraryDao().getChapters(bookId).ifEmpty {
                emptyList()
            }
            val sourceChapters = chapters.ifEmpty {
                listOf(
                    com.knowle.core.database.entity.BookChapterEntity(
                        id = "synthetic:$bookId",
                        bookId = bookId,
                        parentId = null,
                        title = book.title,
                        position = 0,
                        startOffset = 0,
                        endOffset = text.length.toLong(),
                        processingStatus = "GENERATED"
                    )
                )
            }

            sourceChapters.forEachIndexed { chapterIndex, chapter ->
                val start = chapter.startOffset.coerceIn(0L, text.length.toLong()).toInt()
                val end = chapter.endOffset.coerceIn(start.toLong(), text.length.toLong()).toInt()
                val rawChapterText = text.substring(start, end)
                val leadingTrim = rawChapterText.length - rawChapterText.trimStart().length
                val chapterText = rawChapterText.trim()
                val contentStart = start + leadingTrim
                if (chapterText.isNotEmpty()) {
                    val topicId = UUID.randomUUID().toString()
                    topics += CourseTopicEntity(
                        id = topicId,
                        courseId = courseId,
                        versionId = versionId,
                        parentTopicId = null,
                        title = chapter.title.ifBlank { "Тема ${chapterIndex + 1}" },
                        description = "Материал из книги «${book.title}»",
                        position = globalPosition
                    )
                    val chunks = splitIntoChunks(chapterText, MAX_LESSON_CHARS)
                    chunks.forEachIndexed { chunkIndex, chunk ->
                        val chunkStart = contentStart + chunk.first
                        val chunkEnd = contentStart + chunk.second
                        lessons += CourseLessonEntity(
                            id = UUID.randomUUID().toString(),
                            courseId = courseId,
                            versionId = versionId,
                            topicId = topicId,
                            title = if (chunks.size == 1) chapter.title else "${chapter.title} · часть ${chunkIndex + 1}",
                            content = chapterText.substring(chunk.first, chunk.second).trim(),
                            sourceBookId = bookId,
                            sourceChapterId = chapter.id.takeUnless { it.startsWith("synthetic:") },
                            sourceStartOffset = chunkStart.toLong(),
                            sourceEndOffset = chunkEnd.toLong(),
                            position = chunkIndex,
                            status = "READY",
                            createdAt = now
                        )
                    }
                    globalPosition++
                }
            }
        }

        require(lessons.isNotEmpty()) { "Не удалось сформировать уроки: в выбранных книгах нет текста глав" }
        val structureJson = buildString {
            append("{\"title\":\"").append(jsonEscape(normalizedTitle)).append("\",\"topics\":[")
            topics.forEachIndexed { index, topic ->
                if (index > 0) append(',')
                append("{\"id\":\"").append(topic.id).append("\",\"title\":\"")
                    .append(jsonEscape(topic.title)).append("\"}")
            }
            append("]}")
        }
        val course = CourseEntity(
            id = courseId,
            bookId = distinctIds.first(),
            title = normalizedTitle,
            description = "Курс создан из ${distinctIds.size} книг. Уроки связаны с исходными материалами.",
            difficulty = "STANDARD",
            status = "ACTIVE",
            createdAt = now,
            updatedAt = now,
            activeVersionId = versionId
        )
        val version = CourseVersionEntity(
            id = versionId,
            courseId = courseId,
            versionNumber = 1,
            title = normalizedTitle,
            structureJson = structureJson,
            createdAt = now,
            isActive = true
        )
        database.courseDao().insertCourseStructure(course, version, sources, topics, lessons)
        return courseId
    }

    private fun splitIntoChunks(text: String, maxChars: Int): List<Pair<Int, Int>> {
        if (text.length <= maxChars) return listOf(0 to text.length)
        val result = mutableListOf<Pair<Int, Int>>()
        var start = 0
        while (start < text.length) {
            var end = (start + maxChars).coerceAtMost(text.length)
            if (end < text.length) {
                val paragraph = text.lastIndexOf("\n\n", end)
                val sentence = text.lastIndexOf(". ", end)
                val boundary = maxOf(paragraph.takeIf { it > start + maxChars / 2 } ?: -1, sentence.takeIf { it > start + maxChars / 2 } ?: -1)
                if (boundary > start) end = boundary + if (boundary == paragraph) 2 else 1
            }
            if (end <= start) end = (start + maxChars).coerceAtMost(text.length)
            result += start to end
            start = end
        }
        return result
    }

    private fun jsonEscape(value: String): String = value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "\\r")
        .replace("\t", "\\t")

    private companion object { const val MAX_LESSON_CHARS = 12_000 }
}
