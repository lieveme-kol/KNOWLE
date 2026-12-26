package com.knowle.feature.course

import com.knowle.core.database.KnowleDatabase
import com.knowle.core.database.entity.BookChapterEntity
import com.knowle.core.database.entity.CourseEntity
import com.knowle.core.database.entity.CourseLessonEntity
import com.knowle.core.database.entity.CourseSourceEntity
import com.knowle.core.database.entity.CourseTopicEntity
import com.knowle.core.database.entity.CourseVersionEntity
import java.io.File
import java.util.UUID

data class CourseOutlineItem(
    val bookId: String,
    val bookTitle: String,
    val chapterId: String?,
    val title: String,
    val startOffset: Long,
    val endOffset: Long,
    val selected: Boolean = true
)

/**
 * Offline-first course builder. The outline is editable before any course rows are committed.
 * Every generated lesson keeps an exact range into the immutable extracted source text.
 */
class CourseCreationService(private val database: KnowleDatabase) {

    suspend fun proposeOutline(bookIds: List<String>): List<CourseOutlineItem> {
        val ids = bookIds.distinct()
        require(ids.isNotEmpty()) { "Выбери хотя бы одну книгу" }
        val result = mutableListOf<CourseOutlineItem>()
        var totalSourceBytes = 0L
        ids.forEach { bookId ->
            val book = database.libraryDao().getBook(bookId)
                ?: throw IllegalArgumentException("Одна из выбранных книг больше не найдена")
            val extracted = database.libraryDao().getBookFiles(bookId)
                .firstOrNull { it.fileType == "EXTRACTED_TEXT" }
                ?: throw IllegalStateException("Для книги «${book.title}» нет извлечённого текста")
            val file = File(extracted.filePath)
            require(file.isFile && file.length() > 0L) { "Не найден текст книги «${book.title}»" }
            require(file.length() <= MAX_SOURCE_BYTES) { "Книга «${book.title}» слишком велика для обработки" }
            totalSourceBytes += file.length()
            require(totalSourceBytes <= MAX_TOTAL_SOURCE_BYTES) { "Выбранные книги слишком велики для одного курса. Раздели их на несколько курсов." }
            val sourceLength = file.readText(Charsets.UTF_8).length.toLong()
            val chapters = database.libraryDao().getChapters(bookId)
            // Parent sections may cover the same source range as their children. Use leaf chapters
            // to prevent duplicate lesson content while preserving the source order.
            val parentIds = chapters.mapNotNull { it.parentId }.toSet()
            val leaves = chapters.filter { it.id !in parentIds }.ifEmpty { chapters }
            if (leaves.isEmpty()) {
                result += CourseOutlineItem(bookId, book.title, null, book.title, 0L, sourceLength, true)
            } else {
                leaves.sortedBy { it.position }.forEachIndexed { index, chapter ->
                    val start = chapter.startOffset.coerceIn(0L, sourceLength)
                    val end = chapter.endOffset.coerceIn(start, sourceLength)
                    if (end > start) {
                        result += CourseOutlineItem(
                            bookId, book.title, chapter.id,
                            chapter.title.ifBlank { "Тема ${index + 1}" },
                            start, end, true
                        )
                    }
                }
            }
        }
        require(result.isNotEmpty()) { "В выбранных книгах не найдены разделы с текстом" }
        return result
    }

    suspend fun createCourse(title: String, bookIds: List<String>): String =
        createCourseFromOutline(title, proposeOutline(bookIds))

    suspend fun createCourseFromOutline(title: String, outline: List<CourseOutlineItem>): String {
        val normalizedTitle = title.trim()
        require(normalizedTitle.isNotEmpty()) { "Укажи название курса" }
        val selected = validateOutline(outline)
        val now = System.currentTimeMillis()
        val courseId = UUID.randomUUID().toString()
        val versionId = UUID.randomUUID().toString()
        val generated = generateStructure(courseId, versionId, selected, now)
        val sourceIds = selected.map { it.bookId }.distinct()
        val sources = sourceIds.map { CourseSourceEntity(UUID.randomUUID().toString(), courseId, it, now) }
        val course = CourseEntity(
            id = courseId,
            bookId = sourceIds.first(),
            title = normalizedTitle,
            description = "Курс создан из ${sourceIds.size} книг. Уроки связаны с исходными материалами.",
            difficulty = "STANDARD",
            status = "ACTIVE",
            createdAt = now,
            updatedAt = now,
            activeVersionId = versionId
        )
        val version = CourseVersionEntity(
            id = versionId, courseId = courseId, versionNumber = 1,
            title = normalizedTitle, structureJson = structureJson(normalizedTitle, selected),
            createdAt = now, isActive = true
        )
        database.courseDao().insertCourseStructure(course, version, sources, generated.first, generated.second)
        return courseId
    }

    suspend fun regenerateCourse(courseId: String, title: String, outline: List<CourseOutlineItem>): String {
        val course = database.courseDao().getCourse(courseId)
            ?: throw IllegalArgumentException("Курс больше не найден")
        val normalizedTitle = title.trim()
        require(normalizedTitle.isNotEmpty()) { "Укажи название курса" }
        val selected = validateOutline(outline)
        val existingSources = database.courseDao().getSources(courseId).map { it.bookId }.toSet()
        val allowedSources = existingSources.ifEmpty { setOfNotNull(course.bookId) }
        require(selected.all { it.bookId in allowedSources }) {
            "Нельзя добавить в новую версию книгу, которой нет среди исходных материалов курса"
        }
        val now = System.currentTimeMillis()
        val missingSources = selected.map { it.bookId }.distinct()
            .filterNot { it in existingSources }
            .map { CourseSourceEntity(UUID.randomUUID().toString(), courseId, it, now) }
        val versionId = UUID.randomUUID().toString()
        val nextNumber = (database.courseDao().getVersions(courseId).maxOfOrNull { it.versionNumber } ?: 0) + 1
        val generated = generateStructure(courseId, versionId, selected, now)
        val version = CourseVersionEntity(
            id = versionId, courseId = courseId, versionNumber = nextNumber,
            title = normalizedTitle, structureJson = structureJson(normalizedTitle, selected),
            createdAt = now, isActive = true
        )
        database.courseDao().insertNextVersion(courseId, version, generated.first, generated.second, missingSources, now)
        return versionId
    }

    private suspend fun validateOutline(outline: List<CourseOutlineItem>): List<CourseOutlineItem> {
        val selected = outline.filter { it.selected }
        require(selected.isNotEmpty()) { "Оставь хотя бы одну тему в структуре курса" }
        require(selected.all { it.title.isNotBlank() }) { "У каждой темы должно быть название" }
        require(selected.map { "${it.bookId}:${it.chapterId ?: it.startOffset}" }.distinct().size == selected.size) {
            "В структуре есть повторяющиеся темы"
        }
        val sourceTextCache = mutableMapOf<String, String>()
        val sourceBytes = mutableMapOf<String, Long>()
        val chaptersByBook = mutableMapOf<String, List<BookChapterEntity>>()
        selected.forEach {
            require(it.bookId.isNotBlank()) { "У темы не указана исходная книга" }
            require(it.startOffset >= 0 && it.endOffset > it.startOffset) {
                "У темы «${it.title}» некорректный диапазон текста"
            }
            val book = database.libraryDao().getBook(it.bookId)
                ?: throw IllegalArgumentException("Исходная книга больше не найдена")
            val file = database.libraryDao().getBookFiles(it.bookId).firstOrNull { f -> f.fileType == "EXTRACTED_TEXT" }
                ?: throw IllegalStateException("Для книги «${book.title}» нет извлечённого текста")
            val sourceFile = File(file.filePath)
            require(sourceFile.isFile && sourceFile.length() in 1..MAX_SOURCE_BYTES) {
                "Исходный текст книги «${book.title}» изменился, пуст или недоступен. Обнови структуру курса."
            }
            sourceBytes[it.bookId] = sourceFile.length()
            require(sourceBytes.values.sum() <= MAX_TOTAL_SOURCE_BYTES) {
                "Исходные книги слишком велики для одной версии курса. Раздели материал на несколько курсов."
            }
            val sourceText = sourceTextCache.getOrPut(it.bookId) { sourceFile.readText(Charsets.UTF_8) }
            require(it.endOffset <= sourceText.length.toLong()) {
                "Диапазон темы «${it.title}» больше исходного текста. Обнови структуру курса."
            }
            require(sourceText.substring(it.startOffset.toInt(), it.endOffset.toInt()).isNotBlank()) {
                "Тема «${it.title}» не содержит текста"
            }
            if (it.chapterId != null) {
                val chapters = chaptersByBook.getOrPut(it.bookId) {
                    database.libraryDao().getChapters(it.bookId)
                }
                require(chapters.any { chapter -> chapter.id == it.chapterId }) {
                    "Глава темы «${it.title}» не принадлежит выбранной книге"
                }
            }
        }
        selected.groupBy { it.bookId }.values.forEach { bookTopics ->
            val ordered = bookTopics.sortedBy { it.startOffset }
            ordered.zipWithNext().forEach { (left, right) ->
                require(left.endOffset <= right.startOffset) {
                    "Темы «${left.title}» и «${right.title}» пересекаются в исходном тексте"
                }
            }
        }
        return selected
    }

    private suspend fun generateStructure(
        courseId: String,
        versionId: String,
        outline: List<CourseOutlineItem>,
        now: Long
    ): Pair<List<CourseTopicEntity>, List<CourseLessonEntity>> {
        val topics = mutableListOf<CourseTopicEntity>()
        val lessons = mutableListOf<CourseLessonEntity>()
        val sourceTextCache = mutableMapOf<String, String>()
        outline.forEachIndexed { topicPosition, item ->
            var source = sourceTextCache[item.bookId]
            if (source == null) {
                val file = database.libraryDao().getBookFiles(item.bookId)
                    .first { it.fileType == "EXTRACTED_TEXT" }
                source = File(file.filePath).readText(Charsets.UTF_8)
                sourceTextCache[item.bookId] = source
            }
            require(item.endOffset <= source.length.toLong()) {
                "Диапазон темы «${item.title}» выходит за пределы текста. Пересобери структуру курса."
            }
            val start = item.startOffset.toInt()
            val end = item.endOffset.toInt()
            val sourceText = source.substring(start, end)
            require(sourceText.isNotBlank()) { "Тема «${item.title}» не содержит текста" }
            val topicId = UUID.randomUUID().toString()
            topics += CourseTopicEntity(
                id = topicId, courseId = courseId, versionId = versionId,
                parentTopicId = null, title = item.title.trim(),
                description = "Материал из книги «${item.bookTitle}»", position = topicPosition
            )
            LessonChunker.split(sourceText, MAX_LESSON_CHARS).forEachIndexed { index, range ->
                val chunk = sourceText.substring(range.first, range.second)
                lessons += CourseLessonEntity(
                    id = UUID.randomUUID().toString(), courseId = courseId,
                    versionId = versionId, topicId = topicId,
                    title = if (range.first == 0 && range.second == sourceText.length) item.title.trim()
                        else "${item.title.trim()} · часть ${index + 1}",
                    content = chunk, sourceBookId = item.bookId,
                    sourceChapterId = item.chapterId,
                    sourceStartOffset = (start + range.first).toLong(),
                    sourceEndOffset = (start + range.second).toLong(),
                    position = index, status = "READY", createdAt = now
                )
            }
        }
        return topics to lessons
    }

    private fun structureJson(title: String, outline: List<CourseOutlineItem>): String = buildString {
        append("{\"title\":\"").append(jsonEscape(title)).append("\",\"topics\":[")
        outline.forEachIndexed { index, item ->
            if (index > 0) append(',')
            append("{\"bookId\":\"").append(jsonEscape(item.bookId))
                .append("\",\"chapterId\":").append(item.chapterId?.let { "\""+jsonEscape(it)+"\"" } ?: "null")
                .append(",\"title\":\"").append(jsonEscape(item.title.trim()))
                .append("\",\"start\":").append(item.startOffset)
                .append(",\"end\":").append(item.endOffset).append('}')
        }
        append("]}")
    }

    private fun jsonEscape(value: String): String = buildString(value.length) {
        value.forEach { char ->
            when (char) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                in '\u0000'..'\u001F' -> {
                    append("\\u")
                    append(char.code.toString(16).padStart(4, '0'))
                }
                else -> append(char)
            }
        }
    }

    private companion object {
        const val MAX_LESSON_CHARS = 12_000
        const val MAX_SOURCE_BYTES = 80L * 1024L * 1024L
        const val MAX_TOTAL_SOURCE_BYTES = 100L * 1024L * 1024L
    }
}
