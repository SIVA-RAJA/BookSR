package com.sivaraja.books.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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

    suspend fun runTranslation() {
        isTranslating = true
        errorMsg = null
        try {
            translatedText = TranslationService.instance.translate(originalText)
        } catch (e: Exception) {
            errorMsg = "Translation failed: ${e.message}"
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = AppColors.Surface2,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Translate, null, tint = AppColors.TextPrimary)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "English → Tamil (Offline)",
                    color = AppColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(14.dp))

            // Original snippet
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(AppColors.Surface3)
                    .border(1.dp, AppColors.Border, RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Text(
                    text = originalText,
                    color = AppColors.TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            }

            Spacer(Modifier.height(14.dp))

            when {
                isChecking || isTranslating -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = AppColors.TextPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = if (isChecking) "Checking offline model…" else "Translating…",
                            color = AppColors.TextSecondary,
                            fontSize = 13.sp
                        )
                    }
                }

                !isModelDownloaded -> {
                    Text(
                        text = "One-time offline Tamil AI model (~30 MB). Works over Wi-Fi, Hotspot, or Cellular data.",
                        color = AppColors.TextSecondary,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                isDownloading = true
                                errorMsg = null
                                try {
                                    withTimeout(30_000L) {
                                        TranslationService.instance.downloadModel()
                                    }
                                    isModelDownloaded = true
                                    isDownloading = false
                                    runTranslation()
                                } catch (_: Exception) {
                                    val ready = runCatching { TranslationService.instance.isModelDownloaded() }.getOrDefault(false)
                                    isDownloading = false
                                    if (ready) {
                                        isModelDownloaded = true
                                        runTranslation()
                                    } else {
                                        errorMsg = "Download is queued by Android Play Services. Use Google Translate below for instant results, or retry."
                                    }
                                }
                            }
                        },
                        enabled = !isDownloading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppColors.Primary,
                            contentColor = AppColors.TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isDownloading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = AppColors.TextPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Downloading… (${downloadSeconds}s)")
                        } else {
                            Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Download Offline Tamil Model")
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            val url = "https://translate.google.com/?sl=en&tl=ta&text=${Uri.encode(originalText)}&op=translate"
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.OpenInBrowser, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Translate in Google Translate")
                    }
                }

                translatedText != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(AppColors.Surface)
                            .border(1.dp, AppColors.BorderBright, RoundedCornerShape(12.dp))
                            .padding(14.dp)
                    ) {
                        Text(
                            text = translatedText!!,
                            color = AppColors.TextPrimary,
                            fontSize = 15.sp,
                            lineHeight = 23.sp
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Tamil Translation", translatedText))
                                Toast.makeText(context, "Copied translation", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy")
                        }
                        OutlinedButton(
                            onClick = {
                                val url = "https://translate.google.com/?sl=en&tl=ta&text=${Uri.encode(originalText)}&op=translate"
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.OpenInBrowser, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Google")
                        }
                    }
                }
            }

            if (errorMsg != null) {
                Spacer(Modifier.height(10.dp))
                Text(text = errorMsg!!, color = AppColors.Red, fontSize = 12.sp)
            }
        }
    }
}
