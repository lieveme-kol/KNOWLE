package com.knowle.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.knowle.core.database.entity.BookEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import kotlinx.coroutines.runBlocking
import org.robolectric.RobolectricTestRunner
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class KnowleDatabasePersistenceTest {
    @Test
    fun dataSurvivesClosingAndReopeningDatabase() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "knowle-persistence-${UUID.randomUUID()}.db"
        val book = BookEntity(
            id = "persistent-book",
            title = "Persistent book",
            author = null,
            format = "FB2",
            language = "ru",
            description = null,
            importedAt = 1234L,
            status = "IMPORTED",
            originalFileId = null
        )

        val firstDatabase = Room.databaseBuilder(
            context, KnowleDatabase::class.java, databaseName
        ).allowMainThreadQueries().build()

        try {
            firstDatabase.libraryDao().insertBook(book)
        } finally {
            firstDatabase.close()
        }

        val reopenedDatabase = Room.databaseBuilder(
            context, KnowleDatabase::class.java, databaseName
        ).allowMainThreadQueries().build()

        try {
            assertEquals(book, reopenedDatabase.libraryDao().getBook("persistent-book"))
        } finally {
            reopenedDatabase.close()
            context.deleteDatabase(databaseName)
        }
    }
}
