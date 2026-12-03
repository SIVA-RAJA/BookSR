package com.sivaraja.books

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.sivaraja.books.data.model.Book
import com.sivaraja.books.ui.screens.*
import com.sivaraja.books.ui.theme.BookSRTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureImmersiveSystemBars()
        requestStoragePermissions()

        setContent {
            BookSRTheme {
                BookSRNavHost()
            }
        }
    }

    private fun configureImmersiveSystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.navigationBars())
    }

    private fun requestStoragePermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                runCatching {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                    startActivity(intent)
                }
            }
        } else {
            val perm = Manifest.permission.READ_EXTERNAL_STORAGE
            if (ContextCompat.checkSelfPermission(this, perm) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(perm), 1001)
            }
        }
    }
}

@Composable
private fun BookSRNavHost() {
    val navController = rememberNavController()
    var refreshSignal by remember { mutableIntStateOf(0) }

    fun openReader(book: Book) {
        val id = book.id ?: return
        when (book.fileType.lowercase()) {
            "epub" -> navController.navigate("reader_epub/$id")
            "txt" -> navController.navigate("reader_txt/$id")
            else -> navController.navigate("reader_pdf/$id")
        }
    }

    NavHost(navController = navController, startDestination = "quote") {
        composable("quote") {
            QuoteScreen(
                onContinue = {
                    navController.navigate("home") {
                        popUpTo("quote") { inclusive = true }
                    }
                }
            )
        }

        composable("home") {
            HomeScreen(
                refreshSignal = refreshSignal,
                onOpenBookDetail = { id -> navController.navigate("detail/$id") },
                onOpenAddBook = { navController.navigate("add") },
                onOpenEditBook = { id -> navController.navigate("edit/$id") },
                onOpenReader = ::openReader,
                onOpenWrapped = { year -> navController.navigate("wrapped/$year") }
            )
        }

        composable(
            route = "detail/{bookId}",
            arguments = listOf(navArgument("bookId") { type = NavType.LongType })
        ) { entry ->
            val id = entry.arguments?.getLong("bookId") ?: return@composable
            BookDetailScreen(
                bookId = id,
                onBack = {
                    refreshSignal++
                    navController.popBackStack()
                },
                onEdit = { editId -> navController.navigate("edit/$editId") },
                onRead = ::openReader
            )
        }

        composable("add") {
            AddBookScreen(
                onBack = { navController.popBackStack() },
                onSaved = {
                    refreshSignal++
                    navController.popBackStack()
                }
            )
        }

        composable(
            route = "edit/{bookId}",
            arguments = listOf(navArgument("bookId") { type = NavType.LongType })
        ) { entry ->
            val id = entry.arguments?.getLong("bookId") ?: return@composable
            EditBookScreen(
                bookId = id,
                onBack = { navController.popBackStack() },
                onSaved = {
                    refreshSignal++
                    navController.popBackStack()
                }
            )
        }

        composable(
            route = "wrapped/{year}",
            arguments = listOf(navArgument("year") { type = NavType.IntType })
        ) { entry ->
            val year = entry.arguments?.getInt("year") ?: 2026
            WrappedScreen(year = year, onBack = { navController.popBackStack() })
        }

        composable(
            route = "reader_pdf/{bookId}",
            arguments = listOf(navArgument("bookId") { type = NavType.LongType })
        ) { entry ->
            val id = entry.arguments?.getLong("bookId") ?: return@composable
            PdfReaderScreen(
                bookId = id,
                onBack = {
                    refreshSignal++
                    navController.popBackStack()
                }
            )
        }

        composable(
            route = "reader_epub/{bookId}",
            arguments = listOf(navArgument("bookId") { type = NavType.LongType })
        ) { entry ->
            val id = entry.arguments?.getLong("bookId") ?: return@composable
            EpubReaderScreen(
                bookId = id,
                onBack = {
                    refreshSignal++
                    navController.popBackStack()
                }
            )
        }

        composable(
            route = "reader_txt/{bookId}",
            arguments = listOf(navArgument("bookId") { type = NavType.LongType })
        ) { entry ->
            val id = entry.arguments?.getLong("bookId") ?: return@composable
            TextReaderScreen(
                bookId = id,
                onBack = {
                    refreshSignal++
                    navController.popBackStack()
                }
            )
        }
    }
}
