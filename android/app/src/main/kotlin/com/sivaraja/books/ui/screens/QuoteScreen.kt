package com.sivaraja.books.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sivaraja.books.ui.theme.AppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.random.Random

private const val DEFAULT_QUOTE_TEXT = "A room without books is like a body without a soul."
private const val DEFAULT_QUOTE_AUTHOR = "Marcus Tullius Cicero"

private fun pickRandomQuoteFast(context: Context): Pair<String, String> {
    return try {
        context.assets.open("quotes.json").bufferedReader().use { reader ->
            // Seek to a random byte/char offset to avoid parsing the entire ~920 KB JSON array.
            val approxChars = 900_000L
            val skipChars = Random.nextLong(0L, approxChars - 4_096L)
            if (skipChars > 0L) {
                var remaining = skipChars
                while (remaining > 0L) {
                    val skipped = reader.skip(remaining)
                    if (skipped <= 0L) break
                    remaining -= skipped
                }
            }

            // Read forward until the start of the next JSON object '{', then collect until '}'.
            val sb = StringBuilder()
            var insideObject = false
            var lineCount = 0
            while (lineCount < 200) {
                val line = reader.readLine() ?: break
                lineCount++
                val trimmed = line.trim()
                if (!insideObject) {
                    if (trimmed.startsWith("{")) {
                        insideObject = true
                        sb.append(trimmed)
                        if (trimmed.endsWith("}") || trimmed.endsWith("},")) break
                    }
                } else {
                    sb.append('\n').append(trimmed)
                    if (trimmed == "}" || trimmed == "},") break
                }
            }

            val raw = sb.toString().trimEnd(',')
            if (raw.startsWith("{") && raw.endsWith("}")) {
                val obj = JSONObject(raw)
                val text = obj.optString("quoteText", DEFAULT_QUOTE_TEXT).ifBlank { DEFAULT_QUOTE_TEXT }
                val author = obj.optString("quoteAuthor", DEFAULT_QUOTE_AUTHOR).trim().ifEmpty { "Unknown" }
                text to author
            } else {
                DEFAULT_QUOTE_TEXT to DEFAULT_QUOTE_AUTHOR
            }
        }
    } catch (_: Exception) {
        DEFAULT_QUOTE_TEXT to DEFAULT_QUOTE_AUTHOR
    }
}

@Composable
fun QuoteScreen(onContinue: () -> Unit) {
    val context = LocalContext.current
    val initialQuote = remember {
        val prefs = context.getSharedPreferences("booksr_prefs", Context.MODE_PRIVATE)
        val cachedText = prefs.getString("nextQuoteText", null)
        val cachedAuthor = prefs.getString("nextQuoteAuthor", null)
        if (!cachedText.isNullOrBlank()) {
            cachedText to (cachedAuthor ?: DEFAULT_QUOTE_AUTHOR)
        } else {
            DEFAULT_QUOTE_TEXT to DEFAULT_QUOTE_AUTHOR
        }
    }

    // Pre-cache a fresh random quote in the background for the next app launch.
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val (nextText, nextAuthor) = pickRandomQuoteFast(context)
            context.getSharedPreferences("booksr_prefs", Context.MODE_PRIVATE)
                .edit()
                .putString("nextQuoteText", nextText)
                .putString("nextQuoteAuthor", nextAuthor)
                .apply()
        }
    }

    val quoteText = initialQuote.first
    val quoteAuthor = initialQuote.second

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onContinue
            )
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Rounded.FormatQuote,
                contentDescription = null,
                tint = AppColors.TextMuted,
                modifier = Modifier.size(48.dp)
            )
            Spacer(Modifier.height(24.dp))
            Text(
                text = quoteText,
                textAlign = TextAlign.Center,
                color = AppColors.TextPrimary,
                fontSize = 22.sp,
                lineHeight = 35.sp,
                fontFamily = FontFamily.Serif,
                fontStyle = FontStyle.Italic,
                letterSpacing = 0.5.sp
            )
            Spacer(Modifier.height(32.dp))
            Text(
                text = "— $quoteAuthor",
                textAlign = TextAlign.Center,
                color = AppColors.TextSecondary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp
            )
        }

        Text(
            text = "Tap anywhere to continue",
            color = AppColors.TextMuted,
            fontSize = 11.sp,
            letterSpacing = 2.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 50.dp)
        )
    }
}
