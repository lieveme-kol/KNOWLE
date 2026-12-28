package com.knowle.feature.course

import com.knowle.core.database.entity.CourseLessonEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssessmentEngineTest {
    private fun lesson(text: String = """
        Фотосинтез представляет собой процесс, при котором растения используют энергию солнечного света для образования органических веществ.
        В ходе этого процесса углекислый газ и вода превращаются в питательные соединения, необходимые для роста растений.
        Хлорофилл поглощает световую энергию и запускает химические реакции внутри клеток листа.
    """.trimIndent()) = CourseLessonEntity(
        id = "lesson-1", courseId = "course-1", versionId = "version-1", topicId = "topic-1",
        title = "Фотосинтез", content = text, sourceBookId = "book-1", sourceChapterId = null,
        sourceStartOffset = 0L, sourceEndOffset = text.length.toLong(), position = 0,
        status = "READY", createdAt = 100L
    )

    @Test
    fun adaptiveDifficultyUsesPreviousResults() {
        assertEquals(1, AssessmentEngine.chooseDifficulty(emptyList()))
        assertEquals(1, AssessmentEngine.chooseDifficulty(listOf(40, 55)))
        assertEquals(2, AssessmentEngine.chooseDifficulty(listOf(60, 80)))
        assertEquals(3, AssessmentEngine.chooseDifficulty(listOf(90, 100)))
    }

    @Test
    fun questionCountIncreasesWithDifficulty() {
        assertTrue(AssessmentEngine.questionLimit(1, true) < AssessmentEngine.questionLimit(3, true))
        assertTrue(AssessmentEngine.questionLimit(1, false) < AssessmentEngine.questionLimit(3, false))
    }

    @Test
    fun generatorCreatesClozeAndExplainQuestionsFromLessonText() {
        val questions = AssessmentEngine.generate(listOf(lesson()), 1, false)
        val choice = questions.first { it.type == QuestionType.CHOICE }
        assertTrue(choice.prompt.contains("_____"))
        assertEquals(4, choice.options.distinct().size)
        assertTrue(choice.expectedAnswer in choice.options)
        assertTrue(questions.any { it.type == QuestionType.EXPLAIN })
        assertTrue(questions.all { it.lessonId == "lesson-1" })
    }

    @Test
    fun choiceQuestionGradesExactCorrectOption() {
        val question = AssessmentEngine.generate(listOf(lesson()), 1, false).first { it.type == QuestionType.CHOICE }
        val graded = AssessmentEngine.grade(question, question.expectedAnswer)
        assertTrue(graded.correct)
        assertEquals(100, graded.points)
    }

    @Test
    fun choiceQuestionRejectsWrongOption() {
        val question = AssessmentEngine.generate(listOf(lesson()), 1, false).first { it.type == QuestionType.CHOICE }
        val wrong = question.options.first { it != question.expectedAnswer }
        assertFalse(AssessmentEngine.grade(question, wrong).correct)
    }

    @Test
    fun explainQuestionRewardsMeaningfulKeywordCoverage() {
        val question = AssessmentEngine.generate(listOf(lesson()), 1, false).first { it.type == QuestionType.EXPLAIN }
        val graded = AssessmentEngine.grade(question, question.expectedAnswer)
        assertEquals(100, graded.points)
        assertTrue(graded.correct)
    }

    @Test
    fun explainQuestionRejectsEmptyAndUnrelatedAnswers() {
        val question = AssessmentEngine.generate(listOf(lesson()), 1, false).first { it.type == QuestionType.EXPLAIN }
        assertEquals(0, AssessmentEngine.grade(question, "").points)
        assertFalse(AssessmentEngine.grade(question, "Совершенно посторонний ответ без нужных понятий").correct)
    }

    @Test
    fun explainGradingNormalizesCommonRussianWordEndings() {
        val question = AssessmentEngine.generate(listOf(lesson()), 1, false).first { it.type == QuestionType.EXPLAIN }
        val response = "Растения используют солнечную энергию для образования органических веществ. Хлорофилл поглощает свет."
        assertTrue(AssessmentEngine.grade(question, response).points >= 70)
    }

    @Test
    fun sectionAndCourseExamUseExamQuestionLimit() {
        val limit = AssessmentEngine.questionLimit(2, true)
        val questions = AssessmentEngine.generate(listOf(lesson()), 2, true)
        assertTrue(questions.size <= limit)
        assertTrue(limit > AssessmentEngine.questionLimit(2, false))
    }

    @Test
    fun examDistributesQuestionsAcrossLessons() {
        val second = lesson().copy(
            id = "lesson-2", title = "Клеточное дыхание", position = 1,
            content = """
                Клеточное дыхание представляет собой процесс высвобождения энергии из органических веществ внутри живых клеток.
                В митохондриях питательные соединения окисляются, а энергия сохраняется в форме молекул АТФ.
                Кислород участвует в завершающих реакциях аэробного клеточного дыхания.
            """.trimIndent()
        )
        val questions = AssessmentEngine.generate(listOf(lesson(), second), 3, true)
        val counts = questions.groupingBy { it.lessonId }.eachCount()
        assertTrue(questions.size <= AssessmentEngine.questionLimit(3, true))
        assertTrue(counts.keys.containsAll(listOf("lesson-1", "lesson-2")))
        assertTrue(kotlin.math.abs(counts.getValue("lesson-1") - counts.getValue("lesson-2")) <= 1)
    }

    @Test
    fun insufficientTextProducesNoQuestions() {
        assertTrue(AssessmentEngine.generate(listOf(lesson("Короткий текст.")), 1, false).isEmpty())
    }

    @Test
    fun resultCalculatesScoreAndMastery() {
        val questions = AssessmentEngine.generate(listOf(lesson()), 1, false)
        val responses = questions.associate { it.id to if (it.type == QuestionType.CHOICE) it.expectedAnswer else it.expectedAnswer }
        val result = AssessmentEngine.result(questions, responses, 1)
        assertEquals(100, result.scorePercent)
        assertEquals(100, result.masteryPercent)
    }

    @Test
    fun savedAttemptContainsLessonAndAllAnswers() {
        val questions = AssessmentEngine.generate(listOf(lesson()), 1, false)
        val result = AssessmentEngine.result(questions, questions.associate { it.id to it.expectedAnswer }, 1)
        val (attempt, answers) = AssessmentEngine.toEntities("course-1", AssessmentKind.LESSON, result, 15L)
        assertEquals("lesson-1", attempt.lessonId)
        assertEquals(questions.size, answers.size)
        assertTrue(answers.all { it.attemptId == attempt.id })
    }

    @Test
    fun stringListEncodingEscapesJsonControlCharacters() {
        val encoded = AssessmentEngine.encodeStringList(listOf("quote \" slash \\ line\n tab\t"))
        assertTrue(encoded.startsWith("[\""))
        assertTrue(encoded.contains("\\n"))
        assertTrue(encoded.contains("\\t"))
    }
}
