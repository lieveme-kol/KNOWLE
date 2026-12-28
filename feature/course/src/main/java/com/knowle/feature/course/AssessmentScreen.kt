package com.knowle.feature.course

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.knowle.core.database.KnowleDatabase
import com.knowle.core.database.entity.AssessmentAttemptEntity
import com.knowle.core.database.entity.CourseEntity
import com.knowle.core.database.entity.CourseLessonEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AssessmentScreen(database: KnowleDatabase) {
    val courses by database.courseDao().observeCourses().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var selectedCourse by remember { mutableStateOf<CourseEntity?>(null) }
    var questions by remember { mutableStateOf<List<AssessmentQuestion>>(emptyList()) }
    var questionIndex by remember { mutableStateOf(0) }
    val responses = remember { mutableStateMapOf<String, String>() }
    var result by remember { mutableStateOf<AssessmentResult?>(null) }
    var assessmentKind by remember { mutableStateOf(AssessmentKind.LESSON) }
    var startedAt by remember { mutableStateOf(0L) }
    var activeDifficulty by remember { mutableStateOf(1) }
    var activeScopeLessons by remember { mutableStateOf<List<CourseLessonEntity>>(emptyList()) }
    var message by remember { mutableStateOf("Выбери курс и начни проверку знаний.") }
    var busy by remember { mutableStateOf(false) }

    val course = selectedCourse
    val activeVersionId = course?.activeVersionId
    val lessons by produceState(initialValue = emptyList<CourseLessonEntity>(), key1 = course?.id, key2 = activeVersionId) {
        value = if (activeVersionId == null) emptyList() else withContext(Dispatchers.IO) {
            database.courseDao().getLessons(activeVersionId)
        }
    }
    val topics by produceState(initialValue = emptyList<com.knowle.core.database.entity.CourseTopicEntity>(), key1 = course?.id, key2 = activeVersionId) {
        value = if (activeVersionId == null) emptyList() else withContext(Dispatchers.IO) { database.courseDao().getTopics(activeVersionId) }
    }
    val allAttempts by database.assessmentDao().observeAllAttempts().collectAsState(initial = emptyList())
    val attempts = allAttempts.filter { it.courseId == course?.id }

    fun start(kind: AssessmentKind, lesson: CourseLessonEntity? = null, selectedLessons: List<CourseLessonEntity>? = null) {
        val current = course ?: return
        scope.launch {
            busy = true
            message = "Lee подбирает задания по материалу…"
            try {
                val source = selectedLessons ?: if (lesson == null) lessons else listOf(lesson)
                val history = withContext(Dispatchers.IO) { database.assessmentDao().getAttempts(current.id) }
                val previous = if (kind == AssessmentKind.LESSON && lesson != null) {
                    history.filter { it.kind == AssessmentKind.LESSON.name && it.lessonId == lesson.id }.map { it.scorePercent }
                } else {
                    history.filter { it.kind == kind.name }.map { it.scorePercent }
                }
                val difficulty = AssessmentEngine.chooseDifficulty(previous)
                val generated = withContext(Dispatchers.Default) {
                    AssessmentEngine.generate(source, difficulty, kind != AssessmentKind.LESSON)
                }
                require(generated.isNotEmpty()) {
                    "В материале недостаточно полноценных предложений для теста. Добавь более содержательный текст в урок."
                }
                assessmentKind = kind
                activeDifficulty = difficulty
                activeScopeLessons = source
                questions = generated
                questionIndex = 0
                responses.clear()
                result = null
                startedAt = System.currentTimeMillis()
                message = if (difficulty == 1) "Базовый уровень: закрепляем основные идеи."
                    else if (difficulty == 2) "Средний уровень: проверяем понимание и связи."
                    else "Продвинутый уровень: проверяем уверенное владение материалом."
            } catch (error: Exception) {
                message = error.message ?: "Не удалось подготовить проверку."
            } finally { busy = false }
        }
    }

    fun finish() {
        val current = course ?: return
        val graded = AssessmentEngine.result(questions, responses.toMap(), activeDifficulty)
        result = graded
        scope.launch {
            busy = true
            try {
                val (attempt, answers) = AssessmentEngine.toEntities(
                    current.id, assessmentKind, graded,
                    (System.currentTimeMillis() - startedAt) / 1000
                )
                withContext(Dispatchers.IO) { database.assessmentDao().saveAttempt(attempt, answers) }
                message = "Результат сохранён. Lee учтёт его при следующей проверке."
            } catch (error: Exception) {
                message = "Результат показан, но не удалось сохранить историю: ${error.message ?: "ошибка базы данных"}"
            } finally { busy = false }
        }
    }

    if (course == null) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text("Проверка знаний", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("Тесты после уроков, экзамены по курсам и ответы своими словами. Проверка работает локально.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (courses.isEmpty()) item { Text("Сначала создай курс из импортированной книги.") }
            items(courses, key = { it.id }) { item ->
                Card(onClick = { selectedCourse = item }, shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("Открыть тесты и экзамены", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        return
    }

    val activeResult = result
    val activeQuestion = questions.getOrNull(questionIndex)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            TextButton(onClick = { selectedCourse = null; questions = emptyList(); result = null }) { Text("← Все курсы") }
            Text(course.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (activeResult != null) {
            item {
                Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(when (assessmentKind) { AssessmentKind.EXAM -> "Экзамен завершён"; AssessmentKind.SECTION -> "Экзамен по разделу завершён"; else -> "Тест завершён" }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("${activeResult.scorePercent}%", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
                        Text("Освоение: ${activeResult.masteryPercent}% · Верно: ${activeResult.correctCount} из ${activeResult.answers.size}")
                        Text(if (activeResult.masteryPercent >= 80) "Материал усвоен хорошо. Можно двигаться дальше." else "Есть пробелы. Разбери ошибки и попробуй пересдать.")
                        Button(onClick = {
                            if (assessmentKind == AssessmentKind.LESSON) start(AssessmentKind.LESSON, activeScopeLessons.firstOrNull())
                            else start(assessmentKind, selectedLessons = activeScopeLessons)
                        }, enabled = !busy) { Text("Пересдать") }
                    }
                }
            }
            items(activeResult.answers, key = { it.question.id }) { answer ->
                Card(shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(answer.question.lessonTitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(answer.question.prompt, fontWeight = FontWeight.SemiBold)
                        Text("Твой ответ: ${answer.response.ifBlank { "Нет ответа" }}")
                        Text("Оценка: ${answer.points}/100 · ${answer.feedback}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (answer.question.type == QuestionType.CHOICE) Text("Правильный ответ: ${answer.question.expectedAnswer}")
                    }
                }
            }
        } else if (activeQuestion != null) {
            item {
                Text("${questionIndex + 1} из ${questions.size}", style = MaterialTheme.typography.labelLarge)
                LinearProgressIndicator(progress = { (questionIndex + 1).toFloat() / questions.size }, modifier = Modifier.fillMaxWidth())
                Text(activeQuestion.lessonTitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(activeQuestion.prompt, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                if (activeQuestion.type == QuestionType.EXPLAIN) {
                    OutlinedTextField(
                        value = responses[activeQuestion.id].orEmpty(),
                        onValueChange = { responses[activeQuestion.id] = it },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 5,
                        label = { Text("Твой ответ") },
                        placeholder = { Text("Объясни основную мысль своими словами…") }
                    )
                }
            }
            if (activeQuestion.type == QuestionType.CHOICE) {
                items(activeQuestion.options, key = { it }) { option ->
                    Card(onClick = { responses[activeQuestion.id] = option }, shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = if (responses[activeQuestion.id] == option) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface)) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = responses[activeQuestion.id] == option, onClick = { responses[activeQuestion.id] = option })
                            Text(option, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(onClick = { if (questionIndex > 0) questionIndex-- }, enabled = questionIndex > 0) { Text("Назад") }
                    Spacer(Modifier.weight(1f))
                    Button(onClick = { if (questionIndex == questions.lastIndex) finish() else questionIndex++ }, enabled = !busy && responses[activeQuestion.id].orEmpty().isNotBlank()) {
                        Text(if (questionIndex == questions.lastIndex) "Завершить" else "Далее")
                    }
                }
            }
        } else {
            item {
                Card(shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Проверка после урока", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("Короткий тест и объяснение главной мысли своими словами.")
                        lessons.forEach { lesson ->
                            TextButton(onClick = { start(AssessmentKind.LESSON, lesson) }, enabled = !busy) { Text("Пройти: ${lesson.title}") }
                        }
                    }
                }
            }
            item {
                Card(shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Экзамены по разделам", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        topics.forEach { topic ->
                            val topicLessons = lessons.filter { it.topicId == topic.id }
                            TextButton(onClick = { start(AssessmentKind.SECTION, selectedLessons = topicLessons) }, enabled = !busy && topicLessons.isNotEmpty()) { Text("Экзамен: " + topic.title) }
                        }
                        Text("Итоговый экзамен", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("Вопросы по всем урокам активной версии курса.")
                        Button(onClick = { start(AssessmentKind.EXAM) }, enabled = !busy && lessons.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("Начать экзамен") }
                    }
                }
            }
            item {
                val weakLessons = lessons.filter { lesson ->
                    val lessonAttempts = attempts.filter { it.lessonId == lesson.id }
                    lessonAttempts.isNotEmpty() && lessonAttempts.map { it.scorePercent }.average() < 70.0
                }
                if (weakLessons.isNotEmpty()) {
                    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Нужно повторить", fontWeight = FontWeight.SemiBold)
                            weakLessons.forEach { weak ->
                                TextButton(onClick = { start(AssessmentKind.LESSON, weak) }, enabled = !busy) { Text("Повторить: " + weak.title) }
                            }
                        }
                    }
                }
                Text("История результатов", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (attempts.isEmpty()) Text("Пока нет попыток. Первая проверка появится здесь.")
            }
            items(attempts, key = { it.id }) { attempt ->
                Card(shape = RoundedCornerShape(14.dp)) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(when (attempt.kind) {
                                AssessmentKind.EXAM.name -> "Итоговый экзамен"
                                AssessmentKind.SECTION.name -> "Экзамен по разделу"
                                else -> "Тест по уроку"
                            }, fontWeight = FontWeight.SemiBold)
                            Text(SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(attempt.completedAt)), style = MaterialTheme.typography.bodySmall)
                            Text("Освоение: ${attempt.masteryPercent}% · ${attempt.questionCount} вопросов", style = MaterialTheme.typography.bodySmall)
                        }
                        Text("${attempt.scorePercent}%", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
