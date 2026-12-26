package com.knowle.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.knowle.core.database.entity.CourseEntity
import com.knowle.core.database.entity.CourseVersionEntity
import com.knowle.core.database.entity.CourseSourceEntity
import com.knowle.core.database.entity.CourseTopicEntity
import com.knowle.core.database.entity.CourseLessonEntity
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface CourseDao {
    @Transaction
    suspend fun insertCourseStructure(
        course: CourseEntity,
        version: CourseVersionEntity,
        sources: List<CourseSourceEntity>,
        topics: List<CourseTopicEntity>,
        lessons: List<CourseLessonEntity>
    ) {
        insertCourse(course)
        saveVersion(version)
        if (sources.isNotEmpty()) insertSources(sources)
        if (topics.isNotEmpty()) insertTopics(topics)
        if (lessons.isNotEmpty()) insertLessons(lessons)
    }

    @Query("SELECT * FROM courses WHERE id = :courseId LIMIT 1")
    suspend fun getCourse(courseId: String): CourseEntity?

    @Query("SELECT * FROM courses")
    suspend fun getAllCoursesOnce(): List<CourseEntity>

    @Query("SELECT * FROM course_topics WHERE versionId = :versionId ORDER BY position")
    suspend fun getTopics(versionId: String): List<CourseTopicEntity>

    @Query("SELECT * FROM course_sources WHERE courseId = :courseId ORDER BY addedAt")
    suspend fun getSources(courseId: String): List<CourseSourceEntity>

    @Query("SELECT course_lessons.* FROM course_lessons INNER JOIN course_topics ON course_topics.id = course_lessons.topicId WHERE course_lessons.versionId = :versionId ORDER BY course_topics.position, course_lessons.position")
    suspend fun getLessons(versionId: String): List<CourseLessonEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSources(sources: List<CourseSourceEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTopics(topics: List<CourseTopicEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLessons(lessons: List<CourseLessonEntity>)

    @Query("UPDATE courses SET activeVersionId = :versionId, title = (SELECT title FROM course_versions WHERE id = :versionId), updatedAt = :updatedAt WHERE id = :courseId")
    suspend fun activateVersion(courseId: String, versionId: String, updatedAt: Long)

    @Transaction
    suspend fun restoreVersion(courseId: String, versionId: String, updatedAt: Long) {
        require(getVersion(courseId, versionId) != null) { "Версия курса не найдена" }
        deactivateVersions(courseId)
        markVersionActive(versionId, courseId)
        activateVersion(courseId, versionId, updatedAt)
    }

    @Query("UPDATE course_versions SET isActive = 1 WHERE id = :versionId AND courseId = :courseId")
    suspend fun markVersionActive(versionId: String, courseId: String)

    @Transaction
    suspend fun insertNextVersion(
        courseId: String,
        version: CourseVersionEntity,
        topics: List<CourseTopicEntity>,
        lessons: List<CourseLessonEntity>,
        sources: List<CourseSourceEntity>,
        updatedAt: Long
    ) {
        deactivateVersions(courseId)
        saveVersion(version)
        if (topics.isNotEmpty()) insertTopics(topics)
        if (lessons.isNotEmpty()) insertLessons(lessons)
        if (sources.isNotEmpty()) insertSources(sources)
        activateVersion(courseId, version.id, updatedAt)
    }

    @Query("UPDATE course_versions SET isActive = 0 WHERE courseId = :courseId")
    suspend fun deactivateVersions(courseId: String)

    @Query("SELECT * FROM courses ORDER BY updatedAt DESC")
    fun observeCourses(): Flow<List<CourseEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCourse(course: CourseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveVersion(version: CourseVersionEntity)

    @Query("SELECT * FROM course_versions WHERE courseId = :courseId ORDER BY versionNumber DESC")
    suspend fun getVersions(courseId: String): List<CourseVersionEntity>

    @Query("SELECT * FROM course_versions WHERE courseId = :courseId AND id = :versionId LIMIT 1")
    suspend fun getVersion(courseId: String, versionId: String): CourseVersionEntity?
}
