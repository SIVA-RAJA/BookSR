package com.sivaraja.books.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.sivaraja.books.ui.theme.AppColors
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

enum class PdfTheme(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    VANTA_DARK("Vanta Dark", Icons.Rounded.DarkMode),
    HIGH_CONTRAST("High Contrast", Icons.Rounded.Contrast),
    WARM_DARK("Warm Night", Icons.Rounded.NightlightRound),
    LIGHT("Original Light", Icons.Rounded.LightMode)
}

enum class PdfLayoutMode(val label: String) {
    VERTICAL("Vertical Continuous"),
    PAGE_TURN("Page Snap Turn")
}

private data class PdfWordBox(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

private val vantaDarkFilter = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)

private val highContrastFilter = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            -1.2f, 0f, 0f, 0f, 260f,
            0f, -1.2f, 0f, 0f, 260f,
            0f, 0f, -1.2f, 0f, 260f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)

private val warmDarkFilter = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            -0.85f, 0f, 0f, 0f, 230f,
            0f, -0.80f, 0f, 0f, 215f,
            0f, 0f, -0.65f, 0f, 175f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfReaderScreen(
    bookId: Long,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val db = remember { DBHelper.getInstance(context) }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current

    var book by remember { mutableStateOf<Book?>(null) }
    var renderer by remember { mutableStateOf<PdfRenderer?>(null) }
    var pfd by remember { mutableStateOf<ParcelFileDescriptor?>(null) }
    var pdDoc by remember { mutableStateOf<PDDocument?>(null) }
    val renderMutex = remember { Mutex() }
    val textMutex = remember { Mutex() }
    val pageCache = remember { object : LruCache<Int, Bitmap>(24) {} }
    val wordCache = remember { mutableMapOf<Int, List<PdfWordBox>>() }

    var totalPages by remember { mutableIntStateOf(0) }
    var currentPage by remember { mutableIntStateOf(1) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var showControls by remember { mutableStateOf(true) }
    var currentTheme by remember { mutableStateOf(PdfTheme.VANTA_DARK) }
    var layoutMode by remember { mutableStateOf(PdfLayoutMode.VERTICAL) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }

    var showThemeSheet by remember { mutableStateOf(false) }
    var showLayoutSheet by remember { mutableStateOf(false) }
    var showGoToDialog by remember { mutableStateOf(false) }

    // In-page word selection state
    var selectedPageIdx by remember { mutableIntStateOf(-1) }
    var selectionStartWordIdx by remember { mutableIntStateOf(-1) }
    var selectionEndWordIdx by remember { mutableIntStateOf(-1) }
    var translateTarget by remember { mutableStateOf<String?>(null) }

    val selectedText = remember(selectedPageIdx, selectionStartWordIdx, selectionEndWordIdx, wordCache.size) {
        if (selectedPageIdx < 0 || selectionStartWordIdx < 0) null
        else {
            val words = wordCache[selectedPageIdx]
            if (words.isNullOrEmpty()) null
            else {
                val lo = minOf(selectionStartWordIdx, selectionEndWordIdx).coerceIn(0, words.lastIndex)
                val hi = maxOf(selectionStartWordIdx, selectionEndWordIdx).coerceIn(0, words.lastIndex)
                words.subList(lo, hi + 1).joinToString(" ") { it.text }.trim().ifEmpty { null }
            }
        }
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
            runCatching { renderer?.close() }
            runCatching { pfd?.close() }
            runCatching { pdDoc?.close() }
        }
    }

    LaunchedEffect(bookId) {
        val loaded = withContext(Dispatchers.IO) { db.getBookById(bookId) }
        book = loaded
        if (loaded == null) {
            errorMsg = "Book not found"
            return@LaunchedEffect
        }
        val file = File(loaded.filePath)
        if (!file.exists()) {
            errorMsg = "File not found:\n${loaded.filePath}"
            return@LaunchedEffect
        }
        try {
            withContext(Dispatchers.IO) {
                val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val r = PdfRenderer(fd)
                pfd = fd
                renderer = r
                totalPages = r.pageCount
                currentPage = if (loaded.currentPage > 0) loaded.currentPage.coerceIn(1, r.pageCount) else 1
                // Open PDFBox document lazily for word coordinate extraction
                pdDoc = runCatching { PDDocument.load(file) }.getOrNull()
            }
        } catch (e: Exception) {
            errorMsg = "Failed to open PDF: ${e.message}"
        }
    }

    LaunchedEffect(currentPage, totalPages) {
        val b = book ?: return@LaunchedEffect
        if (totalPages > 0 && b.id != null) {
            withContext(Dispatchers.IO) {
                db.updateReadingProgress(b.id, currentPage, totalPages)
            }
        }
    }

    val colorFilter = when (currentTheme) {
        PdfTheme.VANTA_DARK -> vantaDarkFilter
        PdfTheme.HIGH_CONTRAST -> highContrastFilter
        PdfTheme.WARM_DARK -> warmDarkFilter
        PdfTheme.LIGHT -> null
    }

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (currentPage - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = (currentPage - 1).coerceAtLeast(0)) { totalPages }

    LaunchedEffect(totalPages) {
        if (totalPages > 0 && currentPage > 1) {
            listState.scrollToItem(currentPage - 1)
            pagerState.scrollToPage(currentPage - 1)
        }
    }

    LaunchedEffect(listState.firstVisibleItemIndex) {
        if (layoutMode == PdfLayoutMode.VERTICAL && totalPages > 0) {
            currentPage = (listState.firstVisibleItemIndex + 1).coerceIn(1, totalPages)
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        if (layoutMode == PdfLayoutMode.PAGE_TURN && totalPages > 0) {
            currentPage = (pagerState.currentPage + 1).coerceIn(1, totalPages)
        }
    }

    fun jumpToPage(page: Int) {
        if (totalPages <= 0) return
        val target = page.coerceIn(1, totalPages)
        currentPage = target
        scope.launch {
            if (layoutMode == PdfLayoutMode.VERTICAL) {
                listState.scrollToItem(target - 1)
            } else {
                pagerState.scrollToPage(target - 1)
            }
        }
    }

    fun clearSelection() {
        selectedPageIdx = -1
        selectionStartWordIdx = -1
        selectionEndWordIdx = -1
    }

    fun handlePageLongPress(pageIdx: Int, normX: Float, normY: Float) {
        scope.launch {
            val words = wordCache[pageIdx] ?: run {
                val doc = pdDoc ?: book?.filePath?.let { p ->
                    withContext(Dispatchers.IO) { runCatching { PDDocument.load(File(p)) }.getOrNull() }
                        ?.also { pdDoc = it }
                } ?: return@launch
                val extracted = extractPageWords(doc, pageIdx + 1, textMutex)
                wordCache[pageIdx] = extracted
                extracted
            }
            val hitIdx = findWordAt(words, normX, normY)
            if (hitIdx >= 0) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                selectedPageIdx = pageIdx
                selectionStartWordIdx = hitIdx
                selectionEndWordIdx = hitIdx
            }
        }
    }

    fun handlePageTap(pageIdx: Int, normX: Float, normY: Float) {
        if (selectedPageIdx == pageIdx && selectionStartWordIdx >= 0) {
            val words = wordCache[pageIdx]
            val hitIdx = if (words != null) findWordAt(words, normX, normY) else -1
            if (hitIdx >= 0) {
                selectionEndWordIdx = hitIdx
                return
            }
            clearSelection()
            return
        }
        if (selectedPageIdx >= 0) {
            clearSelection()
        } else {
            showControls = !showControls
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                awaitEachGesture {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressed = event.changes.count { it.pressed }
                        if (pressed >= 2) {
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val newScale = (zoomScale * zoom).coerceIn(1f, 4f)
                            zoomScale = newScale
                            if (newScale > 1.01f) {
                                val maxOffset = (newScale - 1f) * 600f
                                panX = (panX + pan.x).coerceIn(-maxOffset, maxOffset)
                                panY = (panY + pan.y).coerceIn(-maxOffset, maxOffset)
                            } else {
                                panX = 0f
                                panY = 0f
                            }
                            event.changes.forEach { it.consume() }
                        }
                        if (event.changes.none { it.pressed }) break
                    }
                }
            }
    ) {
        when {
            errorMsg != null -> {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Rounded.ErrorOutline, null, tint = AppColors.Red, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(errorMsg!!, color = AppColors.TextPrimary, fontSize = 14.sp)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onBack) { Text("Go Back") }
                }
            }

            renderer == null -> {
                CircularProgressIndicator(color = AppColors.TextPrimary, modifier = Modifier.align(Alignment.Center))
            }

            layoutMode == PdfLayoutMode.VERTICAL -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoomScale
                            scaleY = zoomScale
                            translationX = panX
                            translationY = panY
                        },
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(totalPages, key = { it }) { pageIdx ->
                        PdfPageBitmapView(
                            renderer = renderer!!,
                            pageIndex = pageIdx,
                            totalPages = totalPages,
                            mutex = renderMutex,
                            cache = pageCache,
                            colorFilter = colorFilter,
                            words = if (selectedPageIdx == pageIdx) wordCache[pageIdx] else null,
                            selStart = if (selectedPageIdx == pageIdx) selectionStartWordIdx else -1,
                            selEnd = if (selectedPageIdx == pageIdx) selectionEndWordIdx else -1,
                            onTap = { nx, ny -> handlePageTap(pageIdx, nx, ny) },
                            onLongPress = { nx, ny -> handlePageLongPress(pageIdx, nx, ny) }
                        )
                    }
                }
            }

            else -> {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoomScale
                            scaleY = zoomScale
                            translationX = panX
                            translationY = panY
                        }
                ) { pageIdx ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        PdfPageBitmapView(
                            renderer = renderer!!,
                            pageIndex = pageIdx,
                            totalPages = totalPages,
                            mutex = renderMutex,
                            cache = pageCache,
                            colorFilter = colorFilter,
                            words = if (selectedPageIdx == pageIdx) wordCache[pageIdx] else null,
                            selStart = if (selectedPageIdx == pageIdx) selectionStartWordIdx else -1,
                            selEnd = if (selectedPageIdx == pageIdx) selectionEndWordIdx else -1,
                            onTap = { nx, ny -> handlePageTap(pageIdx, nx, ny) },
                            onLongPress = { nx, ny -> handlePageLongPress(pageIdx, nx, ny) }
                        )
                    }
                }
            }
        }

        // Top Bar (NO Translate button)
        AnimatedVisibility(
            visible = showControls,
            enter = slideInVertically { -it },
            exit = slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.92f), Color.Transparent)))
                    .statusBarsPadding()
                    .height(56.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = book?.title ?: "",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = book?.author ?: "",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { showLayoutSheet = true }) {
                    Icon(Icons.Rounded.ViewAgenda, null, tint = Color.White.copy(alpha = 0.85f))
                }
                IconButton(onClick = { showThemeSheet = true }) {
                    Icon(currentTheme.icon, null, tint = Color.White.copy(alpha = 0.85f))
                }
                IconButton(onClick = { showGoToDialog = true }) {
                    Icon(Icons.Rounded.FindInPage, null, tint = Color.White.copy(alpha = 0.85f))
                }
            }
        }

        // Small Black Floating Selection Toolbar (Copy + Translate)
        if (!selectedText.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 92.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black)
                        .border(1.5.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(20.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF141414))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.FormatQuote, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = selectedText,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        // Shrink / Extend selection by words
                        val wordsCount = wordCache[selectedPageIdx]?.size ?: 0
                        IconButton(
                            onClick = {
                                val lo = minOf(selectionStartWordIdx, selectionEndWordIdx)
                                val hi = maxOf(selectionStartWordIdx, selectionEndWordIdx)
                                if (hi > lo) {
                                    selectionStartWordIdx = lo
                                    selectionEndWordIdx = hi - 1
                                }
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Rounded.Remove, "Shrink selection", tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
                        }
                        IconButton(
                            onClick = {
                                val hi = maxOf(selectionStartWordIdx, selectionEndWordIdx)
                                val lo = minOf(selectionStartWordIdx, selectionEndWordIdx)
                                if (hi + 1 < wordsCount) {
                                    selectionStartWordIdx = lo
                                    selectionEndWordIdx = hi + 1
                                }
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Rounded.Add, "Extend selection", tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = { clearSelection() }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Close, null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(16.dp))
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1F1F1F))
                                .border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                .clickable {
                                    translateTarget = selectedText
                                }
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Translate, null, tint = Color.White, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Translate", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF141414))
                                .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(12.dp))
                                .clickable {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Selected Text", selectedText))
                                    Toast.makeText(context, "Text copied to clipboard", Toast.LENGTH_SHORT).show()
                                    clearSelection()
                                }
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy", color = Color.White.copy(alpha = 0.8f), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        // Bottom Bar
        if (totalPages > 0) {
            AnimatedVisibility(
                visible = showControls,
                enter = slideInVertically { it },
                exit = slideOutVertically { it },
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.92f))))
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Slider(
                        value = currentPage.toFloat(),
                        onValueChange = { jumpToPage(it.toInt()) },
                        valueRange = 1f..totalPages.toFloat().coerceAtLeast(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                        )
                    )
                    Text(
                        text = "Page $currentPage of $totalPages • ${(currentPage * 100 / totalPages)}%",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 11.sp
                    )
                }
            }
        }
    }

    if (showThemeSheet) {
        val themeSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showThemeSheet = false },
            sheetState = themeSheetState,
            containerColor = AppColors.Surface2
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("Reading Theme", color = AppColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                PdfTheme.entries.forEach { t ->
                    ListTileRow(
                        label = t.label,
                        icon = t.icon,
                        selected = t == currentTheme,
                        onClick = { currentTheme = t; showThemeSheet = false }
                    )
                }
            }
        }
    }

    if (showLayoutSheet) {
        val layoutSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showLayoutSheet = false },
            sheetState = layoutSheetState,
            containerColor = AppColors.Surface2
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("Page Layout Mode", color = AppColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                PdfLayoutMode.entries.forEach { m ->
                    ListTileRow(
                        label = m.label,
                        icon = if (m == PdfLayoutMode.VERTICAL) Icons.Rounded.UnfoldMore else Icons.Rounded.Swipe,
                        selected = m == layoutMode,
                        onClick = { layoutMode = m; showLayoutSheet = false }
                    )
                }
            }
        }
    }

    if (showGoToDialog) {
        var pageInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showGoToDialog = false },
            containerColor = AppColors.Surface2,
            title = { Text("Go to Page", color = AppColors.TextPrimary) },
            text = {
                OutlinedTextField(
                    value = pageInput,
                    onValueChange = { pageInput = it.filter { ch -> ch.isDigit() } },
                    placeholder = { Text("1 – $totalPages", color = AppColors.TextMuted) },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val p = pageInput.toIntOrNull()
                    if (p != null) jumpToPage(p)
                    showGoToDialog = false
                }) { Text("Go", color = AppColors.TextPrimary) }
            },
            dismissButton = {
                TextButton(onClick = { showGoToDialog = false }) {
                    Text("Cancel", color = AppColors.TextSecondary)
                }
            }
        )
    }

    translateTarget?.let { txt ->
        TranslationBottomSheet(originalText = txt, onDismiss = { translateTarget = null })
    }
}

@Composable
private fun PdfPageBitmapView(
    renderer: PdfRenderer,
    pageIndex: Int,
    totalPages: Int,
    mutex: Mutex,
    cache: LruCache<Int, Bitmap>,
    colorFilter: ColorFilter?,
    words: List<PdfWordBox>?,
    selStart: Int,
    selEnd: Int,
    onTap: (Float, Float) -> Unit,
    onLongPress: (Float, Float) -> Unit
) {
    var bitmap by remember(pageIndex) { mutableStateOf(cache.get(pageIndex)) }

    LaunchedEffect(pageIndex) {
        if (bitmap == null) {
            bitmap = renderPdfPage(renderer, pageIndex, mutex, cache)
        }
        val next = pageIndex + 1
        if (next < totalPages && cache.get(next) == null) {
            renderPdfPage(renderer, next, mutex, cache)
        }
    }

    val bmp = bitmap
    if (bmp != null) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(pageIndex) {
                    detectTapGestures(
                        onTap = { pos ->
                            if (size.width > 0 && size.height > 0) {
                                onTap(pos.x / size.width, pos.y / size.height)
                            }
                        },
                        onLongPress = { pos ->
                            if (size.width > 0 && size.height > 0) {
                                onLongPress(pos.x / size.width, pos.y / size.height)
                            }
                        }
                    )
                }
        ) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Page ${pageIndex + 1}",
                contentScale = ContentScale.FillWidth,
                colorFilter = colorFilter,
                modifier = Modifier.fillMaxWidth()
            )
            if (words != null && selStart >= 0 && selEnd >= 0) {
                val lo = minOf(selStart, selEnd).coerceIn(0, words.lastIndex)
                val hi = maxOf(selStart, selEnd).coerceIn(0, words.lastIndex)
                Canvas(modifier = Modifier.matchParentSize()) {
                    for (i in lo..hi) {
                        val w = words[i]
                        drawRect(
                            color = Color(0x554FC3F7),
                            topLeft = Offset(w.left * size.width, w.top * size.height),
                            size = Size(
                                ((w.right - w.left) * size.width).coerceAtLeast(4f),
                                ((w.bottom - w.top) * size.height).coerceAtLeast(4f)
                            )
                        )
                    }
                }
            }
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(460.dp)
                .background(AppColors.Surface2),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = AppColors.TextMuted, modifier = Modifier.size(22.dp))
        }
    }
}

private suspend fun renderPdfPage(
    renderer: PdfRenderer,
    pageIndex: Int,
    mutex: Mutex,
    cache: LruCache<Int, Bitmap>
): Bitmap? = withContext(Dispatchers.IO) {
    cache.get(pageIndex)?.let { return@withContext it }
    mutex.withLock {
        cache.get(pageIndex)?.let { return@withContext it }
        runCatching {
            renderer.openPage(pageIndex).use { page ->
                val width = 800
                val height = (page.height.toFloat() * width / page.width).toInt().coerceAtLeast(1)
                val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                Canvas(bmp).drawColor(android.graphics.Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                cache.put(pageIndex, bmp)
                bmp
            }
        }.getOrNull()
    }
}

private suspend fun extractPageWords(
    doc: PDDocument,
    pageNumber: Int,
    mutex: Mutex
): List<PdfWordBox> = withContext(Dispatchers.IO) {
    mutex.withLock {
        runCatching {
            val page = doc.getPage(pageNumber - 1)
            val box = page.cropBox ?: page.mediaBox
            val pageW = box.width.coerceAtLeast(1f)
            val pageH = box.height.coerceAtLeast(1f)
            val words = mutableListOf<PdfWordBox>()

            val stripper = object : PDFTextStripper() {
                init {
                    sortByPosition = true
                }
                override fun writeString(text: String, textPositions: List<TextPosition>) {
                    if (textPositions.isEmpty()) return
                    var start = 0
                    while (start < textPositions.size) {
                        while (start < textPositions.size && textPositions[start].unicode.isBlank()) start++
                        if (start >= textPositions.size) break
                        var end = start
                        val sb = StringBuilder()
                        while (end < textPositions.size && !textPositions[end].unicode.isBlank()) {
                            sb.append(textPositions[end].unicode)
                            end++
                        }
                        val sub = textPositions.subList(start, end)
                        val minX = sub.minOf { it.xDirAdj }
                        val maxX = sub.maxOf { it.xDirAdj + it.widthDirAdj }
                        val minY = sub.minOf { it.yDirAdj - it.heightDir }
                        val maxY = sub.maxOf { it.yDirAdj + 2f }
                        val wordText = sb.toString().trim()
                        if (wordText.isNotEmpty()) {
                            words.add(
                                PdfWordBox(
                                    text = wordText,
                                    left = (minX / pageW).coerceIn(0f, 1f),
                                    top = (minY / pageH).coerceIn(0f, 1f),
                                    right = (maxX / pageW).coerceIn(0f, 1f),
                                    bottom = (maxY / pageH).coerceIn(0f, 1f)
                                )
                            )
                        }
                        start = end + 1
                    }
                }
            }
            stripper.startPage = pageNumber
            stripper.endPage = pageNumber
            stripper.getText(doc)
            words
        }.getOrDefault(emptyList())
    }
}

private fun findWordAt(words: List<PdfWordBox>, nx: Float, ny: Float): Int {
    val exact = words.indexOfFirst { w ->
        nx in (w.left - 0.015f)..(w.right + 0.015f) && ny in (w.top - 0.015f)..(w.bottom + 0.015f)
    }
    if (exact >= 0) return exact
    var bestIdx = -1
    var bestDist = 0.05f
    words.forEachIndexed { i, w ->
        val cx = (w.left + w.right) * 0.5f
        val cy = (w.top + w.bottom) * 0.5f
        val d = abs(cx - nx) + abs(cy - ny)
        if (d < bestDist) {
            bestDist = d
            bestIdx = i
        }
    }
    return bestIdx
}

@Composable
private fun ListTileRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = if (selected) AppColors.TextPrimary else AppColors.TextSecondary)
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            color = if (selected) AppColors.TextPrimary else AppColors.TextSecondary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(Icons.Rounded.CheckCircle, null, tint = AppColors.TextPrimary)
        }
    }
}
