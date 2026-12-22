package com.knowle.feature.reader

import com.knowle.core.database.KnowleDatabase
import com.knowle.core.database.entity.BookFileEntity

suspend fun findOriginalBookFile(database: KnowleDatabase, bookId: String): BookFileEntity {
    val files = database.libraryDao().getBookFiles(bookId)
    return files.firstOrNull { it.fileType.equals("PDF", true) || it.fileType.equals("FB2", true) || it.fileType.equals("FB2.ZIP", true) }
        ?: throw IllegalStateException("Оригинальный файл книги не найден")
}