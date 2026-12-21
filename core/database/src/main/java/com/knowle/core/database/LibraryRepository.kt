package com.knowle.core.database

import com.knowle.core.database.dao.LibraryDao
import com.knowle.core.database.entity.BookChapterEntity
import com.knowle.core.database.entity.BookEntity
import com.knowle.core.database.entity.BookFileEntity
import com.knowle.core.database.entity.ImportJobEntity
import kotlinx.coroutines.flow.Flow

class LibraryRepository(private val dao: LibraryDao) {
    fun observeBooks(): Flow<List<BookEntity>> = dao.observeBooks()

    suspend fun findBook(id: String): BookEntity? = dao.getBook(id)

    suspend fun addBook(book: BookEntity) = dao.insertBook(book)

    suspend fun registerFile(file: BookFileEntity) {
        require(file.fileSize >= 0L) { "File size cannot be negative" }
        require(file.checksum.isNotBlank()) { "File checksum is required" }
        dao.upsertBookFile(file)
    }

    suspend fun saveChapters(chapters: List<BookChapterEntity>) {
        require(chapters.all { it.startOffset >= 0L && it.endOffset >= it.startOffset }) {
            "Chapter offsets are invalid"
        }
        require(chapters.map { it.id }.distinct().size == chapters.size) {
            "Chapter IDs must be unique within a batch"
        }
        dao.insertChapters(chapters)
    }

    suspend fun saveImportState(job: ImportJobEntity) {
        require(job.progressPercent in 0..100) { "Progress must be between 0 and 100" }
        dao.saveImportJob(job)
    }

    suspend fun latestImportState(bookId: String): ImportJobEntity? =
        dao.getLatestImportJob(bookId)
}
