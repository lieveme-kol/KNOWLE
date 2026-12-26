package com.knowle.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.knowle.core.database.entity.AssessmentAttemptEntity
import com.knowle.core.database.entity.AssessmentAnswerEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AssessmentDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAttempt(attempt: AssessmentAttemptEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAnswers(answers: List<AssessmentAnswerEntity>)

    @Transaction
    suspend fun saveAttempt(attempt: AssessmentAttemptEntity, answers: List<AssessmentAnswerEntity>) {
        require(answers.size == attempt.questionCount) { "Количество ответов не совпадает с числом вопросов" }
        insertAttempt(attempt)
        if (answers.isNotEmpty()) insertAnswers(answers)
    }

    @Query("SELECT * FROM assessment_attempts WHERE courseId = :courseId ORDER BY completedAt DESC")
    fun observeAttempts(courseId: String): Flow<List<AssessmentAttemptEntity>>

    @Query("SELECT * FROM assessment_attempts WHERE courseId = :courseId ORDER BY completedAt DESC")
    suspend fun getAttempts(courseId: String): List<AssessmentAttemptEntity>

    @Query("SELECT * FROM assessment_answers WHERE attemptId = :attemptId ORDER BY position")
    suspend fun getAnswers(attemptId: String): List<AssessmentAnswerEntity>

    @Query("SELECT AVG(scorePercent) FROM assessment_attempts WHERE courseId = :courseId AND lessonId = :lessonId")
    suspend fun lessonAverage(courseId: String, lessonId: String): Double?

    @Query("SELECT COUNT(*) FROM assessment_attempts WHERE courseId = :courseId AND lessonId = :lessonId")
    suspend fun lessonAttemptCount(courseId: String, lessonId: String): Int
}
