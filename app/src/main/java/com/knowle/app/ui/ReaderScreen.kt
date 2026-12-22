package com.knowle.app.ui

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Xml
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.TextDecrease
import androidx.compose.material.icons.outlined.TextIncrease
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
import com.knowle.app.KnowleApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.zip.ZipInputStream

private data class ReaderContent(val title: String, val text: String, val chapters: List<Pair<String, Int>>)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(bookId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as KnowleApplication
    var bookTitle by remember { mutableStateOf("Читалка") }
    var source by remember { mutableStateOf<File?>(null) }
    var format by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var content by remember { mutableStateOf<ReaderContent?>(null) }
    var page by remember { mutableIntStateOf(0) }
    var pageCount by remember { mutableIntStateOf(0) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var fontSize by remember { mutableFloatStateOf(18f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    val prefs = remember(bookId) { context.getSharedPreferences("reader_positions", 0) }

    LaunchedEffect(bookId) {
        loading = true
        try {
            val pair = withContext(Dispatchers.IO) {
                val book = app.database.libraryDao().getBook(bookId) ?: throw IllegalStateException("Книга не найдена")
                val files = app.database.libraryDao().getBookFiles(bookId)
                val original = files.firstOrNull { it.fileType == "PDF" || it.fileType == "FB2" || it.fileType == "FB2.ZIP" }
                    ?: throw IllegalStateException("Оригинальный файл не найден")
                Triple(book.title, original.filePath, original.fileType)
            }
            bookTitle = pair.first
            source = File(pair.second)
            format = pair.third
            if (format != "PDF") {
                content = withContext(Dispatchers.IO) { parseFb2(File(pair.second), format == "FB2.ZIP", bookTitle) }
            }
            page = prefs.getInt("page_$bookId", 0)
        } catch (e: Exception) {
            error = e.message ?: "Не удалось открыть книгу"
        } finally { loading = false }
    }

    LaunchedEffect(source, format, page) {
        val file = source
        if (file != null && format == "PDF") {
            try {
                val rendered = withContext(Dispatchers.IO) {
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                        PdfRenderer(descriptor).use { renderer ->
                            pageCount = renderer.pageCount
                            val index = page.coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
                            renderer.openPage(index).use { pdfPage ->
                                val scale = minOf(2f, 1600f / pdfPage.width)
                                val bmp = Bitmap.createBitmap((pdfPage.width * scale).toInt().coerceAtLeast(1), (pdfPage.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(android.graphics.Color.WHITE)
                                pdfPage.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                bmp
                            }
                        }
                    }
                }
                bitmap?.recycle()
                bitmap = rendered
                page = page.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
                prefs.edit().putInt("page_$bookId", page).apply()
            } catch (e: Exception) { error = e.message ?: "Ошибка чтения PDF" }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Column { Text(bookTitle, maxLines = 1); Text(if (format == "PDF") "PDF · оригинальная вёрстка" else "FB2 · оригинальный текст", style = MaterialTheme.typography.labelSmall) } },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Назад") } },
                actions = {
                    if (format != "PDF") {
                        IconButton(onClick = { fontSize = (fontSize - 1f).coerceAtLeast(13f) }) { Icon(Icons.Outlined.TextDecrease, contentDescription = "Уменьшить шрифт") }
                        IconButton(onClick = { fontSize = (fontSize + 1f).coerceAtMost(30f) }) { Icon(Icons.Outlined.TextIncrease, contentDescription = "Увеличить шрифт") }
                    }
                    IconButton(onClick = { prefs.edit().putInt("bookmark_$bookId", page).apply() }) { Icon(Icons.Outlined.Bookmark, contentDescription = "Закладка") }
                }
            )
        },
        bottomBar = {
            if (format == "PDF" && pageCount > 0) {
                Surface(tonalElevation = 3.dp) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        IconButton(onClick = { page = (page - 1).coerceAtLeast(0) }, enabled = page > 0) { Icon(Icons.Outlined.ChevronLeft, contentDescription = "Предыдущая страница") }
                        Text("Страница ${page + 1} из $pageCount")
                        IconButton(onClick = { page = (page + 1).coerceAtMost(pageCount - 1) }, enabled = page < pageCount - 1) { Icon(Icons.Outlined.ChevronRight, contentDescription = "Следующая страница") }
                    }
                }
            }
        }
    ) { padding ->
        when {
            loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            error != null -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { Text(error!!, color = MaterialTheme.colorScheme.error) }
            format == "PDF" -> {
                val image = bitmap
                if (image == null) Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                else Box(Modifier.fillMaxSize().padding(padding).background(MaterialTheme.colorScheme.surface).pointerInput(Unit) { detectTransformGestures { _, _, scale, _ -> zoom = (zoom * scale).coerceIn(1f, 4f) } }.verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
                    Image(image.asImageBitmap(), contentDescription = "Страница PDF", modifier = Modifier.fillMaxWidth().graphicsLayer { scaleX = zoom; scaleY = zoom })
                }
            }
            content != null -> {
                val book = content!!
                Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(book.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    book.chapters.forEach { (heading, offset) ->
                        Text(heading, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    }
                    Text(book.text, fontSize = fontSize.sp, lineHeight = (fontSize * 1.55f).sp)
                }
            }
        }
    }
}

private fun parseFb2(file: File, zipped: Boolean, fallbackTitle: String): ReaderContent {
    val input = if (zipped) {
        ZipInputStream(file.inputStream()).use { zip ->
            var found: ByteArray? = null
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory && entry.name.endsWith(".fb2", true)) {
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val n = zip.read(buffer)
                        if (n < 0) break
                        total += n
                        require(total <= 80 * 1024 * 1024) { "FB2 внутри архива слишком большой" }
                        out.write(buffer, 0, n)
                    }
                    found = out.toByteArray()
                    break
                }
            }
            found ?: throw IllegalArgumentException("В ZIP не найден FB2-файл")
        }.inputStream()
    } else file.inputStream()

    input.use { stream ->
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(stream, null)
        val text = StringBuilder()
        val chapters = mutableListOf<Pair<String, Int>>()
        var capture = false
        var titleCapture = false
        var currentTitle = ""
        var depth = 0
        var title = fallbackTitle
        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name.lowercase()
                    if (name == "body") capture = true
                    if (capture && name == "section") depth++
                    if (capture && name == "title") { titleCapture = true; currentTitle = "" }
                    if (capture && (name == "p" || name == "subtitle" || name == "text-author")) text.append("\n\n")
                }
                XmlPullParser.TEXT -> if (capture) {
                    val value = parser.text.trim()
                    if (value.isNotEmpty()) {
                        if (titleCapture) currentTitle += value
                        else text.append(value).append(' ')
                    }
                }
                XmlPullParser.END_TAG -> {
                    val name = parser.name.lowercase()
                    if (name == "title" && titleCapture) {
                        titleCapture = false
                        if (currentTitle.isNotBlank()) {
                            if (chapters.isEmpty() && text.isEmpty()) title = currentTitle
                            chapters.add(currentTitle to text.length)
                            text.append("\n\n")
                        }
                    }
                    if (capture && name == "section") depth--
                    if (name == "body") capture = false
                    if (capture && (name == "p" || name == "subtitle")) text.append("\n")
                }
            }
            parser.next()
        }
        return ReaderContent(title, text.toString().trim(), chapters)
    }
}
