package com.knowle.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.knowle.core.database.entity.BookEntity
import com.knowle.core.database.entity.BookFileEntity
import com.knowle.core.database.entity.BookChapterEntity
import com.knowle.core.database.entity.ImportJobEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {
    @Transaction
    suspend fun insertImportedBook(
        book: BookEntity,
        files: List<BookFileEntity>,
        chapters: List<BookChapterEntity>,
        job: ImportJobEntity
    ) {
        insertBook(book)
        files.forEach { upsertBookFile(it) }
        if (chapters.isNotEmpty()) insertChapters(chapters)
        saveImportJob(job)
    }

    @Query("SELECT * FROM books ORDER BY importedAt DESC")
    fun observeBooks(): Flow<List<BookEntity>>

    @Query("SELECT books.* FROM books INNER JOIN book_files ON books.id = book_files.bookId WHERE book_files.checksum = :checksum LIMIT 1")
    suspend fun findBookByChecksum(checksum: String): BookEntity?

    @Query("SELECT * FROM books WHERE id = :id LIMIT 1")
    suspend fun getBook(id: String): BookEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBook(book: BookEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookFile(file: BookFileEntity)

    @Query("SELECT * FROM book_files WHERE bookId = :bookId")
    suspend fun getBookFiles(bookId: String): List<BookFileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChapters(chapters: List<BookChapterEntity>)

    @Query("SELECT * FROM book_chapters WHERE bookId = :bookId ORDER BY position")
    suspend fun getChapters(bookId: String): List<BookChapterEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveImportJob(job: ImportJobEntity)

    @Query("SELECT * FROM import_jobs WHERE bookId = :bookId ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getLatestImportJob(bookId: String): ImportJobEntity?
}
