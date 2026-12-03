package com.sivaraja.books.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sivaraja.books.service.TranslationService
import com.sivaraja.books.ui.theme.AppColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslationBottomSheet(
    originalText: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isModelDownloaded by remember { mutableStateOf(false) }
    var isChecking by remember { mutableStateOf(true) }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadSeconds by remember { mutableIntStateOf(0) }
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
        } catch (e: Exception) {
            errorMsg = "Failed to translate text: ${e.message}"
        } finally {
            isTranslating = false
        }
    }

    LaunchedEffect(originalText) {
        isChecking = true
        try {
            val downloaded = TranslationService.instance.isModelDownloaded()
            isModelDownloaded = downloaded
            isChecking = false
            if (downloaded) {
                runTranslation()
            }
        } catch (e: Exception) {
            isChecking = false
            errorMsg = "Error checking model: ${e.message}"
        }
    }

    // Poll every 1.5s while downloading so completion is detected immediately
    LaunchedEffect(isDownloading) {
        if (!isDownloading) return@LaunchedEffect
        downloadSeconds = 0
        while (isDownloading) {
            delay(1500)
            downloadSeconds += 2
            val ready = runCatching { TranslationService.instance.isModelDownloaded() }.getOrDefault(false)
            if (ready) {
                isModelDownloaded = true
                isDownloading = false
                runTranslation()
                break
            }
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AppColors.Surface2,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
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
                    text = "$wordCount ${if (wordCount == 1) "word" else "words"}",
                    color = AppColors.TextMuted,
                    fontSize = 11.sp
                )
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
                            .padding(12.dp)
                    ) {
                        Text(text = errorMsg!!, color = AppColors.Red, fontSize = 13.sp)
                    }
                }

                isChecking -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = AppColors.TextPrimary, modifier = Modifier.size(24.dp))
                    }
                }

                !isModelDownloaded -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(AppColors.Bg)
                            .border(1.dp, AppColors.Border, RoundedCornerShape(12.dp))
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            if (isDownloading) Icons.Rounded.CloudDownload else Icons.Rounded.Download,
                            null,
                            tint = AppColors.TextSecondary,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = if (isDownloading) "Downloading Offline Model... (${downloadSeconds}s)"
                            else "Offline Tamil Translation Required",
                            color = AppColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (isDownloading)
                                "Fetching the ~30MB Tamil pack. It will auto-translate as soon as finished."
                            else
                                "Download the Tamil translation model (~30MB) once for offline translation.",
                            color = AppColors.TextSecondary,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    isDownloading = true
                                    errorMsg = null
                                    try {
                                        withTimeout(120_000L) {
                                            TranslationService.instance.downloadModel()
                                        }
                                        isModelDownloaded = true
                                        isDownloading = false
                                        runTranslation()
                                    } catch (e: Exception) {
                                        val ready = runCatching { TranslationService.instance.isModelDownloaded() }.getOrDefault(false)
                                        isDownloading = false
                                        if (ready) {
                                            isModelDownloaded = true
                                            runTranslation()
                                        } else {
                                            errorMsg = "Download failed or timed out: ${e.message}"
                                        }
                                    }
                                }
                            },
                            enabled = !isDownloading,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppColors.Primary,
                                contentColor = AppColors.TextPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isDownloading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = AppColors.TextPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Downloading (${downloadSeconds}s)...")
                            } else {
                                Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Download Offline Model (30MB)", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                isTranslating || translatedText == null -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = AppColors.TextPrimary, modifier = Modifier.size(24.dp))
                    }
                }

                else -> {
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
            }
        }
    }
}
