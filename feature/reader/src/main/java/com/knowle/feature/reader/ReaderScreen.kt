package com.knowle.feature.reader

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.NavigateBefore
import androidx.compose.material.icons.outlined.NavigateNext
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.knowle.core.database.KnowleDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(bookId: String, database: KnowleDatabase, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("knowle_reader", 0) }
    var title by remember { mutableStateOf("Чтение") }
    var filePath by remember { mutableStateOf<String?>(null) }
    var fileType by remember { mutableStateOf("") }
    var dark by remember { mutableStateOf(false) }
    var fontSize by remember { mutableFloatStateOf(18f) }
    var page by remember { mutableIntStateOf(0) }
    var sections by remember { mutableStateOf<List<ReaderSection>>(emptyList()) }
    var pageCount by remember { mutableIntStateOf(0) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var zoom by remember { mutableFloatStateOf(1f) }
    val savedBookmarks = remember { mutableStateListOf<Int>() }
    var showContents by remember { mutableStateOf(false) }
    var showBookmarks by remember { mutableStateOf(false) }
    val isPdf = fileType.equals("PDF", true)
    val bookmarked = page in savedBookmarks

    LaunchedEffect(bookId) {
        loading = true
        try {
            val book = database.libraryDao().getBook(bookId) ?: throw IllegalStateException("Книга не найдена")
            title = book.title
            val original = findOriginalBookFile(database, bookId)
            filePath = original.filePath
            fileType = original.fileType
            page = prefs.getInt("page_" + bookId, 0)
            savedBookmarks.clear()
            savedBookmarks.addAll(prefs.getStringSet("bookmarks_" + bookId, emptySet()).orEmpty().mapNotNull { it.toIntOrNull() }.filter { it >= 0 })
            dark = prefs.getBoolean("dark_" + bookId, false)
            fontSize = prefs.getFloat("font_" + bookId, 18f)
            if (original.fileType.equals("PDF", true)) {
                pageCount = withContext(Dispatchers.IO) {
                    val fd = ParcelFileDescriptor.open(File(original.filePath), ParcelFileDescriptor.MODE_READ_ONLY)
                    PdfRenderer(fd).use { it.pageCount }
                }
            } else {
                sections = withContext(Dispatchers.IO) {
                    Fb2ReaderParser.parse(File(original.filePath).inputStream(), original.fileType.equals("FB2.ZIP", true))
                }
                pageCount = sections.size
            }
            page = page.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        } catch (e: Exception) {
            error = e.message ?: "Не удалось открыть оригинал"
        } finally {
            loading = false
        }
    }

    LaunchedEffect(filePath, page, isPdf, pageCount) {
        val path = filePath ?: return@LaunchedEffect
        prefs.edit().putInt("page_" + bookId, page).apply()
        if (isPdf && pageCount > 0) {
            bitmap = withContext(Dispatchers.IO) {
                val fd = ParcelFileDescriptor.open(File(path), ParcelFileDescriptor.MODE_READ_ONLY)
                PdfRenderer(fd).use { renderer ->
                    renderer.openPage(page).use { pdfPage ->
                        val width = 1500
                        val height = (width.toFloat() * pdfPage.height / pdfPage.width).toInt().coerceAtLeast(1)
                        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                            pdfPage.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        }
                    }
                }
            }
        }
    }

    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Column { Text(title, maxLines = 1); Text(if (isPdf) "Оригинал PDF" else "Оригинал FB2", style = MaterialTheme.typography.labelSmall) } },
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Назад") } },
                    actions = {
                        if (!isPdf) IconButton(onClick = { showContents = true }) { Icon(Icons.Outlined.MenuBook, "Оглавление") }
                        IconButton(onClick = {
                            if (bookmarked) savedBookmarks.remove(page) else savedBookmarks.add(page)
                            prefs.edit().putStringSet("bookmarks_" + bookId, savedBookmarks.map { it.toString() }.toSet()).apply()
                        }) {
                            Icon(if (bookmarked) Icons.Outlined.BookmarkAdded else Icons.Outlined.Bookmark, "Добавить или убрать закладку")
                        }
                        IconButton(onClick = { showBookmarks = true }) { Icon(Icons.Outlined.Bookmarks, "Закладки") }
                        IconButton(onClick = { dark = !dark; prefs.edit().putBoolean("dark_" + bookId, dark).apply() }) {
                            Icon(Icons.Outlined.Brightness6, "Тема")
                        }
                    }
                )
            },
            bottomBar = {
                if (pageCount > 0) Surface(tonalElevation = 3.dp) {
                    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        IconButton(enabled = page > 0, onClick = { page--; zoom = 1f }) { Icon(Icons.Outlined.NavigateBefore, "Предыдущая") }
                        Text((page + 1).toString() + " / " + pageCount, style = MaterialTheme.typography.labelLarge)
                        IconButton(enabled = page < pageCount - 1, onClick = { page++; zoom = 1f }) { Icon(Icons.Outlined.NavigateNext, "Следующая") }
                    }
                }
            }
        ) { padding ->
            when {
                loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                error != null -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { Text(error!!) }
                isPdf -> bitmap?.let { image ->
                    Box(Modifier.fillMaxSize().padding(padding).background(MaterialTheme.colorScheme.surface).verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
                        Image(image.asImageBitmap(), contentDescription = "Страница " + (page + 1), modifier = Modifier.fillMaxWidth().graphicsLayer(scaleX = zoom, scaleY = zoom).pointerInput(Unit) { detectTransformGestures { _, _, scale, _ -> zoom = (zoom * scale).coerceIn(1f, 4f) } })
                    }
                }
                else -> {
                    val section = sections.getOrNull(page)
                    Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 20.dp)) {
                        if (section != null) {
                            Text(section.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(20.dp))
                            Text(section.text, fontSize = fontSize.sp, lineHeight = (fontSize * 1.55f).sp)
                            Spacer(Modifier.height(24.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Размер", style = MaterialTheme.typography.labelMedium)
                                Slider(value = fontSize, onValueChange = { fontSize = it }, valueRange = 14f..30f, modifier = Modifier.weight(1f))
                                Text(fontSize.toInt().toString(), style = MaterialTheme.typography.labelSmall)
                            }
                            TextButton(onClick = { prefs.edit().putFloat("font_" + bookId, fontSize).apply() }) { Text("Сохранить размер") }
                        }
                    }
                }
            }
        }
        if (showContents) {
            AlertDialog(
                onDismissRequest = { showContents = false },
                title = { Text("Оглавление") },
                text = {
                    Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                        sections.forEachIndexed { index, item ->
                            TextButton(
                                onClick = { page = index; zoom = 1f; showContents = false },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(item.title, modifier = Modifier.fillMaxWidth().padding(start = (item.depth * 14).dp), maxLines = 2)
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showContents = false }) { Text("Закрыть") } }
            )
        }
        if (showBookmarks) {
            AlertDialog(
                onDismissRequest = { showBookmarks = false },
                title = { Text("Закладки") },
                text = {
                    if (savedBookmarks.isEmpty()) Text("Закладок пока нет")
                    else Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                        savedBookmarks.sorted().forEach { savedPage ->
                            TextButton(
                                onClick = { page = savedPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0)); zoom = 1f; showBookmarks = false },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (isPdf) "Страница ${savedPage + 1}" else sections.getOrNull(savedPage)?.title ?: "Раздел ${savedPage + 1}")
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showBookmarks = false }) { Text("Закрыть") } }
            )
        }
    }
}
