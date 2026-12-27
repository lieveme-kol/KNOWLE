package com.knowle.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "assessment_attempts",
    foreignKeys = [ForeignKey(entity = CourseEntity::class, parentColumns = ["id"], childColumns = ["courseId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("courseId"), Index("completedAt")]
)
data class AssessmentAttemptEntity(
    @PrimaryKey val id: String,
    val courseId: String,
    val lessonId: String?,
    val kind: String,
    val difficulty: Int,
    val questionCount: Int,
    val correctCount: Int,
    val scorePercent: Int,
    val masteryPercent: Int,
    val completedAt: Long,
    val durationSeconds: Long
)

@Entity(
    tableName = "assessment_answers",
    foreignKeys = [ForeignKey(entity = AssessmentAttemptEntity::class, parentColumns = ["id"], childColumns = ["attemptId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("attemptId"), Index("lessonId")]
)
data class AssessmentAnswerEntity(
    @PrimaryKey val id: String,
    val attemptId: String,
    val lessonId: String?,
    val questionType: String,
    val prompt: String,
    val optionsJson: String,
    val expectedAnswer: String,
    val explanation: String,
    val keywordsJson: String,
    val userAnswer: String,
    val isCorrect: Boolean,
    val awardedPoints: Int,
    val position: Int
)
