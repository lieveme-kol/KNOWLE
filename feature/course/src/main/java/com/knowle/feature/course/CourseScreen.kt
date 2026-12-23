package com.knowle.feature.course

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.knowle.core.database.KnowleDatabase
import com.knowle.core.database.entity.CourseEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CourseScreen(database: KnowleDatabase) {
    val books by database.libraryDao().observeBooks().collectAsState(initial = emptyList())
    val courses by database.courseDao().observeCourses().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val selectedBooks = remember { mutableStateListOf<String>() }
    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("Выбери книги, из которых нужно собрать курс.") }
    var busy by remember { mutableStateOf(false) }
    var openedCourse by remember { mutableStateOf<CourseEntity?>(null) }

    val current = openedCourse
    if (current != null) {
        val versionId = current.activeVersionId
        val lessons by androidx.compose.runtime.produceState(initialValue = emptyList<com.knowle.core.database.entity.CourseLessonEntity>(), key1 = current.id, key2 = versionId) {
            value = if (versionId == null) emptyList() else database.courseDao().getLessons(versionId)
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                TextButton(onClick = { openedCourse = null }) { Text("← Все курсы") }
                Text(current.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("${lessons.size} уроков · офлайн-курс", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(lessons) { lesson ->
                Card(shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(lesson.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(lesson.content.take(420) + if (lesson.content.length > 420) "…" else "", style = MaterialTheme.typography.bodyMedium)
                        Text("Источник привязан · ${lesson.sourceStartOffset}–${lesson.sourceEndOffset}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        return
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Учебные курсы", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Собирай учебный курс из одной или нескольких книг. KNOWLE пока строит его локально, без отправки материалов в облако.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Card(shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Создать курс", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Название курса") },
                        placeholder = { Text("Например, Основы электротехники") },
                        singleLine = true
                    )
                    Text("Исходные книги", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                    if (books.isEmpty()) {
                        Text("Сначала импортируй хотя бы одну книгу в библиотеку.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        books.forEach { book ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Checkbox(
                                    checked = book.id in selectedBooks,
                                    onCheckedChange = { checked ->
                                        if (checked) selectedBooks.add(book.id) else selectedBooks.remove(book.id)
                                    }
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(book.title, fontWeight = FontWeight.Medium)
                                    Text(book.author ?: book.format, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                busy = true
                                message = "Формируем структуру курса…"
                                try {
                                    val id = withContext(Dispatchers.IO) {
                                        CourseCreationService(database).createCourse(title, selectedBooks.toList())
                                    }
                                    openedCourse = database.courseDao().getCourse(id)
                                    title = ""
                                    selectedBooks.clear()
                                    message = "Курс создан"
                                } catch (error: Exception) {
                                    message = error.message ?: "Не удалось создать курс"
                                } finally { busy = false }
                            }
                        },
                        enabled = !busy && books.isNotEmpty() && selectedBooks.isNotEmpty() && title.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (busy) CircularProgressIndicator()
                        else {
                            Icon(Icons.Outlined.AutoStories, contentDescription = null)
                            Spacer(Modifier.height(0.dp))
                            Text("  Создать курс и уроки")
                        }
                    }
                    Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Text("Мои курсы · ${courses.size}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        if (courses.isEmpty()) {
            item {
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(18.dp)) {
                    Text("Пока курсов нет. Выбери книги выше и создай первый.", Modifier.fillMaxWidth().padding(18.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            items(courses, key = { it.id }) { course ->
                Card(onClick = { openedCourse = course }, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors()) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(course.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(course.description.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("Открыть", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}
