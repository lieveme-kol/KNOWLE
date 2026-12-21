package com.knowle.core.database

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.UUID

class FileStorage(context: Context) {
    private val root = File(context.filesDir, "knowle").apply { check(mkdirs() || isDirectory) }
    private val books = File(root, "books").apply { check(mkdirs() || isDirectory) }
    private val images = File(root, "images").apply { check(mkdirs() || isDirectory) }
    private val temporary = File(root, "temp").apply { check(mkdirs() || isDirectory) }

    fun bookDirectory(bookId: String): File =
        File(books, safeSegment(bookId)).apply { check(mkdirs() || isDirectory) }

    fun imageDirectory(ownerId: String): File =
        File(images, safeSegment(ownerId)).apply { check(mkdirs() || isDirectory) }

    fun temporaryDirectory(): File = temporary

    fun saveBook(bookId: String, displayName: String, input: InputStream): StoredFile {
        val directory = bookDirectory(bookId)
        val destination = File(directory, safeSegment(displayName))
        val staging = File(directory, ".${UUID.randomUUID()}.part")
        val digest = MessageDigest.getInstance("SHA-256")
        var size = 0L

        try {
            FileOutputStream(staging).use { output ->
                input.buffered().use { source ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                        size += count
                    }
                }
                output.fd.sync()
            }
            try {
                Files.move(
                    staging.toPath(),
                    destination.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
                )
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(
                    staging.toPath(),
                    destination.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
                )
            }
            val checksum = digest.digest().joinToString("") { "%02x".format(it) }
            return StoredFile(destination.absolutePath, size, checksum)
        } catch (error: Throwable) {
            staging.delete()
            throw error
        }
    }

    private fun safeSegment(value: String): String =
        value.replace(Regex("[^A-Za-z0-9._-]"), "_").take(120).ifBlank { "file" }
}

data class StoredFile(val path: String, val size: Long, val sha256: String)
