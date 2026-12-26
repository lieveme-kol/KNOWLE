package com.knowle.feature.course

import com.knowle.core.database.entity.AssessmentAnswerEntity
import com.knowle.core.database.entity.AssessmentAttemptEntity
import com.knowle.core.database.entity.CourseLessonEntity
import java.util.UUID
import kotlin.math.roundToInt

enum class AssessmentKind { LESSON, SECTION, EXAM }
enum class QuestionType { CHOICE, EXPLAIN }

data class AssessmentQuestion(
    val id: String,
    val lessonId: String,
    val lessonTitle: String,
    val type: QuestionType,
    val prompt: String,
    val options: List<String>,
    val expectedAnswer: String,
    val explanation: String,
    val keywords: List<String>
)

data class GradedAnswer(
    val question: AssessmentQuestion,
    val response: String,
    val points: Int,
    val correct: Boolean,
    val feedback: String
)

data class AssessmentResult(
    val questions: List<AssessmentQuestion>,
    val answers: List<GradedAnswer>,
    val scorePercent: Int,
    val masteryPercent: Int,
    val correctCount: Int,
    val difficulty: Int
)

object AssessmentEngine {
    private val wordRegex = Regex("[\\p{L}\\p{N}]{4,}")

    fun chooseDifficulty(previousScores: List<Int>): Int {
        if (previousScores.isEmpty()) return 1
        val average = previousScores.average()
        return when {
            average < 60 -> 1
            average < 85 -> 2
            else -> 3
        }
    }

    fun questionLimit(difficulty: Int, exam: Boolean): Int =
        if (exam) when (difficulty.coerceIn(1, 3)) { 1 -> 8; 2 -> 10; else -> 12 }
        else when (difficulty.coerceIn(1, 3)) { 1 -> 4; 2 -> 5; else -> 6 }

    fun generate(lessons: List<CourseLessonEntity>, difficulty: Int, exam: Boolean): List<AssessmentQuestion> {
        val ordered = lessons.filter { it.content.isNotBlank() }.sortedWith(compareBy({ it.position }, { it.title }))
        if (ordered.isEmpty()) return emptyList()
        val candidates = ordered.flatMap { lesson ->
            val sentences = splitSentences(lesson.content)
            if (sentences.size < 2) emptyList() else {
                val selected = sentences.sortedByDescending { meaningfulWords(it).size }.take(difficulty.coerceIn(1, 3))
                val distractors = sentences.filterNot { it in selected }.sortedBy { stableHash(it) }
                selected.mapNotNull { answer ->
                    val options = (listOf(answer) + distractors.take(3)).distinct()
                    if (options.size < 2) null else AssessmentQuestion(
                        UUID.randomUUID().toString(), lesson.id, lesson.title, QuestionType.CHOICE,
                        "Какое утверждение наиболее точно раскрывает материал урока «${lesson.title}»?",
                        options.shuffledDeterministic(), answer,
                        "Этот фрагмент взят непосредственно из материала урока. Сверь ответ с исходным текстом.",
                        meaningfulWords(answer)
                    )
                } + selected.map { answer ->
                    AssessmentQuestion(
                        UUID.randomUUID().toString(), lesson.id, lesson.title, QuestionType.EXPLAIN,
                        "Объясни своими словами главную мысль урока «${lesson.title}». Не копируй текст, покажи, что понял смысл.",
                        emptyList(), answer,
                        "Сравни свой ответ с ключевой мыслью материала. Важны смысловые понятия, а не дословное совпадение.",
                        meaningfulWords(answer)
                    )
                }
            }
        }
        val limit = questionLimit(difficulty, exam)
        return candidates.take(limit)
    }

    fun grade(question: AssessmentQuestion, response: String): GradedAnswer {
        val answer = response.trim()
        if (question.type == QuestionType.CHOICE) {
            val correct = answer == question.expectedAnswer
            return GradedAnswer(question, answer, if (correct) 100 else 0, correct,
                if (correct) "Верно. Ты узнал ключевое утверждение." else "Не совсем. Правильный фрагмент: ${question.expectedAnswer}")
        }
        val words = meaningfulWords(answer).toSet()
        val keys = question.keywords.toSet()
        val coverage = if (keys.isEmpty()) 0.0 else keys.count { it in words }.toDouble() / keys.size
        val enoughText = words.size >= 3 && answer.length >= 20
        val points = if (!enoughText) 0 else when {
            coverage >= 0.65 -> 100
            coverage >= 0.4 -> 70
            coverage >= 0.2 -> 40
            else -> 10
        }
        val feedback = when {
            !enoughText -> "Ответ слишком короткий. Добавь объяснение своими словами и основные понятия."
            points >= 100 -> "Хорошо объяснил основную мысль. Попробуй привести собственный пример."
            points >= 70 -> "Основной смысл уловлен. Уточни ещё несколько важных понятий."
            points >= 40 -> "Есть часть правильной идеи, но объяснение пока неполное. Перечитай материал."
            else -> "Пока не удалось распознать ключевые идеи. Вернись к уроку и попробуй ещё раз."
        }
        return GradedAnswer(question, answer, points, points >= 70, feedback)
    }

    fun result(questions: List<AssessmentQuestion>, responses: Map<String, String>, difficulty: Int): AssessmentResult {
        val graded = questions.map { grade(it, responses[it.id].orEmpty()) }
        val score = if (graded.isEmpty()) 0 else (graded.sumOf { it.points }.toDouble() / graded.size).roundToInt()
        val mastery = if (graded.isEmpty()) 0 else (graded.count { it.points >= 70 } * 100.0 / graded.size).roundToInt()
        return AssessmentResult(questions, graded, score, mastery, graded.count { it.correct }, difficulty)
    }

    fun toEntities(courseId: String, kind: AssessmentKind, result: AssessmentResult, durationSeconds: Long): Pair<AssessmentAttemptEntity, List<AssessmentAnswerEntity>> {
        val attemptId = UUID.randomUUID().toString()
        val attempt = AssessmentAttemptEntity(
            attemptId, courseId, result.questions.firstOrNull()?.lessonId.takeIf { kind == AssessmentKind.LESSON },
            kind.name, result.difficulty, result.answers.size, result.correctCount,
            result.scorePercent, result.masteryPercent, System.currentTimeMillis(), durationSeconds.coerceAtLeast(0)
        )
        val answers = result.answers.mapIndexed { index, graded ->
            AssessmentAnswerEntity(
                UUID.randomUUID().toString(), attemptId, graded.question.lessonId,
                graded.question.type.name, graded.question.prompt,
                encodeStringList(graded.question.options), graded.question.expectedAnswer,
                graded.feedback, encodeStringList(graded.question.keywords),
                graded.response, graded.correct, graded.points, index
            )
        }
        return attempt to answers
    }

    fun encodeStringList(values: List<String>): String =
        values.joinToString(prefix = "[", postfix = "]") { value ->
            buildString {
                append('"')
                value.forEach { character ->
                    when (character) {
                        '"' -> append("\\\"")
                        '\\\\' -> append("\\\\\\\\")
                        '\\n' -> append("\\\\n")
                        '\\r' -> append("\\\\r")
                        '\\t' -> append("\\\\t")
                        else -> if (character.code < 0x20) append("\\\\u%04x".format(character.code)) else append(character)
                    }
                }
                append('"')
            }
        }

    private fun splitSentences(text: String): List<String> =
        text.replace(Regex("\\s+"), " ").split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }.filter { it.length in 35..700 && meaningfulWords(it).size >= 5 }

    private fun meaningfulWords(text: String): List<String> =
        wordRegex.findAll(text.lowercase()).map { it.value }.filter { it !in STOP_WORDS }.distinct().toList()

    private fun stableHash(value: String): Long = value.fold(1125899906842597L) { acc, c -> acc * 31 + c.code }

    private fun List<String>.shuffledDeterministic(): List<String> =
        sortedBy { stableHash(it) }

    private val STOP_WORDS = setOf(
        "который","которая","которые","которое","этого","этому","этими","этот","эта","эти","это",
        "если","когда","также","может","можно","будет","быть","были","было","есть","при","для",
        "или","что","как","его","её","они","она","оно","него","него","него","свой","свои","своего",
        "между","через","после","перед","над","под","все","всех","один","одна","одно","одни"
    )
}
