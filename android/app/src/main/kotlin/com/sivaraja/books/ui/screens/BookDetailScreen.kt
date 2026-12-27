package com.sivaraja.books.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import com.sivaraja.books.data.db.DBHelper
import com.sivaraja.books.data.model.Book
import com.sivaraja.books.ui.components.BookCoverImage
import com.sivaraja.books.ui.theme.AppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookDetailScreen(
    bookId: Long,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onRead: (Book) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember { DBHelper.getInstance(context) }

    var book by remember { mutableStateOf<Book?>(null) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    LaunchedEffect(bookId) {
        book = withContext(Dispatchers.IO) { db.getBookById(bookId) }
    }

    val b = book
    if (b == null) {
        Box(Modifier.fillMaxSize().background(AppColors.Bg), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AppColors.TextPrimary)
        }
        return
    }

    Scaffold(
        containerColor = AppColors.Bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = AppColors.Bg),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = AppColors.TextPrimary)
                    }
                },
                title = {},
                actions = {
                    IconButton(onClick = {
                        scope.launch(Dispatchers.IO) {
                            db.toggleFavorite(b.id!!, !b.isFavorite)
                            book = db.getBookById(b.id)
                        }
                    }) {
                        Icon(
                            if (b.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            null,
                            tint = if (b.isFavorite) AppColors.Red else AppColors.TextSecondary
                        )
                    }
                    IconButton(onClick = { b.id?.let(onEdit) }) {
                        Icon(Icons.Rounded.Edit, null, tint = AppColors.TextSecondary)
                    }
                    IconButton(onClick = { showDeleteDialog = true }) {
                        Icon(Icons.Rounded.DeleteOutline, null, tint = AppColors.Red)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BookCoverImage(
                book = b,
                modifier = Modifier
                    .size(width = 170.dp, height = 240.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, AppColors.BorderBright, RoundedCornerShape(16.dp))
            )

            Spacer(Modifier.height(20.dp))

            Text(
                text = b.title,
                color = AppColors.TextPrimary,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = b.author,
                color = AppColors.TextSecondary,
                fontSize = 14.sp
            )

            Spacer(Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (b.genre.isNotBlank()) {
                    AssistChip(
                        onClick = {},
                        label = { Text(b.genre, color = AppColors.TextPrimary, fontSize = 12.sp) },
                        colors = AssistChipDefaults.assistChipColors(containerColor = AppColors.Surface2)
                    )
                }
                AssistChip(
                    onClick = {},
                    label = { Text(b.fileType.uppercase(), color = AppColors.TextSecondary, fontSize = 12.sp) },
                    colors = AssistChipDefaults.assistChipColors(containerColor = AppColors.Surface2)
                )
            }

            Spacer(Modifier.height(20.dp))

            // Progress card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(AppColors.Surface2)
                    .border(1.dp, AppColors.Border, RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (b.isCompleted) "Completed" else "Reading Progress",
                        color = AppColors.TextSecondary,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "${(b.readingProgress * 100).toInt()}%",
                        color = AppColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { b.readingProgress.toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = if (b.isCompleted) AppColors.Green else AppColors.TextPrimary,
                    trackColor = AppColors.Surface3
                )
                if (b.totalPages > 0) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Page ${b.currentPage} of ${b.totalPages}",
                        color = AppColors.TextMuted,
                        fontSize = 11.sp
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            Button(
                onClick = { onRead(b) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppColors.Primary,
                    contentColor = AppColors.TextPrimary
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Icon(Icons.Rounded.MenuBook, null)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (b.readingProgress > 0.0 && !b.isCompleted) "Continue Reading" else "Read Now",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (!b.description.isNullOrBlank()) {
                Spacer(Modifier.height(20.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(AppColors.Surface2)
                        .padding(16.dp)
                ) {
                    Text("Description", color = AppColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text(b.description, color = AppColors.TextPrimary, fontSize = 13.sp, lineHeight = 20.sp)
                }
            }

            if (!b.tags.isNullOrBlank()) {
                Spacer(Modifier.height(14.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(AppColors.Surface2)
                        .padding(16.dp)
                ) {
                    Text("Tags", color = AppColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text(b.tags, color = AppColors.TextMuted, fontSize = 12.sp)
                }
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = AppColors.Surface2,
            title = { Text("Delete Book", color = AppColors.TextPrimary) },
            text = { Text("Remove \"${b.title}\" from your library?", color = AppColors.TextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    scope.launch(Dispatchers.IO) {
                        b.id?.let { db.deleteBook(it) }
                        withContext(Dispatchers.Main) { onBack() }
                    }
                }) { Text("Delete", color = AppColors.Red) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel", color = AppColors.TextSecondary)
                }
            }
        )
    }
}
