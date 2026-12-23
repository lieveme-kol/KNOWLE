package com.knowle.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.knowle.core.database.dao.CourseDao
import com.knowle.core.database.dao.LibraryDao
import com.knowle.core.database.entity.BookChapterEntity
import com.knowle.core.database.entity.BookEntity
import com.knowle.core.database.entity.BookFileEntity
import com.knowle.core.database.entity.CourseEntity
import com.knowle.core.database.entity.CourseVersionEntity
import com.knowle.core.database.entity.CourseSourceEntity
import com.knowle.core.database.entity.CourseTopicEntity
import com.knowle.core.database.entity.CourseLessonEntity
import com.knowle.core.database.entity.ImportJobEntity

@Database(
    entities = [
        BookEntity::class, BookFileEntity::class, BookChapterEntity::class,
        ImportJobEntity::class, CourseEntity::class, CourseVersionEntity::class,
        CourseSourceEntity::class, CourseTopicEntity::class, CourseLessonEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class KnowleDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
    abstract fun courseDao(): CourseDao
}
