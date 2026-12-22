package com.knowle.feature.reader

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkAdded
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    title: String,
    filePath: String,
    fileType: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember(filePath) { context.getSharedPreferences("knowle_reader", 0) }
    val isPdf = fileType.equals("PDF", true)
    var dark by remember { mutableStateOf(prefs.getBoolean("dark_$filePath", false)) }
    var fontSize by remember { mutableFloatStateOf(prefs.getFloat("font_$filePath", 18f)) }
    var page by remember { mutableIntStateOf(prefs.getInt("page_$filePath", 0)) }
    var sections by remember { mutableStateOf<List<ReaderSection>>(emptyList()) }
    var pageCount by remember { mutableIntStateOf(0) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var zoom by remember { mutableFloatStateOf(1f) }
    val bookmarked = remember(page, filePath) { prefs.getInt("bookmark_$filePath", -1) == page }

    LaunchedEffect(filePath, fileType) {
        loading = true
        error = null
        try {
            if (isPdf) {
                pageCount = withContext(Dispatchers.IO) {
                    val fd = ParcelFileDescriptor.open(File(filePath), ParcelFileDescriptor.MODE_READ_ONLY)
                    PdfRenderer(fd).use { it.pageCount }
                }
                page = page.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
            } else {
                sections = withContext(Dispatchers.IO) {
                    Fb2ReaderParser.parse(File(filePath).inputStream(), fileType.equals("FB2.ZIP", true))
                }
                page = page.coerceIn(0, (sections.size - 1).coerceAtLeast(0))
                pageCount = sections.size
            }
        } catch (e: Exception) {
            error = e.message ?: "Не удалось открыть оригинал"
        } finally { loading = false }
    }

    LaunchedEffect(filePath, page, isPdf) {
        prefs.edit().putInt("page_$filePath", page).apply()
        if (isPdf && pageCount > 0) {
            bitmap = withContext(Dispatchers.IO) {
                val fd = ParcelFileDescriptor.open(File(filePath), ParcelFileDescriptor.MODE_READ_ONLY)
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
                        IconButton(onClick = {
                            val next = if (bookmarked) -1 else page
                            prefs.edit().putInt("bookmark_$filePath", next).apply()
                        }) { Icon(if (bookmarked) Icons.Outlined.BookmarkAdded else Icons.Outlined.Bookmark, "Закладка") }
                        IconButton(onClick = {
                            dark = !dark
                            prefs.edit().putBoolean("dark_$filePath", dark).apply()
                        }) { Icon(Icons.Outlined.Brightness6, "Тема") }
                    }
                )
            },
            bottomBar = {
                if (pageCount > 0) Surface(tonalElevation = 3.dp) {
                    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        IconButton(enabled = page > 0, onClick = { page--; zoom = 1f }) { Icon(Icons.Outlined.NavigateBefore, "Предыдущая") }
                        Text("${page + 1} / $pageCount", style = MaterialTheme.typography.labelLarge)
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
                        Image(image.asImageBitmap(), contentDescription = "Страница ${page + 1}", modifier = Modifier.fillMaxWidth().graphicsLayer(scaleX = zoom, scaleY = zoom).pointerInput(Unit) { detectTransformGestures { _, _, scale, _ -> zoom = (zoom * scale).coerceIn(1f, 4f) } })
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
                                Text("Размер текста", style = MaterialTheme.typography.labelMedium)
                                Slider(value = fontSize, onValueChange = { fontSize = it }, valueRange = 14f..30f, modifier = Modifier.weight(1f))
                                Text("${fontSize.toInt()}", style = MaterialTheme.typography.labelSmall)
                            }
                            TextButton(onClick = { prefs.edit().putFloat("font_$filePath", fontSize).apply() }) { Text("Сохранить размер") }
                        }
                    }
                }
            }
        }
    }
}