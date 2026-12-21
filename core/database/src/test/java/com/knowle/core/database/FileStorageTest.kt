package com.knowle.core.database

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.ByteArrayInputStream
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
class FileStorageTest {
    @Test
    fun savesBookAndReturnsMatchingSha256() {
        val storage = FileStorage(ApplicationProvider.getApplicationContext<Context>())
        val bytes = "KNOWLE test book".toByteArray()
        val stored = storage.saveBook("test-book", "sample.fb2", ByteArrayInputStream(bytes))
        val expected = MessageDigest.getInstance("SHA-256")
            .digest(bytes).joinToString("") { "%02x".format(it) }

        assertTrue(File(stored.path).isFile)
        assertEquals(bytes.size.toLong(), stored.size)
        assertEquals(expected, stored.sha256)
    }

    @Test
    fun replacementLeavesOnlyCompleteFile() {
        val storage = FileStorage(ApplicationProvider.getApplicationContext<Context>())
        val first = "old content".toByteArray()
        val second = "new complete content".toByteArray()
        val original = storage.saveBook("replace-test", "book.fb2", ByteArrayInputStream(first))
        val replaced = storage.saveBook("replace-test", "book.fb2", ByteArrayInputStream(second))

        assertEquals(original.path, replaced.path)
        assertEquals(second.size.toLong(), replaced.size)
        assertEquals(second.toList(), File(replaced.path).readBytes().toList())
    }
}
