package com.knowle.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "courses")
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

@Entity(tableName = "course_versions")
data class CourseVersionEntity(
    @PrimaryKey val id: String,
    val courseId: String,
    val versionNumber: Int,
    val title: String,
    val structureJson: String,
    val createdAt: Long,
    val isActive: Boolean
)
