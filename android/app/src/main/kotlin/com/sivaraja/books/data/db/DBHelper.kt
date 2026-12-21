package com.sivaraja.books.data.db

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.sivaraja.books.data.model.Book
import com.sivaraja.books.data.model.WrappedStats
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class DBHelper private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    companion object {
        private const val DB_NAME = "ebook_library.db"
        private const val DB_VERSION = 4

        @Volatile
        private var instance: DBHelper? = null

        fun getInstance(context: Context): DBHelper {
            return instance ?: synchronized(this) {
                instance ?: DBHelper(context).also { instance = it }
            }
        }
    }

    private val appContext = context.applicationContext

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE books (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                fileName TEXT NOT NULL UNIQUE,
                title TEXT NOT NULL,
                author TEXT NOT NULL,
                genre TEXT NOT NULL,
                filePath TEXT NOT NULL,
                fileType TEXT NOT NULL,
                coverImagePath TEXT,
                totalPages INTEGER DEFAULT 0,
                currentPage INTEGER DEFAULT 0,
                readingProgress REAL DEFAULT 0.0,
                dateAdded TEXT NOT NULL,
                lastRead TEXT,
                isFavorite INTEGER DEFAULT 0,
                description TEXT,
                tags TEXT,
                isCompleted INTEGER DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE daily_stats (
                date TEXT PRIMARY KEY,
                secondsRead INTEGER DEFAULT 0
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE books ADD COLUMN isCompleted INTEGER DEFAULT 0")
            db.execSQL("UPDATE books SET isCompleted = 1 WHERE readingProgress >= 1")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE books ADD COLUMN fileName TEXT NOT NULL DEFAULT \"\"")
            db.rawQuery("SELECT id, filePath FROM books", null).use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val fp = c.getString(1) ?: ""
                    val fn = if (fp.isNotEmpty()) File(fp).name else ""
                    val cv = ContentValues().apply { put("fileName", fn) }
                    db.update("books", cv, "id = ?", arrayOf(id.toString()))
                }
            }
        }
        if (oldVersion < 4) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS daily_stats (
                    date TEXT PRIMARY KEY,
                    secondsRead INTEGER DEFAULT 0
                )
                """.trimIndent()
            )
        }
    }

    fun getDatabaseFilePath(): String = appContext.getDatabasePath(DB_NAME).absolutePath

    // ─── Stats & Streaks ─────────────────────────────────────────────────────

    fun addReadingTime(seconds: Int) {
        if (seconds <= 0) return
        val db = writableDatabase
        val today = LocalDate.now().toString()
        db.query("daily_stats", arrayOf("secondsRead"), "date = ?", arrayOf(today), null, null, null)
            .use { c ->
                if (!c.moveToFirst()) {
                    val cv = ContentValues().apply {
                        put("date", today)
                        put("secondsRead", seconds)
                    }
                    db.insert("daily_stats", null, cv)
                } else {
                    val cur = c.getInt(0)
                    val cv = ContentValues().apply { put("secondsRead", cur + seconds) }
                    db.update("daily_stats", cv, "date = ?", arrayOf(today))
                }
            }
    }

    fun getDailyStats(): Map<String, Int> {
        val db = readableDatabase
        val result = linkedMapOf<String, Int>()
        db.query("daily_stats", arrayOf("date", "secondsRead"), null, null, null, null, "date ASC")
            .use { c ->
                while (c.moveToNext()) {
                    result[c.getString(0)] = c.getInt(1)
                }
            }
        return result
    }

    fun getCurrentReadingStreak(): Int {
        val db = readableDatabase
        val dates = mutableListOf<String>()
        db.query("daily_stats", arrayOf("date"), null, null, null, null, "date DESC")
            .use { c ->
                while (c.moveToNext()) {
                    dates.add(c.getString(0))
                }
            }
        if (dates.isEmpty()) return 0

        var target = LocalDate.now()
        val first = runCatching { LocalDate.parse(dates.first()) }.getOrNull() ?: return 0
        if (first == target) {
            // includes today
        } else if (first == target.minusDays(1)) {
            target = target.minusDays(1)
        } else {
            return 0
        }

        var streak = 0
        for (dateStr in dates) {
            val d = runCatching { LocalDate.parse(dateStr) }.getOrNull()
            if (d == target) {
                streak++
                target = target.minusDays(1)
            } else {
                break
            }
        }
        return streak
    }

    fun getWrappedStats(year: Int): WrappedStats {
        val db = readableDatabase
        val likeArg = "$year-%"

        var totalSeconds = 0
        db.rawQuery("SELECT SUM(secondsRead) FROM daily_stats WHERE date LIKE ?", arrayOf(likeArg))
            .use { c -> if (c.moveToFirst()) totalSeconds = c.getInt(0) }

        var mostReadAuthor = "None"
        db.rawQuery(
            """
            SELECT author, COUNT(*) as bookCount
            FROM books
            WHERE isCompleted = 1 AND lastRead LIKE ?
            GROUP BY author
            ORDER BY bookCount DESC
            LIMIT 1
            """.trimIndent(),
            arrayOf(likeArg)
        ).use { c ->
            if (c.moveToFirst()) {
                mostReadAuthor = c.getString(0) ?: "None"
            }
        }

        var totalPages = 0
        db.rawQuery(
            "SELECT SUM(totalPages) FROM books WHERE isCompleted = 1 AND lastRead LIKE ?",
            arrayOf(likeArg)
        ).use { c -> if (c.moveToFirst()) totalPages = c.getInt(0) }

        var totalBooksCompleted = 0
        db.rawQuery(
            "SELECT COUNT(*) FROM books WHERE isCompleted = 1 AND lastRead LIKE ?",
            arrayOf(likeArg)
        ).use { c -> if (c.moveToFirst()) totalBooksCompleted = c.getInt(0) }

        val months = listOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"
        )
        var busiestMonth = "None"
        db.rawQuery(
            """
            SELECT SUBSTR(date, 6, 2) as month, SUM(secondsRead) as totalMonthSeconds
            FROM daily_stats
            WHERE date LIKE ?
            GROUP BY month
            ORDER BY totalMonthSeconds DESC
            LIMIT 1
            """.trimIndent(),
            arrayOf(likeArg)
        ).use { c ->
            if (c.moveToFirst()) {
                val m = c.getString(0)?.toIntOrNull()
                if (m != null && m in 1..12) {
                    busiestMonth = months[m - 1]
                }
            }
        }

        return WrappedStats(
            totalSeconds = totalSeconds,
            mostReadAuthor = mostReadAuthor,
            totalPages = totalPages,
            totalBooksCompleted = totalBooksCompleted,
            busiestMonth = busiestMonth
        )
    }

    // ─── CRUD ────────────────────────────────────────────────────────────────

    private fun Book.toContentValues(): ContentValues = ContentValues().apply {
        if (id != null) put("id", id)
        put("fileName", fileName)
        put("title", title)
        put("author", author)
        put("genre", genre)
        put("filePath", filePath)
        put("fileType", fileType)
        put("coverImagePath", coverImagePath)
        put("totalPages", totalPages)
        put("currentPage", currentPage)
        put("readingProgress", readingProgress)
        put("dateAdded", dateAdded)
        put("lastRead", lastRead)
        put("isFavorite", if (isFavorite) 1 else 0)
        put("description", description)
        put("tags", tags)
        put("isCompleted", if (isCompleted) 1 else 0)
    }

    private fun Cursor.toBook(): Book {
        val filePath = getString(getColumnIndexOrThrow("filePath")) ?: ""
        val storedFileName = getString(getColumnIndexOrThrow("fileName"))
        val fileName = if (!storedFileName.isNullOrEmpty()) storedFileName else File(filePath).name
        val progress = getDouble(getColumnIndexOrThrow("readingProgress"))
        val completedFlag = getInt(getColumnIndexOrThrow("isCompleted")) == 1
        return Book(
            id = getLong(getColumnIndexOrThrow("id")),
            fileName = fileName,
            title = getString(getColumnIndexOrThrow("title")) ?: "",
            author = getString(getColumnIndexOrThrow("author")) ?: "Unknown",
            genre = getString(getColumnIndexOrThrow("genre")) ?: "Other",
            filePath = filePath,
            fileType = getString(getColumnIndexOrThrow("fileType")) ?: "pdf",
            coverImagePath = getString(getColumnIndexOrThrow("coverImagePath")),
            totalPages = getInt(getColumnIndexOrThrow("totalPages")),
            currentPage = getInt(getColumnIndexOrThrow("currentPage")),
            readingProgress = progress,
            dateAdded = getString(getColumnIndexOrThrow("dateAdded"))
                ?: LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
            lastRead = getString(getColumnIndexOrThrow("lastRead")),
            isFavorite = getInt(getColumnIndexOrThrow("isFavorite")) == 1,
            description = getString(getColumnIndexOrThrow("description")),
            tags = getString(getColumnIndexOrThrow("tags")),
            isCompleted = completedFlag || progress >= 1.0
        )
    }

    fun insertBook(book: Book): Long {
        return writableDatabase.insertWithOnConflict(
            "books",
            null,
            book.toContentValues(),
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun getSortedBooks(sortOption: String): List<Book> {
        val orderBy = when (sortOption) {
            "Title A-Z" -> "title ASC"
            "Title Z-A" -> "title DESC"
            "Author A-Z" -> "author ASC"
            "Last Read" -> "COALESCE(lastRead, '') DESC, dateAdded DESC"
            else -> "dateAdded DESC"
        }
        val list = mutableListOf<Book>()
        readableDatabase.query("books", null, null, null, null, null, orderBy).use { c ->
            while (c.moveToNext()) list.add(c.toBook())
        }
        return list
    }

    fun getBookById(id: Long): Book? {
        readableDatabase.query("books", null, "id = ?", arrayOf(id.toString()), null, null, null)
            .use { c -> if (c.moveToFirst()) return c.toBook() }
        return null
    }

    fun getBookByFileName(fileName: String): Book? {
        readableDatabase.query("books", null, "fileName = ?", arrayOf(fileName), null, null, null)
            .use { c -> if (c.moveToFirst()) return c.toBook() }
        return null
    }

    fun updateBook(book: Book): Int {
        val id = book.id ?: return 0
        return writableDatabase.update("books", book.toContentValues(), "id = ?", arrayOf(id.toString()))
    }

    fun updateReadingProgress(bookId: Long, currentPage: Int, totalPages: Int) {
        val db = writableDatabase
        val progress = if (totalPages > 0) (currentPage.toDouble() / totalPages).coerceIn(0.0, 1.0) else 0.0
        var isCompleted = 0
        db.query("books", arrayOf("isCompleted"), "id = ?", arrayOf(bookId.toString()), null, null, null)
            .use { c -> if (c.moveToFirst()) isCompleted = c.getInt(0) }
        if (progress >= 1.0) isCompleted = 1

        val cv = ContentValues().apply {
            put("currentPage", currentPage)
            put("totalPages", totalPages)
            put("readingProgress", progress)
            put("lastRead", LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME))
            put("isCompleted", isCompleted)
        }
        db.update("books", cv, "id = ?", arrayOf(bookId.toString()))
    }

    fun toggleFavorite(bookId: Long, isFavorite: Boolean) {
        val cv = ContentValues().apply { put("isFavorite", if (isFavorite) 1 else 0) }
        writableDatabase.update("books", cv, "id = ?", arrayOf(bookId.toString()))
    }

    fun deleteBook(id: Long): Int {
        return writableDatabase.delete("books", "id = ?", arrayOf(id.toString()))
    }

    // ─── Backup & Restore ────────────────────────────────────────────────────

    @Synchronized
    fun backupTo(destinationPath: String) {
        close()
        val src = File(getDatabaseFilePath())
        if (!src.exists()) throw IllegalStateException("Internal database not found at ${src.absolutePath}")
        val dest = File(destinationPath)
        dest.parentFile?.mkdirs()
        src.copyTo(dest, overwrite = true)
    }

    @Synchronized
    fun restoreFrom(sourcePath: String) {
        val src = File(sourcePath)
        if (!src.exists()) throw IllegalStateException("Backup file not found at $sourcePath")
        close()
        val dest = File(getDatabaseFilePath())
        dest.parentFile?.mkdirs()
        src.copyTo(dest, overwrite = true)
    }
}
