package com.knowle.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.knowle.core.database.entity.BookEntity
import com.knowle.core.database.entity.BookFileEntity
import com.knowle.core.database.entity.BookChapterEntity
import com.knowle.core.database.entity.ImportJobEntity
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
