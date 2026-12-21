package com.knowle.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "courses",
    foreignKeys = [ForeignKey(
        entity = BookEntity::class,
        parentColumns = ["id"],
        childColumns = ["bookId"],
        onDelete = ForeignKey.SET_NULL
    )],
    indices = [Index("bookId"), Index("updatedAt"), Index("status")]
)
data class CourseEntity(
    @PrimaryKey val id: String,
    val bookId: String?,
    val title: String,
    val description: String?,
    val difficulty: String,
    val status: String,
    val createdAt: Long,
    val updatedAt: Long,
    val activeVersionId: String?
)

@Entity(
    tableName = "course_versions",
    foreignKeys = [ForeignKey(
        entity = CourseEntity::class,
        parentColumns = ["id"],
        childColumns = ["courseId"],
        onDelete = ForeignKey.RESTRICT
    )],
    indices = [Index("courseId"), Index(value = ["courseId", "versionNumber"], unique = true)]
)
data class CourseVersionEntity(
    @PrimaryKey val id: String,
    val courseId: String,
    val versionNumber: Int,
    val title: String,
    val structureJson: String,
    val createdAt: Long,
    val isActive: Boolean
)
