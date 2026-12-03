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
import kotlinx.coroutines.withContext
import java.io.File

private enum class TextTheme(val bg: Color, val fg: Color, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    DARK(Color.Black, Color(0xFFE8E4D9), Icons.Rounded.DarkMode),
    SEPIA(Color(0xFFF5EDDC), Color(0xFF3B2F1E), Icons.Rounded.WbSunny),
    LIGHT(Color(0xFFF8F8F8), Color(0xFF1A1A1A), Icons.Rounded.LightMode)
}

@Composable
fun TextReaderScreen(
    bookId: Long,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val db = remember { DBHelper.getInstance(context) }
    val listState = rememberLazyListState()
    val lifecycleOwner = LocalLifecycleOwner.current

    var book by remember { mutableStateOf<Book?>(null) }
    var content by remember { mutableStateOf<String?>(null) }
    val paragraphs = remember(content) {
        content?.split(Regex("\n\\s*\n"))?.filter { it.isNotBlank() } ?: emptyList()
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showControls by remember { mutableStateOf(true) }
    var fontSize by remember { mutableFloatStateOf(16f) }
    var theme by remember { mutableStateOf(TextTheme.DARK) }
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
            return@LaunchedEffect
        }
        val file = File(loaded.filePath)
        if (!file.exists()) {
            errorMsg = "File not found:\n${loaded.filePath}"
            return@LaunchedEffect
        }
        content = withContext(Dispatchers.IO) { file.readText() }
    }

    val progress = remember(listState.firstVisibleItemIndex, paragraphs.size) {
        if (paragraphs.size > 1) {
            (listState.firstVisibleItemIndex.toFloat() / (paragraphs.size - 1)).coerceIn(0f, 1f)
        } else if (paragraphs.isNotEmpty()) 1f else 0f
    }

    LaunchedEffect(paragraphs.size) {
        val b = book ?: return@LaunchedEffect
        if (paragraphs.isNotEmpty() && b.readingProgress > 0.0) {
            val targetIdx = (b.readingProgress * (paragraphs.size - 1)).toInt().coerceIn(0, paragraphs.size - 1)
            listState.scrollToItem(targetIdx)
        }
    }

    LaunchedEffect(progress) {
        val b = book ?: return@LaunchedEffect
        if (paragraphs.isNotEmpty() && b.id != null) {
            val virtualCur = (progress * 1000).toInt()
            withContext(Dispatchers.IO) {
                db.updateReadingProgress(b.id, virtualCur, 1000)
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
            errorMsg != null -> {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Rounded.ErrorOutline, null, tint = AppColors.Red, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(errorMsg!!, color = theme.fg, fontSize = 14.sp)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onBack) { Text("Go Back") }
                }
            }

            content == null -> {
                CircularProgressIndicator(
                    color = AppColors.TextPrimary,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            else -> {
                CompositionLocalProvider(LocalTextToolbar provides customToolbar) {
                    SelectionContainer {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 84.dp, bottom = 100.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { showControls = !showControls }
                        ) {
                            itemsIndexed(paragraphs, key = { idx, _ -> idx }) { _, para ->
                                Text(
                                    text = para,
                                    color = theme.fg,
                                    fontSize = fontSize.sp,
                                    lineHeight = (fontSize * 1.75f).sp,
                                    fontFamily = FontFamily.Serif
                                )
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
                Text(
                    text = book?.title ?: "",
                    color = theme.fg,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = {
                    theme = TextTheme.entries[(theme.ordinal + 1) % TextTheme.entries.size]
                }) {
                    Icon(theme.icon, null, tint = theme.fg.copy(alpha = 0.8f))
                }
            }
        }

        // Bottom Bar
        if (content != null) {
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
                        text = "${(progress * 100).toInt()}% complete",
                        color = theme.fg.copy(alpha = 0.6f),
                        fontSize = 11.sp
                    )
                }
            }
        }
    }

    translateTarget?.let { txt ->
        TranslationBottomSheet(originalText = txt, onDismiss = { translateTarget = null })
    }
}
