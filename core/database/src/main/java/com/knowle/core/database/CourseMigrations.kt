package com.knowle.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Adds the normalized, versioned course outline while preserving the existing library and courses.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS course_sources (
                id TEXT NOT NULL PRIMARY KEY,
                courseId TEXT NOT NULL,
                bookId TEXT NOT NULL,
                addedAt INTEGER NOT NULL,
                FOREIGN KEY(courseId) REFERENCES courses(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(bookId) REFERENCES books(id) ON UPDATE NO ACTION ON DELETE RESTRICT
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS index_course_sources_courseId ON course_sources(courseId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_course_sources_bookId ON course_sources(bookId)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_course_sources_courseId_bookId ON course_sources(courseId, bookId)")
        db.execSQL("""
            INSERT OR IGNORE INTO course_sources(id, courseId, bookId, addedAt)
            SELECT lower(hex(randomblob(16))), id, bookId, updatedAt FROM courses WHERE bookId IS NOT NULL
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE IF NOT EXISTS course_topics (
                id TEXT NOT NULL PRIMARY KEY,
                courseId TEXT NOT NULL,
                versionId TEXT NOT NULL,
                parentTopicId TEXT,
                title TEXT NOT NULL,
                description TEXT,
                position INTEGER NOT NULL,
                FOREIGN KEY(courseId) REFERENCES courses(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(versionId) REFERENCES course_versions(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(parentTopicId) REFERENCES course_topics(id) ON UPDATE NO ACTION ON DELETE SET NULL
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS index_course_topics_courseId ON course_topics(courseId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_course_topics_versionId ON course_topics(versionId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_course_topics_parentTopicId ON course_topics(parentTopicId)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_course_topics_versionId_position ON course_topics(versionId, position)")

        db.execSQL("""
            CREATE TABLE IF NOT EXISTS course_lessons (
                id TEXT NOT NULL PRIMARY KEY,
                courseId TEXT NOT NULL,
                versionId TEXT NOT NULL,
                topicId TEXT NOT NULL,
                title TEXT NOT NULL,
                content TEXT NOT NULL,
                sourceBookId TEXT NOT NULL,
                sourceChapterId TEXT,
                sourceStartOffset INTEGER NOT NULL,
                sourceEndOffset INTEGER NOT NULL,
                position INTEGER NOT NULL,
                status TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                FOREIGN KEY(courseId) REFERENCES courses(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(versionId) REFERENCES course_versions(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(topicId) REFERENCES course_topics(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(sourceBookId) REFERENCES books(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                FOREIGN KEY(sourceChapterId) REFERENCES book_chapters(id) ON UPDATE NO ACTION ON DELETE SET NULL
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS index_course_lessons_courseId ON course_lessons(courseId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_course_lessons_versionId ON course_lessons(versionId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_course_lessons_topicId ON course_lessons(topicId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_course_lessons_sourceBookId ON course_lessons(sourceBookId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_course_lessons_sourceChapterId ON course_lessons(sourceChapterId)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_course_lessons_topicId_position ON course_lessons(topicId, position)")
    }
}


/** Adds durable quiz/exam attempts and per-question feedback without modifying existing course data. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS assessment_attempts (
                id TEXT NOT NULL PRIMARY KEY,
                courseId TEXT NOT NULL,
                lessonId TEXT,
                kind TEXT NOT NULL,
                difficulty INTEGER NOT NULL,
                questionCount INTEGER NOT NULL,
                correctCount INTEGER NOT NULL,
                scorePercent INTEGER NOT NULL,
                masteryPercent INTEGER NOT NULL,
                completedAt INTEGER NOT NULL,
                durationSeconds INTEGER NOT NULL,
                FOREIGN KEY(courseId) REFERENCES courses(id) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS index_assessment_attempts_courseId ON assessment_attempts(courseId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_assessment_attempts_completedAt ON assessment_attempts(completedAt)")
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS assessment_answers (
                id TEXT NOT NULL PRIMARY KEY,
                attemptId TEXT NOT NULL,
                lessonId TEXT,
                questionType TEXT NOT NULL,
                prompt TEXT NOT NULL,
                optionsJson TEXT NOT NULL,
                expectedAnswer TEXT NOT NULL,
                explanation TEXT NOT NULL,
                keywordsJson TEXT NOT NULL,
                userAnswer TEXT NOT NULL,
                isCorrect INTEGER NOT NULL,
                awardedPoints INTEGER NOT NULL,
                position INTEGER NOT NULL,
                FOREIGN KEY(attemptId) REFERENCES assessment_attempts(id) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS index_assessment_answers_attemptId ON assessment_answers(attemptId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_assessment_answers_lessonId ON assessment_answers(lessonId)")
    }
}
