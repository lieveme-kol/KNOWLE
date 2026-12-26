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
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.knowle.core.database.entity.CourseLessonEntity
import com.knowle.core.database.entity.CourseTopicEntity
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
    var openedLesson by remember { mutableStateOf<CourseLessonEntity?>(null) }
    var editingCourse by remember { mutableStateOf<CourseEntity?>(null) }
    var outline by remember { mutableStateOf<List<CourseOutlineItem>?>(null) }

    fun beginOutline(course: CourseEntity? = null) {
        scope.launch {
            busy = true
            message = "Анализируем главы и исходные материалы…"
            try {
                val proposed = withContext(Dispatchers.IO) {
                    val service = CourseCreationService(database)
                    if (course == null) {
                        service.proposeOutline(selectedBooks.toList())
                    } else {
                        val versionId = course.activeVersionId
                            ?: throw IllegalStateException("У курса нет активной версии")
                        val topics = database.courseDao().getTopics(versionId)
                        val lessons = database.courseDao().getLessons(versionId)
                        val savedOutline = topics.mapNotNull { topic ->
                            val topicLessons = lessons.filter { it.topicId == topic.id }
                            val first = topicLessons.minByOrNull { it.sourceStartOffset } ?: return@mapNotNull null
                            val last = topicLessons.maxByOrNull { it.sourceEndOffset } ?: first
                            val book = database.libraryDao().getBook(first.sourceBookId)
                                ?: return@mapNotNull null
                            CourseOutlineItem(
                                bookId = first.sourceBookId,
                                bookTitle = book.title,
                                chapterId = first.sourceChapterId,
                                title = topic.title,
                                startOffset = first.sourceStartOffset,
                                endOffset = last.sourceEndOffset,
                                selected = true
                            )
                        }
                        if (savedOutline.isNotEmpty()) savedOutline
                        else {
                            val sourceIds = database.courseDao().getSources(course.id).map { it.bookId }
                                .ifEmpty { listOfNotNull(course.bookId) }
                            service.proposeOutline(sourceIds)
                        }
                    }
                }
                require(proposed.isNotEmpty()) { "Не удалось получить темы. Проверь исходные книги." }
                outline = proposed
                editingCourse = course
                title = course?.title ?: title.ifBlank { "Новый курс" }
                openedCourse = null
                message = "Проверь темы, измени названия и порядок, затем подтверди структуру."
            } catch (error: Exception) {
                message = error.message ?: "Не удалось подготовить структуру"
            } finally { busy = false }
        }
    }

    val draft = outline
    if (draft != null) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                TextButton(onClick = { outline = null; editingCourse = null }) { Text("← Назад") }
                Text("Структура курса", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("До сохранения можно переименовать, исключить и переставить темы. Уроки создаются только после подтверждения.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = title, onValueChange = { title = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Название курса") }, singleLine = true
                )
                Text("Темы · ${draft.count { it.selected }} из ${draft.size}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            items(draft.size, key = { index -> "${draft[index].bookId}:${draft[index].chapterId ?: draft[index].startOffset}" }) { index ->
                val item = draft[index]
                Card(shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = item.selected,
                                onCheckedChange = { checked -> outline = draft.toMutableList().also { it[index] = item.copy(selected = checked) } }
                            )
                            OutlinedTextField(
                                value = item.title,
                                onValueChange = { value -> outline = draft.toMutableList().also { it[index] = item.copy(title = value) } },
                                modifier = Modifier.weight(1f),
                                label = { Text("Название темы") },
                                singleLine = true
                            )
                            Column {
                                IconButton(onClick = {
                                    if (index > 0) outline = draft.toMutableList().also { list ->
                                        val previous = list[index - 1]; list[index - 1] = list[index]; list[index] = previous
                                    }
                                }, enabled = index > 0) { Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "Переместить выше") }
                                IconButton(onClick = {
                                    if (index < draft.lastIndex) outline = draft.toMutableList().also { list ->
                                        val next = list[index + 1]; list[index + 1] = list[index]; list[index] = next
                                    }
                                }, enabled = index < draft.lastIndex) { Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Переместить ниже") }
                            }
                        }
                        Text(item.bookTitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val previousItem = draft.getOrNull(index - 1)
                        val mergeStart = previousItem?.let { minOf(it.startOffset, item.startOffset) } ?: item.startOffset
                        val mergeEnd = previousItem?.let { maxOf(it.endOffset, item.endOffset) } ?: item.endOffset
                        val hasInterveningSource = draft.withIndex().any { entry ->
                            entry.index != index && entry.index != index - 1 &&
                                entry.value.bookId == item.bookId &&
                                entry.value.startOffset < mergeEnd && entry.value.endOffset > mergeStart
                        }
                        if (previousItem != null && previousItem.bookId == item.bookId && !hasInterveningSource) {
                            TextButton(onClick = {
                                val previous = draft[index - 1]
                                val merged = previous.copy(
                                    title = "${previous.title} + ${item.title}",
                                    chapterId = null,
                                    startOffset = minOf(previous.startOffset, item.startOffset),
                                    endOffset = maxOf(previous.endOffset, item.endOffset),
                                    selected = previous.selected || item.selected
                                )
                                outline = draft.toMutableList().also { list ->
                                    list[index - 1] = merged
                                    list.removeAt(index)
                                }
                            }) { Text("Объединить с предыдущей темой") }
                        }
                    }
                }
            }
            item {
                Button(
                    onClick = {
                        scope.launch {
                            busy = true
                            message = "Сохраняем новую версию курса…"
                            try {
                                val service = CourseCreationService(database)
                                val result = withContext(Dispatchers.IO) {
                                    val target = editingCourse
                                    if (target == null) service.createCourseFromOutline(title, draft)
                                    else {
                                        service.regenerateCourse(target.id, title, draft)
                                        target.id
                                    }
                                }
                                openedCourse = database.courseDao().getCourse(result)
                                outline = null
                                editingCourse = null
                                selectedBooks.clear()
                                message = "Курс сохранён"
                            } catch (error: Exception) {
                                message = error.message ?: "Не удалось сохранить курс"
                            } finally { busy = false }
                        }
                    },
                    enabled = !busy && title.isNotBlank() && draft.any { it.selected && it.title.isNotBlank() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (busy) CircularProgressIndicator()
                    else Text(if (editingCourse == null) "Подтвердить и создать уроки" else "Сохранить новую версию")
                }
                Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        return
    }

    val current = openedCourse
    if (current != null) {
        val versionId = current.activeVersionId
        val lessons by androidx.compose.runtime.produceState(
            initialValue = emptyList<CourseLessonEntity>(), key1 = current.id, key2 = versionId
        ) {
            value = if (versionId == null) emptyList() else database.courseDao().getLessons(versionId)
        }
        val versions by androidx.compose.runtime.produceState(
            initialValue = emptyList<com.knowle.core.database.entity.CourseVersionEntity>(),
            key1 = current.id, key2 = current.activeVersionId
        ) { value = database.courseDao().getVersions(current.id) }

        val topics by androidx.compose.runtime.produceState(
            initialValue = emptyList<CourseTopicEntity>(),
            key1 = current.id, key2 = versionId
        ) {
            value = if (versionId == null) emptyList() else database.courseDao().getTopics(versionId)
        }
        var expandedTopicIds by remember(current.id, versionId) { mutableStateOf<Set<String>>(emptySet()) }

        openedLesson?.let { lesson ->
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    TextButton(onClick = { openedLesson = null }) { Text("← К разделам курса") }
                    Text(lesson.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("Учебный материал", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                item {
                    Card(shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(lesson.content, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Источник привязан · ${lesson.sourceStartOffset}–${lesson.sourceEndOffset}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            return
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                TextButton(onClick = { openedCourse = null }) { Text("← Все курсы") }
                Text(current.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("${lessons.size} уроков · версия ${versions.firstOrNull { it.isActive }?.versionNumber ?: 1}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { beginOutline(current) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text("Редактировать структуру / создать версию")
                }
                Text("Старая версия остаётся сохранённой после создания новой.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("История версий", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (message.isNotBlank()) {
                    Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(versions, key = { it.id }) { version ->
                Card(shape = RoundedCornerShape(14.dp)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Версия ${version.versionNumber}", fontWeight = FontWeight.SemiBold)
                            Text(version.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (version.isActive) {
                            Text("Активна", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                        } else {
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        busy = true
                                        try {
                                            withContext(Dispatchers.IO) {
                                                database.courseDao().restoreVersion(
                                                    current.id,
                                                    version.id,
                                                    System.currentTimeMillis()
                                                )
                                            }
                                            openedCourse = database.courseDao().getCourse(current.id)
                                            message = "Версия ${version.versionNumber} восстановлена"
                                        } catch (error: Exception) {
                                            message = error.message ?: "Не удалось восстановить версию курса"
                                        } finally {
                                            busy = false
                                        }
                                    }
                                },
                                enabled = !busy
                            ) { Text("Вернуть") }
                        }
                    }
                }
            }
            if (lessons.isEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("В этой версии пока нет уроков", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onErrorContainer)
                            Text("Структура курса сохранена, но учебные фрагменты ещё не созданы. Запусти создание уроков из исходных книг.", color = MaterialTheme.colorScheme.onErrorContainer)
                            Button(onClick = { beginOutline(current) }, enabled = !busy) { Text("Создать уроки") }
                        }
                    }
                }
            }
            item {
                Text("Разделы курса", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            if (topics.isNotEmpty()) {
                items(topics, key = { it.id }) { topic ->
                    val topicLessons = lessons.filter { it.topicId == topic.id }
                    val expanded = topic.id in expandedTopicIds
                    Card(
                        onClick = {
                            expandedTopicIds = if (expanded) expandedTopicIds - topic.id else expandedTopicIds + topic.id
                        },
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(topic.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text("${topicLessons.size} уроков", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(if (expanded) "Свернуть" else "Открыть", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    if (expanded) {
                        topicLessons.forEach { lesson ->
                            Card(
                                onClick = { openedLesson = lesson },
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(lesson.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(lesson.content.take(220) + if (lesson.content.length > 220) "…" else "", style = MaterialTheme.typography.bodyMedium)
                                    Text("Открыть урок", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            } else {
                items(lessons, key = { it.id }) { lesson ->
                    Card(onClick = { openedLesson = lesson }, shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(lesson.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(lesson.content.take(220) + if (lesson.content.length > 220) "…" else "", style = MaterialTheme.typography.bodyMedium)
                            Text("Открыть урок", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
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
            Text("Собирай курс из нескольких книг. Структуру можно проверить и изменить до создания уроков.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Card(shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Создать курс", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = title, onValueChange = { title = it },
                        modifier = Modifier.fillMaxWidth(), label = { Text("Название курса") },
                        placeholder = { Text("Например, Основы электротехники") }, singleLine = true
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
                        onClick = { beginOutline() },
                        enabled = !busy && selectedBooks.isNotEmpty() && title.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (busy) CircularProgressIndicator()
                        else {
                            Icon(Icons.Outlined.AutoStories, contentDescription = null)
                            Spacer(Modifier.height(0.dp))
                            Text("  Подготовить структуру")
                        }
                    }
                    Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item { Text("Мои курсы · ${courses.size}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        if (courses.isEmpty()) {
            item {
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(18.dp)) {
                    Text("Пока курсов нет. Выбери книги выше и создай первый.", Modifier.fillMaxWidth().padding(18.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            items(courses, key = { it.id }) { course ->
                Card(
                    onClick = { openedCourse = course },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors()
                ) {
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
