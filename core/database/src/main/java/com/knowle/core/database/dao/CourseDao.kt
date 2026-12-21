package com.knowle.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.knowle.core.database.entity.CourseEntity
import com.knowle.core.database.entity.CourseVersionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CourseDao {
    @Query("SELECT * FROM courses ORDER BY updatedAt DESC")
    fun observeCourses(): Flow<List<CourseEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCourse(course: CourseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveVersion(version: CourseVersionEntity)

    @Query("SELECT * FROM course_versions WHERE courseId = :courseId ORDER BY versionNumber DESC")
    suspend fun getVersions(courseId: String): List<CourseVersionEntity>
}
