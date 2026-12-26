package com.knowle.feature.course

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.knowle.core.database.KnowleDatabase
import com.knowle.core.database.entity.BookChapterEntity
import com.knowle.core.database.entity.BookEntity
import com.knowle.core.database.entity.BookFileEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class CourseCreationServiceTest {
    private lateinit var database: KnowleDatabase
    private val sourceFiles = mutableListOf<File>()

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            KnowleDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        database.close()
        sourceFiles.forEach { it.delete() }
    }

    @Test
    fun createsCourseFromMultipleBooksWithExactSourceRanges() = runBlocking {
        addBook("book-a", "Первая книга", "Первый раздел текста.")
        addBook("book-b", "Вторая книга", "Второй раздел текста.")

        val service = CourseCreationService(database)
        val outline = service.proposeOutline(listOf("book-a", "book-b"))
        assertEquals(2, outline.size)
        assertEquals(0L, outline.first().startOffset)
        assertEquals("Первый раздел текста.", sourceFiles[0].readText())

        val courseId = service.createCourseFromOutline("Общий курс", outline)
        val course = database.courseDao().getCourse(courseId)
        assertNotNull(course)
        val sources = database.courseDao().getSources(courseId)
        assertEquals(setOf("book-a", "book-b"), sources.map { it.bookId }.toSet())

        val versionId = course!!.activeVersionId!!
        val lessons = database.courseDao().getLessons(versionId)
        assertEquals(2, lessons.size)
        assertEquals("Первый раздел текста.", lessons[0].content)
        assertEquals(0L, lessons[0].sourceStartOffset)
        assertEquals(lessons[0].content.length.toLong(), lessons[0].sourceEndOffset)
        assertEquals("Второй раздел текста.", lessons[1].content)
    }

    @Test
    fun regenerationKeepsPreviousVersionAndActivatesNewVersion() = runBlocking {
        addBook("book-a", "Книга", "Текст первой темы.\nТекст второй темы.")
        val service = CourseCreationService(database)
        val originalOutline = service.proposeOutline(listOf("book-a"))
        val courseId = service.createCourseFromOutline("Первоначальный курс", originalOutline)
        val firstCourse = database.courseDao().getCourse(courseId)!!
        val firstVersion = firstCourse.activeVersionId!!
        val firstLessons = database.courseDao().getLessons(firstVersion)

        val edited = originalOutline.mapIndexed { index, item ->
            item.copy(title = if (index == 0) "Переименованная тема" else item.title)
        }
        val secondVersion = service.regenerateCourse(courseId, "Обновлённый курс", edited)

        val updatedCourse = database.courseDao().getCourse(courseId)!!
        val versions = database.courseDao().getVersions(courseId)
        assertNotEquals(firstVersion, secondVersion)
        assertEquals(secondVersion, updatedCourse.activeVersionId)
        assertEquals("Обновлённый курс", updatedCourse.title)
        assertEquals(2, versions.size)
        assertTrue(versions.single { it.id == secondVersion }.isActive)
        assertFalse(versions.single { it.id == firstVersion }.isActive)
        assertEquals(firstLessons, database.courseDao().getLessons(firstVersion))
        assertEquals("Переименованная тема", database.courseDao().getTopics(secondVersion).first().title)

        database.courseDao().restoreVersion(courseId, firstVersion, System.currentTimeMillis())
        val restored = database.courseDao().getCourse(courseId)!!
        val restoredVersions = database.courseDao().getVersions(courseId)
        assertEquals(firstVersion, restored.activeVersionId)
        assertEquals("Первоначальный курс", restored.title)
        assertTrue(restoredVersions.single { it.id == firstVersion }.isActive)
        assertFalse(restoredVersions.single { it.id == secondVersion }.isActive)

        val thirdVersion = service.regenerateCourse(courseId, "Третья версия", edited)
        val allVersions = database.courseDao().getVersions(courseId)
        assertEquals(3, allVersions.size)
        assertEquals(3, allVersions.maxOf { it.versionNumber })
        assertEquals(thirdVersion, database.courseDao().getCourse(courseId)!!.activeVersionId)
    }

    @Test
    fun createsChunksWithinTheProductionLessonLimitWithoutLosingText() = runBlocking {
        val source = "x".repeat(25_001)
        addBook("book-large", "Большая книга", source)
        val service = CourseCreationService(database)
        val courseId = service.createCourse("Большой курс", listOf("book-large"))
        val versionId = database.courseDao().getCourse(courseId)!!.activeVersionId!!
        val lessons = database.courseDao().getLessons(versionId)

        assertTrue(lessons.size > 1)
        assertTrue(lessons.all { it.content.length <= 12_000 })
        assertEquals(source, lessons.joinToString("") { it.content })
        assertEquals(0L, lessons.first().sourceStartOffset)
        assertEquals(source.length.toLong(), lessons.last().sourceEndOffset)
        lessons.zipWithNext().forEach { (left, right) ->
            assertEquals(left.sourceEndOffset, right.sourceStartOffset)
        }
    }

    @Test
    fun regenerationCannotIntroduceAnUnregisteredSourceBook() = runBlocking {
        addBook("book-a", "Первая книга", "Первый материал.")
        addBook("book-b", "Вторая книга", "Второй материал.")
        val service = CourseCreationService(database)
        val firstOutline = service.proposeOutline(listOf("book-a"))
        val secondOutline = service.proposeOutline(listOf("book-b"))
        val courseId = service.createCourseFromOutline("Курс", firstOutline)
        val activeVersion = database.courseDao().getCourse(courseId)!!.activeVersionId

        val error = runCatching {
            service.regenerateCourse(courseId, "Подмена источника", secondOutline)
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertEquals(activeVersion, database.courseDao().getCourse(courseId)!!.activeVersionId)
        assertEquals(1, database.courseDao().getVersions(courseId).size)
    }

    @Test
    fun cannotRestoreVersionFromAnotherCourse() = runBlocking {
        addBook("book-a", "Книга", "Материал.")
        val service = CourseCreationService(database)
        val outline = service.proposeOutline(listOf("book-a"))
        val firstCourseId = service.createCourseFromOutline("Первый курс", outline)
        val secondCourseId = service.createCourseFromOutline("Второй курс", outline)
        val firstVersion = database.courseDao().getCourse(firstCourseId)!!.activeVersionId!!
        val secondVersion = database.courseDao().getCourse(secondCourseId)!!.activeVersionId!!

        val error = runCatching {
            database.courseDao().restoreVersion(firstCourseId, secondVersion, System.currentTimeMillis())
        }.exceptionOrNull()

        assertNotNull(error)
        assertEquals(firstVersion, database.courseDao().getCourse(firstCourseId)!!.activeVersionId)
        assertEquals(secondVersion, database.courseDao().getCourse(secondCourseId)!!.activeVersionId)
    }

    @Test
    fun rejectsSourceDeletedAfterOutlineWasPrepared() = runBlocking {
        addBook("book-a", "Книга", "Материал.")
        val service = CourseCreationService(database)
        val outline = service.proposeOutline(listOf("book-a"))
        sourceFiles.single().delete()

        val error = runCatching {
            service.createCourseFromOutline("Курс", outline)
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertTrue(database.courseDao().getAllCoursesOnce().isEmpty())
    }

    @Test
    fun rejectsOutlineWithoutSelectedTopics() = runBlocking {
        addBook("book-a", "Книга", "Материал.")
        val service = CourseCreationService(database)
        val outline = service.proposeOutline(listOf("book-a")).map { it.copy(selected = false) }
        val error = runCatching { service.createCourseFromOutline("Пустой курс", outline) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertTrue(database.courseDao().getAllCoursesOnce().isEmpty())
    }

    @Test
    fun rejectsOverlappingSourceRangesBeforeWritingCourse() = runBlocking {
        addBook("book-a", "Книга", "0123456789")
        val service = CourseCreationService(database)
        val original = service.proposeOutline(listOf("book-a")).single()
        val overlapping = original.copy(
            chapterId = null,
            title = "Пересекающаяся тема",
            startOffset = 2L,
            endOffset = 8L
        )
        val error = runCatching {
            service.createCourseFromOutline("Курс", listOf(original, overlapping))
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertTrue(database.courseDao().getAllCoursesOnce().isEmpty())
    }

    @Test
    fun rejectsChapterIdThatBelongsToAnotherBook() = runBlocking {
        addBook("book-a", "Первая книга", "Первый материал.")
        addBook("book-b", "Вторая книга", "Второй материал.")
        val service = CourseCreationService(database)
        val outline = service.proposeOutline(listOf("book-a"))
            .map { it.copy(chapterId = "chapter-book-b") }

        val error = runCatching {
            service.createCourseFromOutline("Курс", outline)
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertTrue(database.courseDao().getAllCoursesOnce().isEmpty())
    }

    @Test
    fun rejectsEmptyExtractedSourceFile() = runBlocking {
        addBook("book-empty", "Пустая книга", "")
        val error = runCatching {
            CourseCreationService(database).proposeOutline(listOf("book-empty"))
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun serializesAllJsonControlCharactersAndQuotesSafely() = runBlocking {
        addBook("book-a", "Книга", "Материал.")
        val service = CourseCreationService(database)
        val outline = service.proposeOutline(listOf("book-a"))
        val unsafeTitle = "Курс\u0001\n\"тест\""
        val courseId = service.createCourseFromOutline(unsafeTitle, outline)
        val course = database.courseDao().getCourse(courseId)!!
        val json = database.courseDao().getVersions(courseId).single().structureJson

        assertEquals(unsafeTitle, course.title)
        assertTrue(json.contains("\\u0001"))
        assertTrue(json.contains("\\n"))
        assertTrue(json.contains("\\\""))
        assertFalse(json.any { it.code in 0..31 })
    }

    @Test
    fun sourceOffsetsUseDecodedStringIndicesForSupplementaryUnicode() = runBlocking {
        val source = "А😀Б"
        addBook("book-unicode", "Unicode", source)
        val service = CourseCreationService(database)
        val outline = service.proposeOutline(listOf("book-unicode"))
        assertEquals(source.length.toLong(), outline.single().endOffset)

        val courseId = service.createCourseFromOutline("Unicode", outline)
        val versionId = database.courseDao().getCourse(courseId)!!.activeVersionId!!
        val lesson = database.courseDao().getLessons(versionId).single()
        assertEquals(source, lesson.content)
        assertEquals(0L, lesson.sourceStartOffset)
        assertEquals(source.length.toLong(), lesson.sourceEndOffset)
    }

    private suspend fun addBook(id: String, title: String, text: String) {
        val file = File.createTempFile("knowle-course-", ".txt")
        file.writeText(text, Charsets.UTF_8)
        sourceFiles += file
        database.libraryDao().insertBook(
            BookEntity(
                id = id, title = title, author = null, format = "FB2",
                language = "ru", description = null, importedAt = 1L,
                status = "IMPORTED", originalFileId = null
            )
        )
        database.libraryDao().upsertBookFile(
            BookFileEntity(
                id = "extracted-$id", bookId = id, filePath = file.absolutePath,
                fileSize = file.length(), checksum = "checksum-$id",
                fileType = "EXTRACTED_TEXT", createdAt = 1L
            )
        )
        database.libraryDao().insertChapters(
            listOf(
                BookChapterEntity(
                    id = "chapter-$id", bookId = id, parentId = null,
                    title = "Раздел $title", position = 0,
                    startOffset = 0L, endOffset = text.length.toLong(),
                    processingStatus = "READY"
                )
            )
        )
    }

}
