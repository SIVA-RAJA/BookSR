package com.sivaraja.books.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sivaraja.books.data.db.DBHelper
import com.sivaraja.books.data.model.Book
import com.sivaraja.books.service.BackupRestoreService
import com.sivaraja.books.ui.theme.AppColors
import com.sivaraja.books.ui.theme.AppConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditBookScreen(
    bookId: Long,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember { DBHelper.getInstance(context) }
    val backupService = remember { BackupRestoreService(context) }

    var original by remember { mutableStateOf<Book?>(null) }
    var title by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    var selectedGenres by remember { mutableStateOf<Set<String>>(emptySet()) }
    var availableGenres by remember {
        mutableStateOf(AppConstants.getGenres(context, includeAll = false))
    }
    var showAddGenreDialog by remember { mutableStateOf(false) }
    var newGenreInput by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var coverPath by remember { mutableStateOf<String?>(null) }
    var isCompleted by remember { mutableStateOf(false) }
    var isExtracting by remember { mutableStateOf(false) }

    LaunchedEffect(bookId) {
        val loaded = withContext(Dispatchers.IO) { db.getBookById(bookId) }
        if (loaded != null) {
            original = loaded
            title = loaded.title
            author = loaded.author
            val parsedGenres = loaded.genre.split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.equals("Other", ignoreCase = true) }
                .toSet()
            selectedGenres = parsedGenres
            availableGenres = AppConstants.getGenres(
                context = context,
                includeAll = false,
                extraGenres = parsedGenres
            )
            description = loaded.description ?: ""
            tags = loaded.tags ?: ""
            coverPath = loaded.coverImagePath
            isCompleted = loaded.isCompleted
        }
    }

    val coverPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val dir = File(context.filesDir, "covers").apply { mkdirs() }
            val outFile = File(dir, "cover_${System.currentTimeMillis()}.png")
            withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output -> input.copyTo(output) }
                }
            }
            coverPath = outFile.absolutePath
        }
    }

    val b = original
    if (b == null) {
        Box(Modifier.fillMaxSize().background(AppColors.Bg), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AppColors.TextPrimary)
        }
        return
    }

    val coverBitmap = remember(coverPath) {
        coverPath?.let { p ->
            val f = File(p)
            if (f.exists()) BitmapFactory.decodeFile(p)?.asImageBitmap() else null
        }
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
                title = { Text("Edit Book", color = AppColors.TextPrimary, fontWeight = FontWeight.Bold) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (coverBitmap != null) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = coverBitmap,
                        contentDescription = "Book Cover",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 110.dp, height = 155.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, AppColors.BorderBright, RoundedCornerShape(12.dp))
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { coverPicker.launch(arrayOf("image/*")) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Image, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Change Cover")
                }
                if (b.fileType.equals("pdf", ignoreCase = true)) {
                    OutlinedButton(
                        enabled = !isExtracting,
                        onClick = {
                            isExtracting = true
                            scope.launch {
                                val extracted = withContext(Dispatchers.IO) {
                                    backupService.extractPdfCover(b.filePath)
                                }
                                isExtracting = false
                                if (extracted != null) {
                                    coverPath = extracted
                                    Toast.makeText(context, "Cover extracted from PDF page 1!", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "Could not extract PDF cover", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isExtracting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, null)
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("Auto Cover")
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = author,
                onValueChange = { author = it },
                label = { Text("Author") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "Genres (select one or more)",
                color = AppColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                availableGenres.forEach { g ->
                    val selected = g in selectedGenres
                    FilterChip(
                        selected = selected,
                        onClick = {
                            selectedGenres = if (selected) {
                                if (selectedGenres.size > 1) selectedGenres - g else selectedGenres
                            } else {
                                selectedGenres + g
                            }
                        },
                        label = { Text(g, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AppColors.Primary,
                            selectedLabelColor = AppColors.TextPrimary,
                            containerColor = AppColors.Surface2,
                            labelColor = AppColors.TextSecondary
                        )
                    )
                }
                FilterChip(
                    selected = false,
                    onClick = {
                        newGenreInput = ""
                        showAddGenreDialog = true
                    },
                    label = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = "Add genre",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Add", fontSize = 12.sp)
                        }
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = AppColors.Surface3,
                        labelColor = AppColors.TextPrimary
                    )
                )
            }

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = tags,
                onValueChange = { tags = it },
                label = { Text("Tags") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Mark as Completed", color = AppColors.TextPrimary)
                Switch(checked = isCompleted, onCheckedChange = { isCompleted = it })
            }

            Button(
                onClick = {
                    scope.launch {
                        val genreString = selectedGenres.joinToString(", ")
                        withContext(Dispatchers.IO) {
                            db.updateBook(
                                b.copy(
                                    title = title.trim().ifEmpty { b.title },
                                    author = author.trim().ifEmpty { "Unknown" },
                                    genre = genreString,
                                    description = description.trim().ifEmpty { null },
                                    tags = tags.trim().ifEmpty { null },
                                    coverImagePath = coverPath,
                                    isCompleted = isCompleted,
                                    readingProgress = if (isCompleted) 1.0 else b.readingProgress
                                )
                            )
                        }
                        onSaved()
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppColors.Primary,
                    contentColor = AppColors.TextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text("Save Changes", fontWeight = FontWeight.SemiBold)
            }
        }
    }

    if (showAddGenreDialog) {
        AlertDialog(
            onDismissRequest = { showAddGenreDialog = false },
            containerColor = AppColors.Surface2,
            title = { Text("Add Genre", color = AppColors.TextPrimary) },
            text = {
                OutlinedTextField(
                    value = newGenreInput,
                    onValueChange = { newGenreInput = it },
                    label = { Text("Genre name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val added = AppConstants.addCustomGenre(context, newGenreInput)
                        if (added != null) {
                            availableGenres = AppConstants.getGenres(
                                context = context,
                                includeAll = false,
                                extraGenres = selectedGenres + added
                            )
                            selectedGenres = selectedGenres + added
                        }
                        showAddGenreDialog = false
                    }
                ) {
                    Text("Add", color = AppColors.TextPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddGenreDialog = false }) {
                    Text("Cancel", color = AppColors.TextSecondary)
                }
            }
        )
    }
}
