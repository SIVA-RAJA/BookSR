package com.sivaraja.books.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material3.CircularProgressIndicator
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
import org.json.JSONArray

@Composable
fun QuoteScreen(onContinue: () -> Unit) {
    val context = LocalContext.current
    var isLoading by remember { mutableStateOf(true) }
    var quoteText by remember { mutableStateOf("") }
    var quoteAuthor by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            try {
                val jsonString = context.assets.open("quotes.json").bufferedReader().use { it.readText() }
                val jsonList = JSONArray(jsonString)
                val prefs = context.getSharedPreferences("booksr_prefs", Context.MODE_PRIVATE)
                val lastIdx = prefs.getInt("lastQuoteIndex", -1)
                var nextIdx: Int
                do {
                    nextIdx = (System.nanoTime() % jsonList.length()).toInt().let { if (it < 0) -it else it }
                } while (nextIdx == lastIdx && jsonList.length() > 1)
                prefs.edit().putInt("lastQuoteIndex", nextIdx).apply()

                val obj = jsonList.getJSONObject(nextIdx)
                quoteText = obj.optString("quoteText", "A room without books is like a body without a soul.")
                val author = obj.optString("quoteAuthor", "Marcus Tullius Cicero").trim()
                quoteAuthor = author.ifEmpty { "Unknown" }
            } catch (e: Exception) {
                quoteText = "A room without books is like a body without a soul."
                quoteAuthor = "Marcus Tullius Cicero"
            } finally {
                isLoading = false
            }
        }
    }

    if (isLoading) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = AppColors.TextSecondary)
        }
        return
    }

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
