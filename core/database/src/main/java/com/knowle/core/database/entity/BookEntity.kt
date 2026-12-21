package com.knowle.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey val id: String,
    val title: String,
    val author: String?,
    val format: String,
    val language: String?,
    val description: String?,
    val importedAt: Long,
    val status: String,
    val originalFileId: String?
)

@Entity(tableName = "book_files")
data class BookFileEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val filePath: String,
    val fileSize: Long,
    val checksum: String,
    val fileType: String,
    val createdAt: Long
)

@Entity(tableName = "book_chapters")
data class BookChapterEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val parentId: String?,
    val title: String,
    val position: Int,
    val startOffset: Long,
    val endOffset: Long,
    val processingStatus: String
)

@Entity(tableName = "import_jobs")
data class ImportJobEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val currentStage: String,
    val progressPercent: Int,
    val lastCompletedChapter: String?,
    val startedAt: Long,
    val updatedAt: Long,
    val status: String,
    val errorCode: String?
)
