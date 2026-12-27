package com.sivaraja.books.ui.components

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sivaraja.books.data.model.Book
import com.sivaraja.books.ui.theme.AppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

private object CoverImageCache {
    private val cache = LruCache<String, ImageBitmap>(64)

    fun get(path: String): ImageBitmap? = cache.get(path)

    fun put(path: String, bmp: ImageBitmap) {
        cache.put(path, bmp)
    }
}

private val coverGradients = listOf(
    listOf(Color(0xFF1F242D), Color(0xFF101318)),
    listOf(Color(0xFF261E24), Color(0xFF141013)),
    listOf(Color(0xFF1E2623), Color(0xFF0F1412)),
    listOf(Color(0xFF24221D), Color(0xFF141310)),
    listOf(Color(0xFF1E222A), Color(0xFF101217))
)

@Composable
fun BookCoverImage(
    book: Book,
    modifier: Modifier = Modifier
) {
    val path = book.coverImagePath
    val bitmap by produceState<ImageBitmap?>(
        initialValue = if (path != null) CoverImageCache.get(path) else null,
        key1 = path
    ) {
        if (path == null) {
            value = null
            return@produceState
        }
        val cached = CoverImageCache.get(path)
        if (cached != null) {
            value = cached
            return@produceState
        }
        val decoded = withContext(Dispatchers.IO) {
            runCatching {
                val f = File(path)
                if (f.exists()) BitmapFactory.decodeFile(path)?.asImageBitmap() else null
            }.getOrNull()
        }
        if (decoded != null) {
            CoverImageCache.put(path, decoded)
        }
        value = decoded
    }
    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = book.title,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        val grad = coverGradients[abs(book.title.hashCode()) % coverGradients.size]
        Box(
            modifier = modifier.background(Brush.linearGradient(grad)),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MenuBook,
                    contentDescription = null,
                    tint = AppColors.TextSecondary.copy(alpha = 0.6f),
                    modifier = Modifier.size(32.dp)
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = book.title,
                    color = AppColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookGridCard(
    book: Book,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggleFavorite: () -> Unit,
    onReread: (() -> Unit)? = null
) {
    var showMenu by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AppColors.Surface2)
            .border(1.dp, AppColors.Border, RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = { showMenu = true }
            )
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            ) {
                BookCoverImage(book = book, modifier = Modifier.fillMaxSize())

                // File type badge
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.7f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = book.fileType.uppercase(),
                        color = AppColors.TextPrimary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Favorite button
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                ) {
                    Icon(
                        imageVector = if (book.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (book.isFavorite) AppColors.Red else AppColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                if (book.isCompleted) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.78f))
                            .border(1.dp, AppColors.Green.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "COMPLETED",
                            color = AppColors.Green,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = book.title,
                    color = AppColors.TextPrimary,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = book.author,
                    color = AppColors.TextMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                ) {
                    if (book.readingProgress > 0.0) {
                        LinearProgressIndicator(
                            progress = { book.readingProgress.toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(2.dp)),
                            color = if (book.isCompleted) AppColors.Green else AppColors.TextSecondary,
                            trackColor = AppColors.Surface3
                        )
                    }
                }
            }
        }

        DropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false },
            containerColor = AppColors.Surface2
        ) {
            DropdownMenuItem(
                text = { Text("Edit", color = AppColors.TextPrimary) },
                leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = AppColors.TextSecondary) },
                onClick = { showMenu = false; onEdit() }
            )
            DropdownMenuItem(
                text = { Text(if (book.isFavorite) "Unfavorite" else "Favorite", color = AppColors.TextPrimary) },
                leadingIcon = { Icon(Icons.Rounded.Favorite, null, tint = AppColors.Red) },
                onClick = { showMenu = false; onToggleFavorite() }
            )
            if (onReread != null) {
                DropdownMenuItem(
                    text = { Text("Re-read", color = AppColors.TextPrimary) },
                    leadingIcon = { Icon(Icons.Rounded.Replay, null, tint = AppColors.Green) },
                    onClick = { showMenu = false; onReread() }
                )
            }
            DropdownMenuItem(
                text = { Text("Delete", color = AppColors.Red) },
                leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = AppColors.Red) },
                onClick = { showMenu = false; onDelete() }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookListTile(
    book: Book,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(AppColors.Surface2)
            .border(1.dp, AppColors.Border, RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = { showMenu = true }
            )
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BookCoverImage(
            book = book,
            modifier = Modifier
                .size(width = 54.dp, height = 76.dp)
                .clip(RoundedCornerShape(8.dp))
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = book.title,
                color = AppColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${book.author} • ${book.genre}",
                color = AppColors.TextMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (book.readingProgress > 0.0) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LinearProgressIndicator(
                        progress = { book.readingProgress.toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier
                            .weight(1f)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = if (book.isCompleted) AppColors.Green else AppColors.TextSecondary,
                        trackColor = AppColors.Surface3
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (book.isCompleted) "Completed" else "${(book.readingProgress * 100).toInt()}%",
                        color = if (book.isCompleted) AppColors.Green else AppColors.TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = if (book.isCompleted) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }
        IconButton(onClick = onToggleFavorite) {
            Icon(
                imageVector = if (book.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = "Favorite",
                tint = if (book.isFavorite) AppColors.Red else AppColors.TextMuted,
                modifier = Modifier.size(18.dp)
            )
        }
        DropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false },
            containerColor = AppColors.Surface2
        ) {
            DropdownMenuItem(
                text = { Text("Edit", color = AppColors.TextPrimary) },
                onClick = { showMenu = false; onEdit() }
            )
            DropdownMenuItem(
                text = { Text("Delete", color = AppColors.Red) },
                onClick = { showMenu = false; onDelete() }
            )
        }
    }
}
