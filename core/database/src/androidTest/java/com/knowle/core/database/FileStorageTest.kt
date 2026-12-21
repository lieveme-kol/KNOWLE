package com.knowle.core.database

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest

class FileStorageTest {
    @Test
    fun savesBookAndReturnsMatchingSha256() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = FileStorage(context)
        val bytes = "KNOWLE test book".toByteArray()

        val stored = storage.saveBook(
            bookId = "test-book",
            displayName = "sample.fb2",
            input = ByteArrayInputStream(bytes)
        )

        val expected = MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }

        assertTrue(File(stored.path).isFile)
        assertEquals(bytes.size.toLong(), stored.size)
        assertEquals(expected, stored.sha256)
        File(stored.path).delete()
    }

    @Test
    fun replacementLeavesOnlyCompleteFile() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = FileStorage(context)
        val first = "old content".toByteArray()
        val second = "new complete content".toByteArray()

        val original = storage.saveBook("replace-test", "book.fb2", ByteArrayInputStream(first))
        val replaced = storage.saveBook("replace-test", "book.fb2", ByteArrayInputStream(second))

        assertEquals(original.path, replaced.path)
        assertEquals(second.size.toLong(), replaced.size)
        assertEquals(second.toList(), File(replaced.path).readBytes().toList())
        File(replaced.path).delete()
    }
}
