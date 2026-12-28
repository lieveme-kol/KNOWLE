package com.knowle.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.knowle.app.BuildConfig
import com.knowle.app.KnowleApplication
import com.knowle.core.database.entity.BookEntity
import com.knowle.feature.importing.Fb2ImportService
import com.knowle.feature.importing.ImportResult
import com.knowle.feature.importing.PdfImportService
import com.knowle.feature.reader.ReaderScreen
import com.knowle.feature.course.CourseScreen
import com.knowle.feature.course.AssessmentScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class Destination(val route: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)
private val destinations = listOf(
    Destination("home", "Главная", Icons.Outlined.Home),
    Destination("library", "Библиотека", Icons.Outlined.Book),
    Destination("learning", "Обучение", Icons.Outlined.School),
    Destination("journey", "Мой путь", Icons.Outlined.Insights)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KnowleApp(onPaletteChange: () -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: "home"
    val label = destinations.firstOrNull { it.route == route }?.label ?: if (route == "settings") "Настройки" else "KNOWLE"
    Scaffold(
        topBar = {
            if (!route.startsWith("reader/")) TopAppBar(
                title = { Column { Text("KNOWLE", fontWeight=FontWeight.Bold); Text(label, style=MaterialTheme.typography.labelSmall, color=MaterialTheme.colorScheme.onSurfaceVariant) } },
                actions = {
                    IconButton(onClick = onPaletteChange) { Icon(Icons.Outlined.Palette, contentDescription = "Сменить тему") }
                    IconButton(onClick = { if (route != "settings") nav.navigate("settings") { launchSingleTop = true } }) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Настройки")
                    }
                }
            )
        },
        bottomBar = {
            if (!route.startsWith("reader/")) NavigationBar {
                destinations.forEach { item ->
                    NavigationBarItem(
                        selected=route==item.route,
                        onClick={ nav.navigate(item.route) {
                            popUpTo(nav.graph.findStartDestination().id) { saveState=true }
                            launchSingleTop=true
                            restoreState=true
                        } },
                        icon={ Icon(item.icon, contentDescription=item.label) },
                        label={ Text(item.label, maxLines=1) }
                    )
                }
            }
        }
    ) { padding ->
        NavHost(navController=nav, startDestination="home", modifier=Modifier.padding(padding)) {
            composable("home") { HomeScreen { nav.navigate("library") } }
            composable("settings") { SettingsScreen(onPaletteChange = onPaletteChange) }
            composable("library") {
                val database = (LocalContext.current.applicationContext as KnowleApplication).database
                LibraryHubScreen(database = database, onReadBook = { id -> nav.navigate("reader/$id") })
            }
            composable("learning") {
                val database = (LocalContext.current.applicationContext as KnowleApplication).database
                LearningHubScreen(database = database)
            }
            composable("journey") { JourneyHubScreen() }
            composable("reader/{bookId}", arguments = listOf(navArgument("bookId") { type = NavType.StringType })) { backStack ->
                ReaderScreen(bookId = backStack.arguments?.getString("bookId").orEmpty(), database = (LocalContext.current.applicationContext as KnowleApplication).database, onBack = { nav.popBackStack() })
            }

        }
    }
}


@Composable
private fun LibraryHubScreen(
    database: com.knowle.core.database.KnowleDatabase,
    onReadBook: (String) -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedTab) {
            listOf("Книги", "Курсы").forEachIndexed { index, title ->
                Tab(selected = selectedTab == index, onClick = { selectedTab = index }, text = { Text(title) })
            }
        }
        when (selectedTab) {
            0 -> LibraryRoute(onReadBook = onReadBook)
            else -> CourseScreen(database = database)
        }
    }
}

@Composable
private fun LearningHubScreen(database: com.knowle.core.database.KnowleDatabase) {
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedTab) {
            listOf("Уроки", "Тесты").forEachIndexed { index, title ->
                Tab(selected = selectedTab == index, onClick = { selectedTab = index }, text = { Text(title) })
            }
        }
        when (selectedTab) {
            0 -> CourseScreen(database = database)
            else -> AssessmentScreen(database = database)
        }
    }
}

@Composable
private fun JourneyHubScreen() {
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedTab) {
            listOf("План", "Прогресс").forEachIndexed { index, title ->
                Tab(selected = selectedTab == index, onClick = { selectedTab = index }, text = { Text(title) })
            }
        }
        when (selectedTab) {
            0 -> InfoScreen("План обучения", "Персональное расписание занятий, повторений и экзаменов.", "Планировщик появится в следующих спринтах.")
            else -> InfoScreen("Твой прогресс", "Прохождение, усвоение и актуальность знаний.", "Статистика будет расширяться по мере развития системы оценки.")
        }
    }
}

@Composable
private fun HomeScreen(openLibrary: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding=PaddingValues(20.dp), verticalArrangement=Arrangement.spacedBy(16.dp)) {
        item {
            Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Text("Привет! Я Lee", style=MaterialTheme.typography.headlineMedium, fontWeight=FontWeight.Bold)
                Text("Будем превращать знания в то, что действительно остаётся в памяти.", style=MaterialTheme.typography.bodyLarge, color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Card(onClick=openLibrary, shape=RoundedCornerShape(24.dp), colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)) {
                Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(16.dp)) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription=null, tint=MaterialTheme.colorScheme.onPrimaryContainer, modifier=Modifier.size(34.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Начни с первой книги", style=MaterialTheme.typography.titleMedium, fontWeight=FontWeight.SemiBold, color=MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("Импортируй материал, а я помогу построить учебный курс.", color=MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
        }
        item {
            Text("Твой учебный день", style=MaterialTheme.typography.titleLarge, fontWeight=FontWeight.Bold)
            Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                MetricCard("Повторение","0","заданий",Modifier.weight(1f))
                MetricCard("Занятия","0","минут",Modifier.weight(1f))
            }
        }
        item {
            Card(shape=RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(18.dp), verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text("Активные курсы", style=MaterialTheme.typography.titleMedium, fontWeight=FontWeight.SemiBold)
                    Text("Пока нет курсов. Первая книга положит этому конец.", color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun MetricCard(title:String,value:String,subtitle:String,modifier:Modifier=Modifier) {
    Card(modifier=modifier, shape=RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Text(title, style=MaterialTheme.typography.labelLarge, color=MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style=MaterialTheme.typography.headlineMedium, fontWeight=FontWeight.Bold)
            Text(subtitle, style=MaterialTheme.typography.bodySmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun InfoScreen(title:String,description:String,status:String) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement=Arrangement.Center) {
        Text(title, style=MaterialTheme.typography.headlineMedium, fontWeight=FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Text(description, style=MaterialTheme.typography.bodyLarge, color=MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(22.dp))
        Surface(shape=RoundedCornerShape(18.dp), color=MaterialTheme.colorScheme.surfaceVariant) {
            Text(status, Modifier.padding(18.dp), color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}


@Composable
private fun LibraryRoute(onReadBook: (String) -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as KnowleApplication
    val scope = rememberCoroutineScope()
    val books by app.database.libraryDao().observeBooks().collectAsState(initial = emptyList())
    var status by rememberSaveable { mutableStateOf("Поддерживаются PDF, FB2 и FB2.ZIP. Книги хранятся на устройстве.") }
    var pendingDelete by remember { mutableStateOf<BookEntity?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                status = "Импортируем книгу…"
                try {
                    val mimeType = context.contentResolver.getType(uri).orEmpty()
                    val displayName = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0).orEmpty() else ""
                    }.orEmpty()
                    val isPdf = mimeType.equals("application/pdf", ignoreCase = true) || displayName.endsWith(".pdf", ignoreCase = true)
                    val result = withContext(Dispatchers.IO) {
                        if (isPdf) PdfImportService(context, context.contentResolver, app.database, app.fileStorage).import(uri)
                        else Fb2ImportService(context.contentResolver, app.database, app.fileStorage).import(uri)
                    }
                    status = when (result) {
                        is ImportResult.Imported -> "Импортировано: «${result.title}». Разделов: ${result.chapterCount}."
                        is ImportResult.Duplicate -> "Эта книга уже есть в библиотеке: «${result.title}»."
                    }
                } catch (error: Exception) {
                    status = error.message?.take(180) ?: "Не удалось импортировать файл."
                }
            }
        }
    }

    pendingDelete?.let { book ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Удалить книгу?") },
            text = { Text("«${book.title}» будет удалена из библиотеки вместе с оригинальным файлом. Книги, используемые в курсах, пока удалить нельзя: это защитит учебные материалы от повреждения.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    scope.launch {
                        status = "Удаляем книгу…"
                        try {
                            val deleted = withContext(Dispatchers.IO) {
                                app.database.libraryDao().deleteBookIfUnreferenced(book.id)
                            }
                            if (deleted) {
                                withContext(Dispatchers.IO) { app.fileStorage.bookDirectory(book.id).deleteRecursively() }
                                status = "Книга «${book.title}» удалена."
                            } else {
                                status = "Книгу «${book.title}» нельзя удалить: она используется в одном или нескольких курсах. Сначала убери её из курсов."
                            }
                        } catch (error: Exception) {
                            status = error.message ?: "Не удалось удалить книгу."
                        }
                    }
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Отмена") } }
        )
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Твоя библиотека", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("Добавляй учебники. KNOWLE сохранит оригинал и подготовит структуру книги.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Button(
                onClick = { picker.launch(arrayOf("application/pdf", "application/x-fictionbook+xml", "application/zip", "*/*")) },
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 16.dp)
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Импортировать книгу")
            }
        }
        item {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(16.dp)) {
                Text(status, Modifier.fillMaxWidth().padding(14.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (books.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.MenuBook, contentDescription = null, modifier = Modifier.size(42.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("Пока здесь пусто", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text("Выбери PDF, FB2 или FB2.ZIP, чтобы добавить первую книгу.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            item {
                Text("Импортированные книги · ${books.size}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            items(books.size) { index ->
                BookListItem(books[index], onRead = { onReadBook(books[index].id) }, onDelete = { pendingDelete = books[index] })
            }
        }
    }
}

@Composable
private fun BookListItem(book: BookEntity, onRead: () -> Unit, onDelete: () -> Unit) {
    Card(shape = RoundedCornerShape(18.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Outlined.MenuBook, contentDescription = null, modifier = Modifier.padding(12.dp).size(26.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(book.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(book.author ?: "Автор не указан", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(book.format + if (book.language != null) " · ${book.language}" else "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = onRead, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                        Icon(Icons.Outlined.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Читать оригинал")
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Удалить книгу", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(onPaletteChange: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Настройки приложения", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Card(shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Outlined.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f)) {
                        Text("Внешний вид", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("Цветовая тема приложения", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = onPaletteChange) { Text("Изменить") }
                }
            }
        }
        Card(shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("О приложении", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("KNOWLE", style = MaterialTheme.typography.bodyLarge)
                Text("Версия ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Сборка ${BuildConfig.VERSION_CODE}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
