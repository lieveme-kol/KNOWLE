package com.knowle.feature.importing

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import com.knowle.core.database.FileStorage
import com.knowle.core.database.KnowleDatabase
import com.knowle.core.database.entity.BookChapterEntity
import com.knowle.core.database.entity.BookEntity
import com.knowle.core.database.entity.BookFileEntity
import com.knowle.core.database.entity.ImportJobEntity
import java.util.UUID
import java.io.ByteArrayInputStream

sealed interface ImportResult {
    data class Imported(val bookId: String, val title: String, val chapterCount: Int) : ImportResult
    data class Duplicate(val bookId: String, val title: String) : ImportResult
}

class Fb2ImportService(
    private val resolver: ContentResolver,
    private val database: KnowleDatabase,
    private val storage: FileStorage,
    private val parser: Fb2Parser = Fb2Parser()
) {
    suspend fun import(uri: Uri): ImportResult {
        val metadata = readMetadata(uri)
        val lowerName = metadata.first.lowercase()
        val zipped = lowerName.endsWith(".zip") || metadata.second?.contains("zip", true) == true
        require(lowerName.endsWith(".fb2") || zipped) {
            "Поддерживаются только файлы FB2 и FB2.ZIP"
        }
        val parsed = resolver.openInputStream(uri)?.use { parser.parse(it, zipped) }
            ?: throw IllegalArgumentException("Не удалось открыть выбранный файл")

        val bookId = UUID.randomUUID().toString()
        val stored = resolver.openInputStream(uri)?.use {
            storage.saveBook(bookId, metadata.first, it)
        } ?: throw IllegalArgumentException("Не удалось повторно открыть файл для сохранения")

        val duplicate = database.libraryDao().findBookByChecksum(stored.sha256)
        if (duplicate != null) {
            storage.bookDirectory(bookId).deleteRecursively()
            return ImportResult.Duplicate(duplicate.id, duplicate.title)
        }

        val extracted = storage.saveBook(bookId, "extracted.txt", ByteArrayInputStream(parsed.plainText.toByteArray(Charsets.UTF_8)))

        val now = System.currentTimeMillis()
        val book = BookEntity(
            id = bookId,
            title = parsed.title,
            author = parsed.author,
            format = if (zipped) "FB2.ZIP" else "FB2",
            language = parsed.language,
            description = parsed.description,
            importedAt = now,
            status = "IMPORTED",
            originalFileId = bookId
        )
        val files = listOf(
            BookFileEntity(
                id = UUID.randomUUID().toString(),
                bookId = bookId,
                filePath = stored.path,
                fileSize = stored.size,
                checksum = stored.sha256,
                fileType = if (zipped) "FB2.ZIP" else "FB2",
                createdAt = now
            ),
            BookFileEntity(
                id = UUID.randomUUID().toString(),
                bookId = bookId,
                filePath = extracted.path,
                fileSize = extracted.size,
                checksum = extracted.sha256,
                fileType = "EXTRACTED_TEXT",
                createdAt = now
            )
        )
        val chapters = parsed.chapters.map {
            BookChapterEntity(
                id = UUID.randomUUID().toString(),
                bookId = bookId,
                parentId = null,
                title = it.title,
                position = it.position,
                startOffset = it.startOffset,
                endOffset = it.endOffset,
                processingStatus = "IMPORTED"
            )
        }.ifEmpty {
            listOf(BookChapterEntity(
                id = UUID.randomUUID().toString(),
                bookId = bookId,
                parentId = null,
                title = "Полный текст",
                position = 0,
                startOffset = 0,
                endOffset = parsed.plainText.length.toLong(),
                processingStatus = "IMPORTED"
            ))
        }
        val job = ImportJobEntity(
            id = UUID.randomUUID().toString(),
            bookId = bookId,
            currentStage = "COMPLETED",
            progressPercent = 100,
            lastCompletedChapter = chapters.lastOrNull()?.id,
            startedAt = now,
            updatedAt = now,
            status = "COMPLETED",
            errorCode = null
        )
        try {
            database.libraryDao().insertImportedBook(book, files, chapters, job)
        } catch (error: Throwable) {
            storage.bookDirectory(bookId).deleteRecursively()
            throw error
        }
        return ImportResult.Imported(bookId, parsed.title, chapters.size)
    }

    private fun readMetadata(uri: Uri): Pair<String, String?> {
        var name = "book.fb2"
        var mime: String? = resolver.getType(uri)
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) name = cursor.getString(index) ?: name
            }
        }
        return name to mime
    }
}
