package com.sivaraja.books.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sivaraja.books.service.TranslationService
import com.sivaraja.books.ui.theme.AppColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslationBottomSheet(
    originalText: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isModelReady by remember { mutableStateOf(false) }
    var isPreparing by remember { mutableStateOf(true) }
    var isTranslating by remember { mutableStateOf(false) }
    var translatedText by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val wordCount = remember(originalText) {
        originalText.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.size
    }

    suspend fun runTranslation() {
        isTranslating = true
        errorMsg = null
        try {
            translatedText = TranslationService.instance.translate(originalText)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorMsg = "Failed to translate text: ${e.message}"
        } finally {
            isTranslating = false
        }
    }

    suspend fun prepareModel() {
        isPreparing = true
        errorMsg = null
        try {
            val ready = TranslationService.instance.ensureBundledModelInstalled(context)
            if (ready) {
                isModelReady = true
            } else {
                errorMsg = "Offline Tamil model could not be prepared."
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorMsg = "Failed to prepare offline model: ${e.message}"
        } finally {
            isPreparing = false
        }
    }

    LaunchedEffect(originalText) {
        translatedText = null
        prepareModel()
    }

    LaunchedEffect(originalText, isModelReady) {
        if (isModelReady && translatedText == null) {
            runTranslation()
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    fun dismissSheet() {
        scope.launch {
            runCatching { sheetState.hide() }
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AppColors.Surface2,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial
                        )
                        val firstUp = awaitTapUp(firstDown, PointerEventPass.Initial, viewConfiguration.touchSlop)
                        if (firstUp != null) {
                            val secondDown = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) {
                                awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial
                                )
                            }
                            if (secondDown != null) {
                                secondDown.consume()
                                val secondUp = awaitTapUp(secondDown, PointerEventPass.Initial, viewConfiguration.touchSlop)
                                if (secondUp != null) {
                                    secondUp.consume()
                                    dismissSheet()
                                }
                            }
                        }
                    }
                }
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .padding(bottom = 24.dp)
        ) {
            // Original text header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Language, null, tint = AppColors.TextMuted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "English (Original)",
                    color = AppColors.TextMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "$wordCount ${if (wordCount == 1) "word" else "words"} • 2x tap to close",
                    color = AppColors.TextMuted,
                    fontSize = 11.sp
                )
                Spacer(Modifier.width(4.dp))
                IconButton(
                    onClick = { dismissSheet() },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(Icons.Rounded.Close, "Close", tint = AppColors.TextMuted, modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.height(8.dp))

            // Original English box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 140.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(AppColors.Bg)
                    .border(1.dp, AppColors.Border, RoundedCornerShape(12.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                SelectionContainer {
                    Text(
                        text = originalText,
                        color = AppColors.TextPrimary,
                        fontSize = 14.sp,
                        lineHeight = 21.sp
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = AppColors.Border)
            Spacer(Modifier.height(16.dp))

            // Translation header
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Translate, null, tint = AppColors.TextPrimary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Tamil (Translation)",
                    color = AppColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(12.dp))

            when {
                errorMsg != null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(AppColors.Red.copy(alpha = 0.1f))
                            .border(1.dp, AppColors.Red.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                            .padding(14.dp)
                    ) {
                        Text(text = errorMsg!!, color = AppColors.Red, fontSize = 13.sp, lineHeight = 18.sp)
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    if (!isModelReady) {
                                        prepareModel()
                                    } else {
                                        runTranslation()
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppColors.Primary,
                                contentColor = AppColors.TextPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Retry", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                isPreparing || isTranslating -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = AppColors.TextPrimary, modifier = Modifier.size(24.dp))
                        if (isPreparing) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Preparing offline Tamil model...",
                                color = AppColors.TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                translatedText != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(AppColors.Bg)
                            .border(1.dp, AppColors.Border, RoundedCornerShape(12.dp))
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp)
                    ) {
                        SelectionContainer {
                            Text(
                                text = translatedText!!,
                                color = AppColors.TextPrimary,
                                fontSize = 16.sp,
                                lineHeight = 24.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Tamil Translation", translatedText))
                            Toast.makeText(context, "Copied translation", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy Translation")
                    }
                }

                else -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = AppColors.TextPrimary, modifier = Modifier.size(24.dp))
                    }
                }
            }
        }
    }
}

private suspend fun AwaitPointerEventScope.awaitTapUp(
    down: PointerInputChange,
    pass: PointerEventPass,
    touchSlop: Float
): PointerInputChange? {
    while (true) {
        val event = awaitPointerEvent(pass)
        if (event.changes.count { it.pressed } >= 2) return null
        val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull() ?: return null
        if (!change.pressed) return change
        if ((change.position - down.position).getDistance() > touchSlop) return null
    }
}
