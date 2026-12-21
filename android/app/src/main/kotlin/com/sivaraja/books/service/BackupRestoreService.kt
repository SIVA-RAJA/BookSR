package com.sivaraja.books.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.sivaraja.books.data.db.DBHelper
import com.sivaraja.books.data.model.Book
import com.sivaraja.books.data.model.ScanResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class BackupRestoreService(private val context: Context) {
    companion object {
        const val BACKUP_PATH = "/storage/emulated/0/MyLibrary/backup.db"
        const val DEFAULT_LIBRARY_FOLDER = "/storage/emulated/0/MyLibrary"
    }

    private val db = DBHelper.getInstance(context)

    suspend fun backup(): String = withContext(Dispatchers.IO) {
        db.backupTo(BACKUP_PATH)
        BACKUP_PATH
    }

    suspend fun restore(libraryFolderPath: String? = null): Int = withContext(Dispatchers.IO) {
        db.restoreFrom(BACKUP_PATH)
        val folder = libraryFolderPath ?: DEFAULT_LIBRARY_FOLDER
        val result = scanLibraryFolder(folder)
        result.added + result.updated
    }

    suspend fun scanLibraryFolder(folderPath: String): ScanResult = withContext(Dispatchers.IO) {
        val dir = File(folderPath)
        if (!dir.exists() || !dir.isDirectory) {
            throw IllegalArgumentException("Folder not found: $folderPath")
        }

        var added = 0
        var updated = 0
        val supported = setOf("pdf", "epub", "txt")

        dir.walkTopDown()
            .onEnter { it.name != ".covers" }
            .filter { it.isFile && it.extension.lowercase() in supported }
            .forEach { file ->
                val fileName = file.name
                val fileType = file.extension.lowercase()
                val existing = db.getBookByFileName(fileName)

                if (existing != null) {
                    var needsUpdate = false
                    var newPath = existing.filePath
                    var newCover = existing.coverImagePath

                    if (existing.filePath != file.absolutePath) {
                        newPath = file.absolutePath
                        needsUpdate = true
                    }

                    if (fileType == "pdf" && (newCover == null || !File(newCover).exists())) {
                        val extracted = extractPdfCover(file.absolutePath, folderPath)
                        if (extracted != null) {
                            newCover = extracted
                            needsUpdate = true
                        }
                    }

                    if (needsUpdate) {
                        db.updateBook(existing.copy(filePath = newPath, coverImagePath = newCover))
                        updated++
                    }
                } else {
                    val title = file.nameWithoutExtension
                        .replace('_', ' ')
                        .replace('-', ' ')
                    val coverPath = if (fileType == "pdf") {
                        extractPdfCover(file.absolutePath, folderPath)
                    } else null

                    val book = Book(
                        fileName = fileName,
                        title = title,
                        author = "Unknown",
                        genre = "Other",
                        filePath = file.absolutePath,
                        fileType = fileType,
                        coverImagePath = coverPath,
                        dateAdded = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    )
                    db.insertBook(book)
                    added++
                }
            }

        ScanResult(added = added, updated = updated)
    }

    suspend fun extractMissingPdfCovers(): Int = withContext(Dispatchers.IO) {
        val books = db.getSortedBooks("Recently Added")
        var extractedCount = 0
        for (book in books) {
            if (!book.fileType.equals("pdf", ignoreCase = true)) continue
            val hasCover = book.coverImagePath != null && File(book.coverImagePath).exists()
            if (hasCover) continue
            val newCover = extractPdfCover(book.filePath)
            if (newCover != null) {
                db.updateBook(book.copy(coverImagePath = newCover))
                extractedCount++
            }
        }
        extractedCount
    }

    fun extractPdfCover(pdfPath: String, outputDir: String? = null): String? {
        return try {
            val file = File(pdfPath)
            if (!file.exists()) return null
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (renderer.pageCount <= 0) return null
                    renderer.openPage(0).use { page ->
                        val targetWidth = 300
                        val targetHeight = (page.height.toFloat() * targetWidth / page.width).toInt().coerceAtLeast(1)
                        val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                        Canvas(bitmap).drawColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                        val coversDir = if (outputDir != null) {
                            File(outputDir, ".covers")
                        } else {
                            File(context.filesDir, "covers")
                        }
                        coversDir.mkdirs()
                        val outFile = File(coversDir, "cover_${System.currentTimeMillis()}.png")
                        FileOutputStream(outFile).use { fos ->
                            bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
                        }
                        bitmap.recycle()
                        outFile.absolutePath
                    }
                }
            }
        } catch (_: Exception) {
            null
        }
    }
}
