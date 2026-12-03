package com.sivaraja.books.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sivaraja.books.data.db.DBHelper
import com.sivaraja.books.data.model.Book
import com.sivaraja.books.ui.components.TranslationBottomSheet
import com.sivaraja.books.ui.components.rememberBookSRTextToolbar
import com.sivaraja.books.ui.theme.AppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.io.File
import java.util.zip.ZipFile

private data class EpubChapter(val title: String, val text: String)

private enum class EpubTheme(val bg: Color, val fg: Color, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    DARK(Color.Black, Color(0xFFE8E4D9), Icons.Rounded.DarkMode),
    SEPIA(Color(0xFFF5EDDC), Color(0xFF3B2F1E), Icons.Rounded.WbSunny),
    LIGHT(Color(0xFFF8F8F8), Color(0xFF1A1A1A), Icons.Rounded.LightMode)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpubReaderScreen(
    bookId: Long,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val db = remember { DBHelper.getInstance(context) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val lifecycleOwner = LocalLifecycleOwner.current

    var book by remember { mutableStateOf<Book?>(null) }
    var chapters by remember { mutableStateOf<List<EpubChapter>>(emptyList()) }
    var currentChapter by remember { mutableIntStateOf(1) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var showControls by remember { mutableStateOf(true) }
    var showToc by remember { mutableStateOf(false) }
    var fontSize by remember { mutableFloatStateOf(16f) }
    var theme by remember { mutableStateOf(EpubTheme.DARK) }
    var translateTarget by remember { mutableStateOf<String?>(null) }

    val customToolbar = rememberBookSRTextToolbar { selected ->
        translateTarget = selected
    }

    var sessionStart by remember { mutableLongStateOf(System.currentTimeMillis()) }

    fun recordTime() {
        val now = System.currentTimeMillis()
        val secs = ((now - sessionStart) / 1000L).toInt()
        if (secs > 0) db.addReadingTime(secs)
        sessionStart = now
    }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) recordTime()
            else if (event == Lifecycle.Event.ON_RESUME) sessionStart = System.currentTimeMillis()
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(obs)
            recordTime()
        }
    }

    LaunchedEffect(bookId) {
        val loaded = withContext(Dispatchers.IO) { db.getBookById(bookId) }
        book = loaded
        if (loaded == null) {
            errorMsg = "Book not found"
            isLoading = false
            return@LaunchedEffect
        }
        try {
            val parsed = withContext(Dispatchers.IO) { parseEpubChapters(loaded.filePath) }
            chapters = parsed
            if (parsed.isNotEmpty() && loaded.currentPage > 0) {
                currentChapter = loaded.currentPage.coerceIn(1, parsed.size)
            }
            isLoading = false
        } catch (e: Exception) {
            errorMsg = "Failed to load EPUB: ${e.message}"
            isLoading = false
        }
    }

    fun goToChapter(ch: Int) {
        if (chapters.isEmpty()) return
        val target = ch.coerceIn(1, chapters.size)
        currentChapter = target
        scope.launch {
            listState.scrollToItem(0)
            book?.id?.let { id ->
                withContext(Dispatchers.IO) {
                    db.updateReadingProgress(id, target, chapters.size)
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.bg)
            .pointerInput(Unit) {
                awaitEachGesture {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount >= 2) {
                            val zoom = event.calculateZoom()
                            if (zoom != 1f) {
                                fontSize = (fontSize * zoom).coerceIn(12f, 34f)
                                event.changes.forEach { it.consume() }
                            }
                        }
                        if (event.changes.none { it.pressed }) break
                    }
                }
            }
    ) {
        when {
            isLoading -> {
                CircularProgressIndicator(color = AppColors.TextPrimary, modifier = Modifier.align(Alignment.Center))
            }

            errorMsg != null || chapters.isEmpty() -> {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Rounded.BrokenImage, null, tint = AppColors.Red, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(errorMsg ?: "No readable chapters found", color = theme.fg, fontSize = 15.sp)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onBack) { Text("Go Back") }
                }
            }

            else -> {
                val chapter = chapters[currentChapter - 1]
                val paragraphs = remember(chapter) {
                    chapter.text.split(Regex("\n\\s*\n")).filter { it.isNotBlank() }
                }
                CompositionLocalProvider(LocalTextToolbar provides customToolbar) {
                    SelectionContainer {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 86.dp, bottom = 110.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { showControls = !showControls }
                        ) {
                            item(key = "header") {
                                Text(
                                    text = chapter.title,
                                    color = theme.fg,
                                    fontSize = (fontSize + 4).sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            itemsIndexed(paragraphs, key = { idx, _ -> idx }) { _, para ->
                                Text(
                                    text = para,
                                    color = theme.fg,
                                    fontSize = fontSize.sp,
                                    lineHeight = (fontSize * 1.75f).sp,
                                    fontFamily = FontFamily.Serif
                                )
                            }
                            item(key = "footer") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    OutlinedButton(
                                        onClick = { goToChapter(currentChapter - 1) },
                                        enabled = currentChapter > 1
                                    ) {
                                        Icon(Icons.Rounded.ChevronLeft, null)
                                        Text("Prev")
                                    }
                                    OutlinedButton(
                                        onClick = { goToChapter(currentChapter + 1) },
                                        enabled = currentChapter < chapters.size
                                    ) {
                                        Text("Next")
                                        Icon(Icons.Rounded.ChevronRight, null)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Top Bar
        AnimatedVisibility(
            visible = showControls,
            enter = slideInVertically { -it },
            exit = slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(theme.bg.copy(alpha = 0.92f), Color.Transparent)))
                    .statusBarsPadding()
                    .height(56.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = theme.fg)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = book?.title ?: "",
                        color = theme.fg,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (chapters.isNotEmpty()) {
                        Text(
                            text = "Ch. $currentChapter of ${chapters.size}",
                            color = theme.fg.copy(alpha = 0.55f),
                            fontSize = 10.sp
                        )
                    }
                }
                IconButton(onClick = {
                    theme = EpubTheme.entries[(theme.ordinal + 1) % EpubTheme.entries.size]
                }) {
                    Icon(theme.icon, null, tint = theme.fg.copy(alpha = 0.8f))
                }
                IconButton(onClick = { showToc = true }) {
                    Icon(Icons.AutoMirrored.Rounded.List, null, tint = theme.fg.copy(alpha = 0.8f))
                }
            }
        }

        // Bottom Bar
        if (chapters.isNotEmpty()) {
            val progress = currentChapter.toFloat() / chapters.size
            AnimatedVisibility(
                visible = showControls,
                enter = slideInVertically { it },
                exit = slideOutVertically { it },
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, theme.bg.copy(alpha = 0.92f))))
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = AppColors.TextPrimary,
                        trackColor = theme.fg.copy(alpha = 0.15f)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "${(progress * 100).toInt()}% • Ch. $currentChapter / ${chapters.size}",
                        color = theme.fg.copy(alpha = 0.6f),
                        fontSize = 11.sp
                    )
                }
            }
        }
    }

    if (showToc) {
        ModalBottomSheet(
            onDismissRequest = { showToc = false },
            containerColor = AppColors.Surface2,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Table of Contents", color = AppColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    itemsIndexed(chapters) { idx, ch ->
                        val chNum = idx + 1
                        val selected = chNum == currentChapter
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showToc = false
                                    goToChapter(chNum)
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = ch.title,
                                color = if (selected) AppColors.TextPrimary else AppColors.TextSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 14.sp
                            )
                            if (selected) {
                                Icon(Icons.Rounded.Check, null, tint = AppColors.TextPrimary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    translateTarget?.let { txt ->
        TranslationBottomSheet(originalText = txt, onDismiss = { translateTarget = null })
    }
}

private fun parseEpubChapters(filePath: String): List<EpubChapter> {
    val file = File(filePath)
    if (!file.exists()) return emptyList()
    val chapters = mutableListOf<EpubChapter>()

    ZipFile(file).use { zip ->
        val containerEntry = zip.getEntry("META-INF/container.xml")
        val opfPath = if (containerEntry != null) {
            val doc = Jsoup.parse(zip.getInputStream(containerEntry).bufferedReader().readText())
            doc.selectFirst("rootfile")?.attr("full-path")
        } else null

        val opfDir = opfPath?.substringBeforeLast('/', "")?.let { if (it.isEmpty()) "" else "$it/" } ?: ""
        val orderedEntries = mutableListOf<String>()

        if (opfPath != null) {
            val opfEntry = zip.getEntry(opfPath)
            if (opfEntry != null) {
                val opfDoc = Jsoup.parse(zip.getInputStream(opfEntry).bufferedReader().readText())
                val manifest = mutableMapOf<String, String>()
                opfDoc.select("manifest > item").forEach { item ->
                    manifest[item.attr("id")] = item.attr("href")
                }
                opfDoc.select("spine > itemref").forEach { ref ->
                    manifest[ref.attr("idref")]?.let { href ->
                        orderedEntries.add("$opfDir$href")
                    }
                }
            }
        }

        val targetNames = if (orderedEntries.isNotEmpty()) {
            orderedEntries
        } else {
            zip.entries().asSequence()
                .map { it.name }
                .filter { it.endsWith(".xhtml", true) || it.endsWith(".html", true) || it.endsWith(".htm", true) }
                .sorted()
                .toList()
        }

        targetNames.forEach { name ->
            val entry = zip.getEntry(name) ?: return@forEach
            val html = zip.getInputStream(entry).bufferedReader().readText()
            val parsed = Jsoup.parse(html)
            val heading = parsed.selectFirst("h1, h2, h3, title")?.text()?.trim()
            val bodyText = parsed.body().wholeText().replace(Regex("\n{3,}"), "\n\n").trim()
            if (bodyText.isNotEmpty()) {
                chapters.add(
                    EpubChapter(
                        title = if (!heading.isNullOrBlank()) heading else "Chapter ${chapters.size + 1}",
                        text = bodyText
                    )
                )
            }
        }
    }
    return chapters
}
