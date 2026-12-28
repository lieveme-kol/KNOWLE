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

    /**
     * Builds offline questions only from source lesson text. Questions are selected
     * round-robin by lesson so early lessons cannot consume the entire exam.
     */
    fun generate(lessons: List<CourseLessonEntity>, difficulty: Int, exam: Boolean): List<AssessmentQuestion> {
        val ordered = lessons.filter { it.content.isNotBlank() }
            .sortedWith(compareBy({ it.position }, { it.title }))
        if (ordered.isEmpty()) return emptyList()

        val sentenceGroups = ordered.associate { lesson ->
            lesson.id to splitSentences(lesson.content)
        }
        val allTerms = sentenceGroups.values.flatten().flatMap { meaningfulWords(it) }.distinct()
        val perLesson = ordered.associate { lesson ->
            val sentences = sentenceGroups[lesson.id].orEmpty()
            val selected = sentences.sortedWith(
                compareByDescending<String> { meaningfulWords(it).size }.thenBy { stableHash(it) }
            ).take(difficulty.coerceIn(1, 3))
            lesson.id to selected.flatMap { sentence ->
                buildQuestions(lesson, sentence, allTerms)
            }
        }

        val limit = questionLimit(difficulty, exam)
        val result = mutableListOf<AssessmentQuestion>()
        var index = 0
        while (result.size < limit) {
            var added = false
            ordered.forEach { lesson ->
                val next = perLesson[lesson.id].orEmpty().getOrNull(index)
                if (next != null && result.size < limit) {
                    result += next
                    added = true
                }
            }
            if (!added) break
            index++
        }
        return result
    }

    private fun buildQuestions(
        lesson: CourseLessonEntity,
        sentence: String,
        allTerms: List<String>
    ): List<AssessmentQuestion> {
        val keywords = meaningfulWords(sentence)
        if (keywords.size < 5) return emptyList()
        val answerTerm = keywords.maxByOrNull { it.length } ?: return emptyList()
        val distractors = allTerms.asSequence()
            .filter { it != answerTerm && normalizeToken(it) != normalizeToken(answerTerm) }
            .distinct()
            .sortedBy { stableHash(answerTerm + it) }
            .take(3)
            .toList()
        val cloze = if (distractors.size >= 3) {
            val masked = sentence.replace(answerTerm, "_____ ", ignoreCase = true)
                .replace(Regex("\\s+"), " ").trim()
            listOf(
                AssessmentQuestion(
                    UUID.randomUUID().toString(), lesson.id, lesson.title, QuestionType.CHOICE,
                    "Вставь пропущенное ключевое понятие:\n$masked",
                    (listOf(answerTerm) + distractors).sortedBy { stableHash(sentence + it) },
                    answerTerm,
                    "Пропуск восстановлен по исходному предложению урока.",
                    listOf(answerTerm)
                )
            )
        } else emptyList()

        val explain = AssessmentQuestion(
            UUID.randomUUID().toString(), lesson.id, lesson.title, QuestionType.EXPLAIN,
            "Объясни своими словами, какую мысль передаёт этот фрагмент урока «${lesson.title}». Приведи связь или пример.",
            emptyList(), sentence,
            "Сверь объяснение с ключевыми понятиями исходного фрагмента. Важен смысл, а не дословное совпадение.",
            keywords
        )
        return cloze + explain
    }

    fun grade(question: AssessmentQuestion, response: String): GradedAnswer {
        val answer = response.trim()
        if (question.type == QuestionType.CHOICE) {
            val correct = normalizeToken(answer) == normalizeToken(question.expectedAnswer)
            return GradedAnswer(
                question, answer, if (correct) 100 else 0, correct,
                if (correct) "Верно. Понятие подходит к пропуску в исходном предложении."
                else "Не совпало. Правильное понятие: ${question.expectedAnswer}."
            )
        }

        val answerTerms = meaningfulWords(answer).map(::normalizeToken).toSet()
        val keyTerms = question.keywords.map(::normalizeToken).distinct()
        val matched = keyTerms.filter { key -> answerTerms.any { token -> token == key || token.startsWith(key) || key.startsWith(token) && token.length >= 5 } }
        val coverage = if (keyTerms.isEmpty()) 0.0 else matched.size.toDouble() / keyTerms.size
        val enoughText = answer.length >= 24 && answerTerms.size >= 4
        val points = if (!enoughText) 0 else when {
            coverage >= 0.60 -> 100
            coverage >= 0.40 -> 75
            coverage >= 0.20 -> 45
            else -> 10
        }
        val missing = question.keywords.filter { key -> normalizeToken(key) !in matched }
            .take(4)
        val feedback = when {
            !enoughText -> "Ответ слишком короткий для оценки. Раскрой мысль несколькими предложениями."
            points >= 100 -> "Основные понятия распознаны. Хорошо: ты раскрыл содержание фрагмента."
            points >= 75 -> "Большая часть ключевых понятий есть. Проверь, не упустил ли важную связь."
            points >= 45 -> "Поймана часть идеи, но объяснение неполное."
            else -> "Ключевые понятия почти не встретились. Вернись к фрагменту и объясни его заново."
        }
        val detail = if (missing.isEmpty()) "" else " Стоит раскрыть: ${missing.joinToString(", ")}."
        return GradedAnswer(question, answer, points, points >= 70, feedback + detail)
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
                        '\\' -> append("\\\\")
                        '\n' -> append("\\n")
                        '\r' -> append("\\r")
                        '\t' -> append("\\t")
                        else -> if (character.code < 0x20) append("\\u%04x".format(character.code)) else append(character)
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

    private fun normalizeToken(token: String): String {
        var value = token.lowercase().replace('ё', 'е')
        val suffixes = listOf(
            "иями","ями","ами","ого","ему","ому","ыми","ими","ая","яя","ое","ее","ые","ие",
            "ой","ей","ом","ем","ам","ям","ах","ях","ов","ев","ы","и","а","я","у","ю","е"
        )
        val suffix = suffixes.firstOrNull { value.endsWith(it) && value.length - it.length >= 4 }
        if (suffix != null) value = value.dropLast(suffix.length)
        return value
    }

    private fun stableHash(value: String): Long = value.fold(1125899906842597L) { acc, c -> acc * 31 + c.code }

    private val STOP_WORDS = setOf(
        "который","которая","которые","которое","этого","этому","этими","этот","эта","эти","это",
        "если","когда","также","может","можно","будет","быть","были","было","есть","при","для",
        "или","что","как","его","ее","они","она","оно","него","свой","свои","своего",
        "между","через","после","перед","над","под","все","всех","один","одна","одно","одни",
        "процесс","представляет","является","используют","использует","образования","необходимые","внутри",
        "питательные","соединения","котором","которых","состоит","позволяет","происходит","осуществляется"
    )
}
