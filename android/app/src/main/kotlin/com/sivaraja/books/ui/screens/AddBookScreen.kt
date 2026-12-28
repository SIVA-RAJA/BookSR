package com.sivaraja.books.ui.screens

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddBookScreen(
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember { DBHelper.getInstance(context) }
    val backupService = remember { BackupRestoreService(context) }

    var filePath by remember { mutableStateOf<String?>(null) }
    var fileName by remember { mutableStateOf<String?>(null) }
    var fileType by remember { mutableStateOf("pdf") }
    var coverPath by remember { mutableStateOf<String?>(null) }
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
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val bookPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val copied = withContext(Dispatchers.IO) { copyUriToAppBooks(context, uri) }
            if (copied != null) {
                filePath = copied.absolutePath
                fileName = copied.name
                fileType = copied.extension.lowercase().ifEmpty { "pdf" }
                if (title.isBlank()) {
                    title = copied.nameWithoutExtension.replace('_', ' ').replace('-', ' ')
                }
                if (fileType == "pdf" && coverPath == null) {
                    coverPath = withContext(Dispatchers.IO) {
                        backupService.extractPdfCover(copied.absolutePath)
                    }
                }
            }
        }
    }

    val coverPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val copied = withContext(Dispatchers.IO) { copyUriToAppCovers(context, uri) }
            if (copied != null) coverPath = copied.absolutePath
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
                title = { Text("Add Book", color = AppColors.TextPrimary, fontWeight = FontWeight.Bold) }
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
            OutlinedButton(
                onClick = {
                    bookPicker.launch(arrayOf("application/pdf", "application/epub+zip", "text/plain"))
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.AttachFile, null)
                Spacer(Modifier.width(8.dp))
                Text(fileName ?: "Select PDF, EPUB, or TXT file")
            }

            OutlinedButton(
                onClick = { coverPicker.launch(arrayOf("image/*")) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Image, null)
                Spacer(Modifier.width(8.dp))
                Text(if (coverPath != null) "Cover Selected (Auto-extracted / Picked)" else "Pick Custom Cover (Optional)")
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
                label = { Text("Tags (comma separated)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (errorMsg != null) {
                Text(errorMsg!!, color = AppColors.Red, fontSize = 12.sp)
            }

            Button(
                onClick = {
                    val fp = filePath
                    val fn = fileName
                    if (fp == null || fn == null) {
                        errorMsg = "Please select a book file first."
                        return@Button
                    }
                    isSaving = true
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            val book = Book(
                                fileName = fn,
                                title = title.trim().ifEmpty { fn },
                                author = author.trim().ifEmpty { "Unknown" },
                                genre = selectedGenres.joinToString(", "),
                                filePath = fp,
                                fileType = fileType,
                                coverImagePath = coverPath,
                                dateAdded = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                                description = description.trim().ifEmpty { null },
                                tags = tags.trim().ifEmpty { null }
                            )
                            db.insertBook(book)
                        }
                        isSaving = false
                        onSaved()
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppColors.Primary,
                    contentColor = AppColors.TextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                if (isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = AppColors.TextPrimary)
                } else {
                    Text("Save Book", fontWeight = FontWeight.SemiBold)
                }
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

private fun getDisplayName(context: Context, uri: Uri): String {
    context.contentResolver.query(uri, null, null, null, null)?.use { c ->
        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0 && c.moveToFirst()) return c.getString(idx)
    }
    return "book_${System.currentTimeMillis()}.pdf"
}

private fun copyUriToAppBooks(context: Context, uri: Uri): File? {
    return try {
        val name = getDisplayName(context, uri)
        val dir = File(context.filesDir, "books").apply { mkdirs() }
        val outFile = File(dir, name)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { output -> input.copyTo(output) }
        }
        outFile
    } catch (_: Exception) {
        null
    }
}

private fun copyUriToAppCovers(context: Context, uri: Uri): File? {
    return try {
        val name = "cover_${System.currentTimeMillis()}.png"
        val dir = File(context.filesDir, "covers").apply { mkdirs() }
        val outFile = File(dir, name)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { output -> input.copyTo(output) }
        }
        outFile
    } catch (_: Exception) {
        null
    }
}
