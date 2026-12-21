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
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.*
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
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

    fun safeNavigate(route: String) {
        val current = navController.currentBackStackEntry
        if (current?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true) {
            navController.navigate(route) {
                launchSingleTop = true
            }
        }
    }

    fun safePopBack(entry: NavBackStackEntry, refresh: Boolean = false) {
        if (entry.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
            navController.currentBackStackEntry?.id == entry.id &&
            navController.previousBackStackEntry != null
        ) {
            if (refresh) refreshSignal++
            navController.popBackStack()
        }
    }

    fun openReader(book: Book) {
        val id = book.id ?: return
        when (book.fileType.lowercase()) {
            "epub" -> safeNavigate("reader_epub/$id")
            "txt" -> safeNavigate("reader_txt/$id")
            else -> safeNavigate("reader_pdf/$id")
        }
    }

    NavHost(
        navController = navController,
        startDestination = "quote",
        enterTransition = { fadeIn(animationSpec = tween(180)) },
        exitTransition = { fadeOut(animationSpec = tween(150)) },
        popEnterTransition = { fadeIn(animationSpec = tween(180)) },
        popExitTransition = { fadeOut(animationSpec = tween(150)) }
    ) {
        composable("quote") { entry ->
            QuoteScreen(
                onContinue = {
                    if (entry.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                        navController.currentBackStackEntry?.id == entry.id
                    ) {
                        navController.navigate("home") {
                            popUpTo("quote") { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                }
            )
        }

        composable("home") {
            HomeScreen(
                refreshSignal = refreshSignal,
                onOpenBookDetail = { id -> safeNavigate("detail/$id") },
                onOpenAddBook = { safeNavigate("add") },
                onOpenEditBook = { id -> safeNavigate("edit/$id") },
                onOpenReader = ::openReader,
                onOpenWrapped = { year -> safeNavigate("wrapped/$year") }
            )
        }

        composable(
            route = "detail/{bookId}",
            arguments = listOf(navArgument("bookId") { type = NavType.LongType })
        ) { entry ->
            val id = entry.arguments?.getLong("bookId") ?: return@composable
            BookDetailScreen(
                bookId = id,
                onBack = { safePopBack(entry, refresh = true) },
                onEdit = { editId -> safeNavigate("edit/$editId") },
                onRead = ::openReader
            )
        }

        composable("add") { entry ->
            AddBookScreen(
                onBack = { safePopBack(entry) },
                onSaved = { safePopBack(entry, refresh = true) }
            )
        }

        composable(
            route = "edit/{bookId}",
            arguments = listOf(navArgument("bookId") { type = NavType.LongType })
        ) { entry ->
            val id = entry.arguments?.getLong("bookId") ?: return@composable
            EditBookScreen(
                bookId = id,
                onBack = { safePopBack(entry) },
                onSaved = { safePopBack(entry, refresh = true) }
            )
        }

        composable(
            route = "wrapped/{year}",
            arguments = listOf(navArgument("year") { type = NavType.IntType })
        ) { entry ->
            val year = entry.arguments?.getInt("year") ?: 2026
            WrappedScreen(year = year, onBack = { safePopBack(entry) })
        }

        composable(
            route = "reader_pdf/{bookId}",
            arguments = listOf(navArgument("bookId") { type = NavType.LongType })
        ) { entry ->
            val id = entry.arguments?.getLong("bookId") ?: return@composable
            PdfReaderScreen(
                bookId = id,
                onBack = { safePopBack(entry, refresh = true) }
            )
        }

        composable(
            route = "reader_epub/{bookId}",
            arguments = listOf(navArgument("bookId") { type = NavType.LongType })
        ) { entry ->
            val id = entry.arguments?.getLong("bookId") ?: return@composable
            EpubReaderScreen(
                bookId = id,
                onBack = { safePopBack(entry, refresh = true) }
            )
        }

        composable(
            route = "reader_txt/{bookId}",
            arguments = listOf(navArgument("bookId") { type = NavType.LongType })
        ) { entry ->
            val id = entry.arguments?.getLong("bookId") ?: return@composable
            TextReaderScreen(
                bookId = id,
                onBack = { safePopBack(entry, refresh = true) }
            )
        }
    }
}
