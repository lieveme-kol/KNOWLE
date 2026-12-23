package com.knowle.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "course_sources",
    foreignKeys = [
        ForeignKey(entity = CourseEntity::class, parentColumns = ["id"], childColumns = ["courseId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = BookEntity::class, parentColumns = ["id"], childColumns = ["bookId"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [Index("courseId"), Index("bookId"), Index(value = ["courseId", "bookId"], unique = true)]
)
data class CourseSourceEntity(
    @PrimaryKey val id: String,
    val courseId: String,
    val bookId: String,
    val addedAt: Long
)

@Entity(
    tableName = "course_topics",
    foreignKeys = [
        ForeignKey(entity = CourseEntity::class, parentColumns = ["id"], childColumns = ["courseId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = CourseVersionEntity::class, parentColumns = ["id"], childColumns = ["versionId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = CourseTopicEntity::class, parentColumns = ["id"], childColumns = ["parentTopicId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("courseId"), Index("versionId"), Index("parentTopicId"), Index(value = ["versionId", "position"], unique = true)]
)
data class CourseTopicEntity(
    @PrimaryKey val id: String,
    val courseId: String,
    val versionId: String,
    val parentTopicId: String?,
    val title: String,
    val description: String?,
    val position: Int
)

@Entity(
    tableName = "course_lessons",
    foreignKeys = [
        ForeignKey(entity = CourseEntity::class, parentColumns = ["id"], childColumns = ["courseId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = CourseVersionEntity::class, parentColumns = ["id"], childColumns = ["versionId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = CourseTopicEntity::class, parentColumns = ["id"], childColumns = ["topicId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = BookEntity::class, parentColumns = ["id"], childColumns = ["sourceBookId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = BookChapterEntity::class, parentColumns = ["id"], childColumns = ["sourceChapterId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("courseId"), Index("versionId"), Index("topicId"), Index("sourceBookId"), Index("sourceChapterId"), Index(value = ["topicId", "position"], unique = true)]
)
data class CourseLessonEntity(
    @PrimaryKey val id: String,
    val courseId: String,
    val versionId: String,
    val topicId: String,
    val title: String,
    val content: String,
    val sourceBookId: String,
    val sourceChapterId: String?,
    val sourceStartOffset: Long,
    val sourceEndOffset: Long,
    val position: Int,
    val status: String,
    val createdAt: Long
)
