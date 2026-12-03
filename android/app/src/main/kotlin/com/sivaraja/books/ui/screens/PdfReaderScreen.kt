package com.sivaraja.books.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalTextToolbar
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
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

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

    var book by remember { mutableStateOf<Book?>(null) }
    var renderer by remember { mutableStateOf<PdfRenderer?>(null) }
    var pfd by remember { mutableStateOf<ParcelFileDescriptor?>(null) }
    val renderMutex = remember { Mutex() }
    val pageCache = remember {
        object : LruCache<Int, Bitmap>(24) {}
    }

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
    var selectablePageText by remember { mutableStateOf<String?>(null) }
    var translateTarget by remember { mutableStateOf<String?>(null) }

    val customToolbar = rememberBookSRTextToolbar { selected ->
        selectablePageText = null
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
            runCatching { renderer?.close() }
            runCatching { pfd?.close() }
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
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { showControls = !showControls },
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(totalPages, key = { it }) { pageIdx ->
                        PdfPageBitmapView(
                            renderer = renderer!!,
                            pageIndex = pageIdx,
                            totalPages = totalPages,
                            mutex = renderMutex,
                            cache = pageCache,
                            colorFilter = colorFilter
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
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { showControls = !showControls }
                ) { pageIdx ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        PdfPageBitmapView(
                            renderer = renderer!!,
                            pageIndex = pageIdx,
                            totalPages = totalPages,
                            mutex = renderMutex,
                            cache = pageCache,
                            colorFilter = colorFilter
                        )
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
                IconButton(onClick = {
                    val path = book?.filePath ?: return@IconButton
                    scope.launch {
                        val extracted = withContext(Dispatchers.IO) {
                            extractPdfPageText(path, currentPage)
                        }
                        selectablePageText = extracted.ifBlank { "No extractable text on this page." }
                    }
                }) {
                    Icon(Icons.Rounded.Translate, null, tint = Color.White.copy(alpha = 0.85f))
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
        ModalBottomSheet(onDismissRequest = { showThemeSheet = false }, containerColor = AppColors.Surface2) {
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
        ModalBottomSheet(onDismissRequest = { showLayoutSheet = false }, containerColor = AppColors.Surface2) {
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

    selectablePageText?.let { text ->
        ModalBottomSheet(
            onDismissRequest = { selectablePageText = null },
            containerColor = AppColors.Surface2,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Select Word to Copy or Translate",
                        color = AppColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = {
                        val url = "https://www.google.com/search?q=${Uri.encode(text.take(200))}"
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        selectablePageText = null
                    }) {
                        Text("Chrome", color = AppColors.TextSecondary, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                        .clip(RoundedCornerShape(12.dp))
                        .background(AppColors.Surface3)
                        .padding(14.dp)
                ) {
                    CompositionLocalProvider(LocalTextToolbar provides customToolbar) {
                        SelectionContainer {
                            Text(
                                text = text,
                                color = AppColors.TextPrimary,
                                fontSize = 14.sp,
                                lineHeight = 22.sp
                            )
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

@Composable
private fun PdfPageBitmapView(
    renderer: PdfRenderer,
    pageIndex: Int,
    totalPages: Int,
    mutex: Mutex,
    cache: LruCache<Int, Bitmap>,
    colorFilter: ColorFilter?
) {
    var bitmap by remember(pageIndex) { mutableStateOf(cache.get(pageIndex)) }

    LaunchedEffect(pageIndex) {
        if (bitmap == null) {
            bitmap = renderPdfPage(renderer, pageIndex, mutex, cache)
        }
        // Pre-warm next page in background after current page is ready
        val next = pageIndex + 1
        if (next < totalPages && cache.get(next) == null) {
            renderPdfPage(renderer, next, mutex, cache)
        }
    }

    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = "Page ${pageIndex + 1}",
            contentScale = ContentScale.FillWidth,
            colorFilter = colorFilter,
            modifier = Modifier.fillMaxWidth()
        )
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
                // PdfRenderer requires ARGB_8888
                val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                Canvas(bmp).drawColor(android.graphics.Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                cache.put(pageIndex, bmp)
                bmp
            }
        }.getOrNull()
    }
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

private fun extractPdfPageText(filePath: String, pageNumber: Int): String {
    return try {
        PDDocument.load(File(filePath)).use { doc ->
            val stripper = PDFTextStripper().apply {
                startPage = pageNumber
                endPage = pageNumber
            }
            stripper.getText(doc).trim()
        }
    } catch (_: Exception) {
        ""
    }
}
