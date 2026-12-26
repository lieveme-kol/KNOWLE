package com.knowle.core.database

import android.content.Context
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class CourseMigrationsTest {
    @Test
    fun migration2To3CreatesAssessmentTablesWithoutLosingCourses() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "knowle-assessment-migration-${UUID.randomUUID()}.db"
        val configuration = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(name)
            .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE courses (id TEXT NOT NULL PRIMARY KEY)")
                    db.execSQL("INSERT INTO courses(id) VALUES ('existing-course')")
                }
                override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }).build()
        val helper = FrameworkSQLiteOpenHelperFactory().create(configuration)
        try {
            val db = helper.writableDatabase
            MIGRATION_2_3.migrate(db)
            db.query("SELECT COUNT(*) FROM courses WHERE id = 'existing-course'").use { cursor ->
                check(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
            db.query("SELECT name FROM sqlite_master WHERE type='table' AND name IN ('assessment_attempts','assessment_answers')").use { cursor ->
                var count = 0
                while (cursor.moveToNext()) count++
                assertEquals(2, count)
            }
            db.query("PRAGMA foreign_key_check").use { cursor ->
                assertEquals(false, cursor.moveToFirst())
            }
        } finally {
            helper.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun migrationPreservesExistingCourseAndBackfillsItsSource() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "knowle-migration-${UUID.randomUUID()}.db"
        val configuration = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(name)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE books (id TEXT NOT NULL PRIMARY KEY)")
                    db.execSQL("CREATE TABLE book_files (id TEXT NOT NULL PRIMARY KEY, bookId TEXT NOT NULL, filePath TEXT NOT NULL)")
                    db.execSQL("CREATE TABLE courses (id TEXT NOT NULL PRIMARY KEY, bookId TEXT, updatedAt INTEGER NOT NULL)")
                    db.execSQL("CREATE TABLE course_versions (id TEXT NOT NULL PRIMARY KEY)")
                    db.execSQL("CREATE TABLE book_chapters (id TEXT NOT NULL PRIMARY KEY)")
                }
                override fun onUpgrade(
                    db: androidx.sqlite.db.SupportSQLiteDatabase,
                    oldVersion: Int,
                    newVersion: Int
                ) = Unit
            })
            .build()
        val helper = FrameworkSQLiteOpenHelperFactory().create(configuration)
        try {
            val db = helper.writableDatabase
            db.execSQL("INSERT INTO books(id) VALUES ('book-existing')")
            db.execSQL("INSERT INTO book_files(id, bookId, filePath) VALUES ('file-existing', 'book-existing', '/private/book.fb2')")
            db.execSQL("INSERT INTO book_chapters(id) VALUES ('chapter-existing')")
            db.execSQL("INSERT INTO courses(id, bookId, updatedAt) VALUES ('course-existing', 'book-existing', 12345)")
            db.execSQL("INSERT INTO course_versions(id) VALUES ('version-existing')")

            MIGRATION_1_2.migrate(db)

            db.query("SELECT bookId FROM course_sources WHERE courseId = 'course-existing'").use { cursor ->
                check(cursor.moveToFirst())
                assertEquals("book-existing", cursor.getString(0))
            }
            db.query("SELECT COUNT(*) FROM courses WHERE id = 'course-existing'").use { cursor ->
                check(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
            db.query("SELECT COUNT(*) FROM book_files WHERE id = 'file-existing'").use { cursor ->
                check(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
            db.query("SELECT COUNT(*) FROM book_chapters WHERE id = 'chapter-existing'").use { cursor ->
                check(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
            db.query("SELECT COUNT(*) FROM course_versions WHERE id = 'version-existing'").use { cursor ->
                check(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
            db.query("PRAGMA foreign_key_check").use { cursor ->
                assertEquals("Migration must not create broken foreign-key references", false, cursor.moveToFirst())
            }
        } finally {
            helper.close()
            context.deleteDatabase(name)
        }
    }
}
