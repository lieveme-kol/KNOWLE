package com.knowle.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.knowle.core.database.entity.BookEntity
import com.knowle.core.database.entity.BookFileEntity
import com.knowle.core.database.entity.BookChapterEntity
import com.knowle.core.database.entity.ImportJobEntity
import com.knowle.core.database.entity.CourseEntity
import com.knowle.core.database.entity.AssessmentAttemptEntity
import com.knowle.core.database.entity.AssessmentAnswerEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class KnowleDatabaseTest {
    private lateinit var database: KnowleDatabase

    @Before
    fun createDatabase() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            KnowleDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun bookAndFileArePersistedAndReadable() = runBlocking {
        val book = BookEntity(
            id = "book-1",
            title = "Тестовая книга",
            author = "Автор",
            format = "FB2",
            language = "ru",
            description = null,
            importedAt = 1000L,
            status = "IMPORTED",
            originalFileId = "file-1"
        )
        database.libraryDao().insertBook(book)
        database.libraryDao().upsertBookFile(
            BookFileEntity(
                id = "file-1",
                bookId = "book-1",
                filePath = "/test/book.fb2",
                fileSize = 1024L,
                checksum = "abc123",
                fileType = "FB2",
                createdAt = 1000L
            )
        )
        assertEquals(book, database.libraryDao().getBook("book-1"))
        assertEquals(1, database.libraryDao().getBookFiles("book-1").size)
    }

    @Test
    fun deletingUnreferencedBookRemovesItsDatabaseRows() = runBlocking {
        val book = BookEntity(
            id = "book-delete",
            title = "Удаляемая книга",
            author = null,
            format = "FB2",
            language = "ru",
            description = null,
            importedAt = 2000L,
            status = "IMPORTED",
            originalFileId = "book-delete"
        )
        database.libraryDao().insertBook(book)
        database.libraryDao().upsertBookFile(
            BookFileEntity("file-delete", "book-delete", "/test/book.fb2", 10L, "checksum", "FB2", 2000L)
        )
        database.libraryDao().insertChapters(
            listOf(BookChapterEntity("chapter-delete", "book-delete", null, "Глава", 0, 0L, 10L, "IMPORTED"))
        )
        database.libraryDao().saveImportJob(
            ImportJobEntity("job-delete", "book-delete", "COMPLETED", 100, "chapter-delete", 2000L, 2000L, "COMPLETED", null)
        )

        assertEquals(true, database.libraryDao().deleteBookIfUnreferenced("book-delete"))
        assertEquals(null, database.libraryDao().getBook("book-delete"))
        assertEquals(0, database.libraryDao().getBookFiles("book-delete").size)
        assertEquals(0, database.libraryDao().getChapters("book-delete").size)
        assertEquals(null, database.libraryDao().getLatestImportJob("book-delete"))
    }

    @Test
    fun assessmentAttemptAndAnswersPersistTogether() = runBlocking {
        database.courseDao().insertCourse(
            CourseEntity("course-assessment", null, "Тестовый курс", null, "BASIC", "ACTIVE", 1L, 1L, null)
        )
        val attempt = AssessmentAttemptEntity(
            "attempt-1", "course-assessment", "lesson-1", "LESSON", 1,
            2, 1, 70, 50, 1000L, 30L
        )
        val answers = listOf(
            AssessmentAnswerEntity("answer-1", "attempt-1", "lesson-1", "CHOICE", "Вопрос?", "[]", "Ответ", "Пояснение", "[]", "Ответ", true, 100, 0),
            AssessmentAnswerEntity("answer-2", "attempt-1", "lesson-1", "EXPLAIN", "Объясни?", "[]", "Смысл", "Неполно", "[]", "Текст", false, 40, 1)
        )
        database.assessmentDao().saveAttempt(attempt, answers)
        assertEquals(1, database.assessmentDao().getAttempts("course-assessment").size)
        assertEquals(2, database.assessmentDao().getAnswers("attempt-1").size)
    }

    @Test
    fun foreignKeyPreventsOrphanBookFile() = runBlocking {
        val error = runCatching {
            database.libraryDao().upsertBookFile(
                BookFileEntity(
                    id = "file-orphan",
                    bookId = "missing-book",
                    filePath = "/test/orphan.fb2",
                    fileSize = 1L,
                    checksum = "none",
                    fileType = "FB2",
                    createdAt = 1000L
                )
            )
        }.exceptionOrNull()
        assertNotNull("A file without its parent book must be rejected", error)
    }
}
