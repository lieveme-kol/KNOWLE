package com.knowle.feature.importing

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.knowle.core.database.FileStorage
import com.knowle.core.database.KnowleDatabase
import com.knowle.core.database.entity.*
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.UUID

class PdfImportService(
    context: Context,
    private val resolver: ContentResolver,
    private val database: KnowleDatabase,
    private val storage: FileStorage
) {
    private val appContext = context.applicationContext

    suspend fun import(uri: Uri): ImportResult {
        val metadata = readMetadata(uri)
        require(metadata.first.endsWith(".pdf", true) || resolver.getType(uri).equals("application/pdf", true)) {
            "Выбранный файл не является PDF"
        }
        require(metadata.second == null || metadata.second in 1..MAX_BYTES) {
            "PDF слишком большой. Максимальный размер: 80 МБ"
        }
        val bytes = resolver.openInputStream(uri)?.use { readBounded(it) }
            ?: throw IllegalArgumentException("Не удалось открыть PDF-файл")
        require(bytes.isNotEmpty()) { "PDF-файл пустой" }

        PDFBoxResourceLoader.init(appContext)
        val documentData = PDDocument.load(ByteArrayInputStream(bytes)).use { document ->
            require(!document.isEncrypted) { "PDF защищён паролем. Сними защиту с файла" }
            val pageCount = document.numberOfPages
            require(pageCount in 1..MAX_PAGES) { "В PDF должно быть от 1 до $MAX_PAGES страниц" }
            val stripper = PDFTextStripper()
            val text = StringBuilder()
            val chapters = mutableListOf<ParsedChapter>()
            for (firstPage in 1..pageCount step PAGES_PER_CHAPTER) {
                val start = text.length.toLong()
                val lastPage = minOf(firstPage + PAGES_PER_CHAPTER - 1, pageCount)
                stripper.startPage = firstPage
                stripper.endPage = lastPage
                text.append(stripper.getText(document).trim()).append('\n')
                val end = text.length.toLong()
                if (end > start) chapters.add(ParsedChapter("Страницы $firstPage-$lastPage", chapters.size, start, end))
                require(text.length <= MAX_CHARS) { "Извлечённый текст слишком большой для импорта" }
            }
            require(text.isNotBlank()) { "В PDF не найден текст. Возможно, это скан: для таких файлов понадобится OCR" }
            val info = document.documentInformation
            Triple(
                info.title?.takeIf { it.isNotBlank() } ?: metadata.first.removeSuffix(".pdf"),
                info.author?.takeIf { it.isNotBlank() },
                text.toString() to chapters
            )
        }

        val bookId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        try {
            val original = storage.saveBook(bookId, metadata.first, ByteArrayInputStream(bytes))
            val duplicate = database.libraryDao().findBookByChecksum(original.sha256)
            if (duplicate != null) {
                storage.bookDirectory(bookId).deleteRecursively()
                return ImportResult.Duplicate(duplicate.id, duplicate.title)
            }
            val extracted = storage.saveBook(bookId, "extracted.txt", ByteArrayInputStream(documentData.third.first.toByteArray(Charsets.UTF_8)))
            val book = BookEntity(bookId, documentData.first, documentData.second, "PDF", null, null, now, "IMPORTED", bookId)
            val files = listOf(
                BookFileEntity(UUID.randomUUID().toString(), bookId, original.path, original.size, original.sha256, "PDF", now),
                BookFileEntity(UUID.randomUUID().toString(), bookId, extracted.path, extracted.size, extracted.sha256, "EXTRACTED_TEXT", now)
            )
            val chapters = documentData.third.second.map {
                BookChapterEntity(UUID.randomUUID().toString(), bookId, null, it.title, it.position, it.startOffset, it.endOffset, "IMPORTED")
            }
            val job = ImportJobEntity(UUID.randomUUID().toString(), bookId, "COMPLETED", 100, chapters.lastOrNull()?.id, now, now, "COMPLETED", null)
            database.libraryDao().insertImportedBook(book, files, chapters, job)
        } catch (error: Throwable) {
            storage.bookDirectory(bookId).deleteRecursively()
            throw error
        }
        return ImportResult.Imported(bookId, documentData.first, documentData.third.second.size)
    }

    private fun readMetadata(uri: Uri): Pair<String, Long?> {
        var name = "book.pdf"
        var size: Long? = null
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val ni = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val si = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (ni >= 0) name = cursor.getString(ni) ?: name
                if (si >= 0 && !cursor.isNull(si)) size = cursor.getLong(si)
            }
        }
        return name to size
    }

    private fun readBounded(input: java.io.InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= MAX_BYTES) { "PDF слишком большой. Максимальный размер: 80 МБ" }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private companion object {
        const val MAX_BYTES = 80L * 1024 * 1024
        const val MAX_PAGES = 2000
        const val MAX_CHARS = 20_000_000
        const val PAGES_PER_CHAPTER = 10
    }
}
