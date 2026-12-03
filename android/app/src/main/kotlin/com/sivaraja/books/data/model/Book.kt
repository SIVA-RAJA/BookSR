package com.sivaraja.books.data.model

import java.io.File

data class Book(
    val id: Long? = null,
    val fileName: String,
    val title: String,
    val author: String,
    val genre: String,
    val filePath: String,
    val fileType: String,
    val coverImagePath: String? = null,
    val totalPages: Int = 0,
    val currentPage: Int = 0,
    val readingProgress: Double = 0.0,
    val dateAdded: String,
    val lastRead: String? = null,
    val isFavorite: Boolean = false,
    val description: String? = null,
    val tags: String? = null,
    val isCompleted: Boolean = false
) {
    companion object {
        fun basename(path: String): String = File(path).name
    }
}

data class WrappedStats(
    val totalSeconds: Int = 0,
    val mostReadAuthor: String = "None",
    val totalPages: Int = 0,
    val totalBooksCompleted: Int = 0,
    val busiestMonth: String = "None"
)

data class ScanResult(
    val added: Int,
    val updated: Int
)
