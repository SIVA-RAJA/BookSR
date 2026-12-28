package com.sivaraja.books.ui.screens

import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sivaraja.books.R
import com.sivaraja.books.data.db.DBHelper
import com.sivaraja.books.data.model.Book
import com.sivaraja.books.service.BackgroundScanService
import com.sivaraja.books.service.BackupRestoreService
import com.sivaraja.books.ui.components.*
import com.sivaraja.books.ui.theme.AppColors
import com.sivaraja.books.ui.theme.AppConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    refreshSignal: Int,
    onOpenBookDetail: (Long) -> Unit,
    onOpenAddBook: () -> Unit,
    onOpenEditBook: (Long) -> Unit,
    onOpenReader: (Book) -> Unit,
    onOpenWrapped: (Int) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember { DBHelper.getInstance(context) }
    val backupService = remember { BackupRestoreService(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    var currentNavIndex by remember { mutableIntStateOf(0) }
    var allBooks by remember { mutableStateOf<List<Book>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedGenre by remember { mutableStateOf("All") }
    var selectedSort by remember { mutableStateOf("Last Read") }
    var isGridView by remember { mutableStateOf(true) }
    var showSortSheet by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var libraryFolderPath by remember { mutableStateOf(BackgroundScanService.getSavedFolderPath(context)) }

    var dailyStats by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var currentStreak by remember { mutableIntStateOf(0) }
    var bookToDelete by remember { mutableStateOf<Book?>(null) }

    val libraryGridState = rememberLazyGridState()
    val favoritesGridState = rememberLazyGridState()
    val statsListState = rememberLazyListState()

    fun loadBooks() {
        scope.launch {
            if (allBooks.isEmpty()) isLoading = true
            val loaded = withContext(Dispatchers.IO) { db.getSortedBooks(selectedSort) }
            val stats = withContext(Dispatchers.IO) { db.getDailyStats() }
            val streak = withContext(Dispatchers.IO) { db.getCurrentReadingStreak() }
            allBooks = loaded
            dailyStats = stats
            currentStreak = streak
            isLoading = false
        }
    }

    LaunchedEffect(refreshSignal, selectedSort) {
        loadBooks()
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val resolvedPath = resolveTreeUriToPath(uri)
        if (resolvedPath == null) {
            scope.launch { snackbarHostState.showSnackbar("Could not resolve folder path on storage.") }
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            isLoading = true
            try {
                libraryFolderPath = resolvedPath
                BackgroundScanService.saveFolderPath(context, resolvedPath)
                BackgroundScanService.scheduleWeeklyScan(context, resolvedPath)
                val res = backupService.scanLibraryFolder(resolvedPath)
                loadBooks()
                snackbarHostState.showSnackbar(
                    "Scan complete: ${res.added} added, ${res.updated} updated. Weekly auto-scan scheduled."
                )
            } catch (e: Exception) {
                isLoading = false
                snackbarHostState.showSnackbar("Error scanning folder: ${e.message}")
            }
        }
    }

    val filteredBooks = remember(allBooks, searchQuery, selectedGenre) {
        allBooks.filter { book ->
            val bookGenres = book.genre.split(",").map { it.trim() }
            (searchQuery.isNotBlank() || !book.isCompleted) &&
                (selectedGenre == "All" || bookGenres.any { it.equals(selectedGenre, ignoreCase = true) }) &&
                (searchQuery.isBlank() ||
                    book.title.contains(searchQuery, ignoreCase = true) ||
                    book.author.contains(searchQuery, ignoreCase = true) ||
                    (book.tags?.contains(searchQuery, ignoreCase = true) == true))
        }
    }

    val currentlyReading = remember(allBooks) {
        allBooks.filter { it.readingProgress > 0.0 && !it.isCompleted }
    }
    val completedBooks = remember(allBooks) {
        allBooks.filter { it.isCompleted }
    }
    val favoriteBooks = remember(allBooks) {
        allBooks.filter { it.isFavorite }
    }

    Scaffold(
        containerColor = AppColors.Bg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AppColors.Bg,
                    titleContentColor = AppColors.TextPrimary
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.booksr_logo),
                            contentDescription = "BookSR",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "BookSR",
                            color = AppColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp
                        )
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(
                                Icons.Rounded.MoreVert,
                                contentDescription = "Library options",
                                tint = AppColors.TextSecondary
                            )
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                            containerColor = AppColors.Surface2
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text("Add Single Book", color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                        Text("Manually add a specific file", color = AppColors.TextMuted, fontSize = 11.sp)
                                    }
                                },
                                leadingIcon = { Icon(Icons.Rounded.AddBox, null, tint = AppColors.TextPrimary) },
                                onClick = { showMenu = false; onOpenAddBook() }
                            )
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text("Add Library Folder", color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                        Text(
                                            libraryFolderPath?.substringAfterLast('/') ?: "Pick a folder to scan",
                                            color = AppColors.TextMuted,
                                            fontSize = 11.sp
                                        )
                                    }
                                },
                                leadingIcon = { Icon(Icons.Rounded.FolderOpen, null, tint = AppColors.TextPrimary) },
                                onClick = { showMenu = false; folderPickerLauncher.launch(null) }
                            )
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text("Extract PDF Covers", color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                        Text("Auto-extract page 1 for PDFs missing covers", color = AppColors.TextMuted, fontSize = 11.sp)
                                    }
                                },
                                leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null, tint = AppColors.TextPrimary) },
                                onClick = {
                                    showMenu = false
                                    scope.launch {
                                        isLoading = true
                                        try {
                                            val count = backupService.extractMissingPdfCovers()
                                            loadBooks()
                                            snackbarHostState.showSnackbar("Extracted $count PDF cover${if (count == 1) "" else "s"}.")
                                        } catch (e: Exception) {
                                            isLoading = false
                                            snackbarHostState.showSnackbar("Cover extraction failed: ${e.message}")
                                        }
                                    }
                                }
                            )
                            HorizontalDivider(color = AppColors.Border)
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text("Backup", color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                        Text("Save metadata to backup.db", color = AppColors.TextMuted, fontSize = 11.sp)
                                    }
                                },
                                leadingIcon = { Icon(Icons.Rounded.CloudUpload, null, tint = AppColors.Green) },
                                onClick = {
                                    showMenu = false
                                    scope.launch {
                                        try {
                                            val dest = backupService.backup()
                                            snackbarHostState.showSnackbar("Backed up to $dest")
                                        } catch (e: Exception) {
                                            snackbarHostState.showSnackbar("Backup failed: ${e.message}")
                                        }
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text("Restore", color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                        Text("Reload from backup.db", color = AppColors.TextMuted, fontSize = 11.sp)
                                    }
                                },
                                leadingIcon = { Icon(Icons.Rounded.CloudDownload, null, tint = AppColors.Orange) },
                                onClick = {
                                    showMenu = false
                                    scope.launch {
                                        isLoading = true
                                        try {
                                            val count = backupService.restore(libraryFolderPath)
                                            loadBooks()
                                            snackbarHostState.showSnackbar("Restored! $count books synced.")
                                        } catch (e: Exception) {
                                            isLoading = false
                                            snackbarHostState.showSnackbar("Restore failed: ${e.message}")
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = AppColors.Surface2,
                tonalElevation = 0.dp
            ) {
                NavigationBarItem(
                    selected = currentNavIndex == 0,
                    onClick = { currentNavIndex = 0 },
                    icon = { Icon(Icons.Rounded.LibraryBooks, null) },
                    label = { Text("Library") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = AppColors.TextPrimary,
                        selectedTextColor = AppColors.TextPrimary,
                        unselectedIconColor = AppColors.TextMuted,
                        unselectedTextColor = AppColors.TextMuted,
                        indicatorColor = AppColors.Surface3
                    )
                )
                NavigationBarItem(
                    selected = currentNavIndex == 1,
                    onClick = { currentNavIndex = 1 },
                    icon = { Icon(Icons.Rounded.Favorite, null) },
                    label = { Text("Favorites") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = AppColors.TextPrimary,
                        selectedTextColor = AppColors.TextPrimary,
                        unselectedIconColor = AppColors.TextMuted,
                        unselectedTextColor = AppColors.TextMuted,
                        indicatorColor = AppColors.Surface3
                    )
                )
                NavigationBarItem(
                    selected = currentNavIndex == 2,
                    onClick = { currentNavIndex = 2 },
                    icon = { Icon(Icons.Rounded.BarChart, null) },
                    label = { Text("Stats") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = AppColors.TextPrimary,
                        selectedTextColor = AppColors.TextPrimary,
                        unselectedIconColor = AppColors.TextMuted,
                        unselectedTextColor = AppColors.TextMuted,
                        indicatorColor = AppColors.Surface3
                    )
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (currentNavIndex) {
                0 -> {
                    val genreOptions = remember(allBooks, refreshSignal) {
                        AppConstants.getGenres(context, includeAll = true)
                    }
                    LibraryTab(
                        gridState = libraryGridState,
                        isLoading = isLoading,
                        searchQuery = searchQuery,
                        onSearchChange = { searchQuery = it },
                        genreOptions = genreOptions,
                        selectedGenre = selectedGenre,
                    onSelectGenre = { selectedGenre = it },
                    isGridView = isGridView,
                    onToggleView = { isGridView = !isGridView },
                    onOpenSort = { showSortSheet = true },
                    currentlyReading = currentlyReading,
                    completedBooks = completedBooks,
                    filteredBooks = filteredBooks,
                    onOpenBookDetail = { b -> b.id?.let(onOpenBookDetail) },
                    onOpenReader = onOpenReader,
                    onEditBook = { b -> b.id?.let(onOpenEditBook) },
                    onDeleteBook = { b -> bookToDelete = b },
                    onToggleFavorite = { b ->
                        b.id?.let { id ->
                            val newFav = !b.isFavorite
                            allBooks = allBooks.map { if (it.id == id) it.copy(isFavorite = newFav) else it }
                            scope.launch(Dispatchers.IO) {
                                db.toggleFavorite(id, newFav)
                            }
                        }
                    },
                    onReread = { b ->
                        b.id?.let { id ->
                            allBooks = allBooks.map {
                                if (it.id == id) it.copy(currentPage = 0, readingProgress = 0.0, isCompleted = false) else it
                            }
                            scope.launch(Dispatchers.IO) {
                                db.updateBook(b.copy(currentPage = 0, readingProgress = 0.0, isCompleted = false))
                            }
                        }
                    }
                    )
                }

                1 -> FavoritesTab(
                    gridState = favoritesGridState,
                    favorites = favoriteBooks,
                    onOpenBookDetail = { b -> b.id?.let(onOpenBookDetail) },
                    onEditBook = { b -> b.id?.let(onOpenEditBook) },
                    onDeleteBook = { b -> bookToDelete = b },
                    onToggleFavorite = { b ->
                        b.id?.let { id ->
                            val newFav = !b.isFavorite
                            allBooks = allBooks.map { if (it.id == id) it.copy(isFavorite = newFav) else it }
                            scope.launch(Dispatchers.IO) {
                                db.toggleFavorite(id, newFav)
                            }
                        }
                    }
                )

                2 -> StatsTab(
                    listState = statsListState,
                    allBooks = allBooks,
                    dailyStats = dailyStats,
                    currentStreak = currentStreak,
                    onOpenWrapped = onOpenWrapped
                )
            }
        }
    }

    if (showSortSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSortSheet = false },
            containerColor = AppColors.Surface2,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    "Sort Library",
                    color = AppColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(12.dp))
                AppConstants.sortOptions.forEach { option ->
                    val selected = option == selectedSort
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                selectedSort = option
                                showSortSheet = false
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = option,
                            color = if (selected) AppColors.TextPrimary else AppColors.TextSecondary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 14.sp
                        )
                        if (selected) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = AppColors.TextPrimary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    bookToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { bookToDelete = null },
            containerColor = AppColors.Surface2,
            title = { Text("Delete Book", color = AppColors.TextPrimary) },
            text = { Text("Remove \"${target.title}\" from your library?", color = AppColors.TextSecondary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        bookToDelete = null
                        target.id?.let { id ->
                            scope.launch(Dispatchers.IO) {
                                db.deleteBook(id)
                                loadBooks()
                            }
                        }
                    }
                ) { Text("Delete", color = AppColors.Red) }
            },
            dismissButton = {
                TextButton(onClick = { bookToDelete = null }) {
                    Text("Cancel", color = AppColors.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun LibraryTab(
    gridState: LazyGridState,
    isLoading: Boolean,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    genreOptions: List<String>,
    selectedGenre: String,
    onSelectGenre: (String) -> Unit,
    isGridView: Boolean,
    onToggleView: () -> Unit,
    onOpenSort: () -> Unit,
    currentlyReading: List<Book>,
    completedBooks: List<Book>,
    filteredBooks: List<Book>,
    onOpenBookDetail: (Book) -> Unit,
    onOpenReader: (Book) -> Unit,
    onEditBook: (Book) -> Unit,
    onDeleteBook: (Book) -> Unit,
    onToggleFavorite: (Book) -> Unit,
    onReread: (Book) -> Unit
) {
    if (isLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AppColors.TextPrimary)
        }
        return
    }

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(if (isGridView) 2 else 1),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                // Search + Sort + Grid/List
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        placeholder = {
                            Text("Search books, authors, tags...", color = AppColors.TextMuted, fontSize = 13.sp)
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, null, tint = AppColors.TextSecondary, modifier = Modifier.size(18.dp))
                        },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { onSearchChange("") }) {
                                    Icon(Icons.Rounded.Clear, null, tint = AppColors.TextMuted, modifier = Modifier.size(16.dp))
                                }
                            }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = AppColors.Surface2,
                            unfocusedContainerColor = AppColors.Surface2,
                            focusedBorderColor = AppColors.BorderBright,
                            unfocusedBorderColor = AppColors.Border,
                            focusedTextColor = AppColors.TextPrimary,
                            unfocusedTextColor = AppColors.TextPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onOpenSort,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(AppColors.Surface2)
                            .border(1.dp, AppColors.Border, RoundedCornerShape(14.dp))
                    ) {
                        Icon(Icons.Rounded.Sort, null, tint = AppColors.TextSecondary)
                    }
                    IconButton(
                        onClick = onToggleView,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(AppColors.Surface2)
                            .border(1.dp, AppColors.Border, RoundedCornerShape(14.dp))
                    ) {
                        Icon(
                            if (isGridView) Icons.Rounded.ViewList else Icons.Rounded.GridView,
                            null,
                            tint = AppColors.TextSecondary
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Genre chips
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    genreOptions.forEach { genre ->
                        val selected = genre == selectedGenre
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (selected) AppColors.Primary else AppColors.Surface2)
                                .border(
                                    1.dp,
                                    if (selected) AppColors.BorderBright else AppColors.Border,
                                    RoundedCornerShape(20.dp)
                                )
                                .clickable { onSelectGenre(genre) }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = genre,
                                color = if (selected) Color.White else AppColors.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }

                // Completed Books (collapsible dropdown, above Currently Reading)
                if (completedBooks.isNotEmpty() && searchQuery.isEmpty() && selectedGenre == "All") {
                    var showCompletedDropdown by remember { mutableStateOf(false) }
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(AppColors.Surface2)
                            .border(1.dp, AppColors.Border, RoundedCornerShape(14.dp))
                            .clickable { showCompletedDropdown = !showCompletedDropdown }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = AppColors.Green,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Completed Books (${completedBooks.size})",
                                color = AppColors.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Icon(
                            imageVector = if (showCompletedDropdown) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = if (showCompletedDropdown) "Collapse" else "Expand",
                            tint = AppColors.TextSecondary
                        )
                    }
                    AnimatedVisibility(visible = showCompletedDropdown) {
                        LazyRow(
                            modifier = Modifier.padding(top = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(completedBooks, key = { "done_${it.id ?: it.fileName}" }) { book ->
                                Box(modifier = Modifier.width(130.dp)) {
                                    BookGridCard(
                                        book = book,
                                        onClick = { onOpenBookDetail(book) },
                                        onEdit = { onEditBook(book) },
                                        onDelete = { onDeleteBook(book) },
                                        onToggleFavorite = { onToggleFavorite(book) },
                                        onReread = { onReread(book) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Currently Reading
                if (currentlyReading.isNotEmpty() && searchQuery.isEmpty() && selectedGenre == "All") {
                    Spacer(Modifier.height(18.dp))
                    Text(
                        text = "Currently Reading",
                        color = AppColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(currentlyReading, key = { it.id ?: it.fileName }) { book ->
                            Row(
                                modifier = Modifier
                                    .width(240.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(AppColors.Surface2)
                                    .border(1.dp, AppColors.Border, RoundedCornerShape(16.dp))
                                    .clickable { onOpenReader(book) }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BookCoverImage(
                                    book = book,
                                    modifier = Modifier
                                        .size(width = 56.dp, height = 78.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = book.title,
                                        color = AppColors.TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "${(book.readingProgress * 100).toInt()}% • p.${book.currentPage}",
                                        color = AppColors.TextMuted,
                                        fontSize = 11.sp
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    LinearProgressIndicator(
                                        progress = { book.readingProgress.toFloat().coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(3.dp)
                                            .clip(RoundedCornerShape(2.dp)),
                                        color = AppColors.TextPrimary,
                                        trackColor = AppColors.Surface3
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "All Books",
                        color = AppColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${filteredBooks.size} books",
                        color = AppColors.TextMuted,
                        fontSize = 12.sp
                    )
                }
            }
        }

        if (filteredBooks.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Rounded.LibraryBooks,
                        null,
                        tint = AppColors.TextMuted,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = if (searchQuery.isNotEmpty()) "No books found" else "Your library is empty",
                        color = AppColors.TextSecondary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Tap the menu in the top right to import books",
                        color = AppColors.TextMuted,
                        fontSize = 12.sp
                    )
                }
            }
        } else {
            items(
                items = filteredBooks,
                key = { it.id ?: it.fileName },
                contentType = { if (isGridView) "book_grid" else "book_list" }
            ) { book ->
                if (isGridView) {
                    BookGridCard(
                        book = book,
                        onClick = { onOpenBookDetail(book) },
                        onEdit = { onEditBook(book) },
                        onDelete = { onDeleteBook(book) },
                        onToggleFavorite = { onToggleFavorite(book) }
                    )
                } else {
                    BookListTile(
                        book = book,
                        onClick = { onOpenBookDetail(book) },
                        onEdit = { onEditBook(book) },
                        onDelete = { onDeleteBook(book) },
                        onToggleFavorite = { onToggleFavorite(book) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FavoritesTab(
    gridState: LazyGridState,
    favorites: List<Book>,
    onOpenBookDetail: (Book) -> Unit,
    onEditBook: (Book) -> Unit,
    onDeleteBook: (Book) -> Unit,
    onToggleFavorite: (Book) -> Unit
) {
    if (favorites.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.FavoriteBorder, null, tint = AppColors.TextMuted, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(10.dp))
                Text("No favorite books yet", color = AppColors.TextSecondary, fontSize = 15.sp)
            }
        }
        return
    }
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(
            items = favorites,
            key = { it.id ?: it.fileName },
            contentType = { "book_grid" }
        ) { book ->
            BookGridCard(
                book = book,
                onClick = { onOpenBookDetail(book) },
                onEdit = { onEditBook(book) },
                onDelete = { onDeleteBook(book) },
                onToggleFavorite = { onToggleFavorite(book) }
            )
        }
    }
}

@Composable
private fun StatsTab(
    listState: LazyListState,
    allBooks: List<Book>,
    dailyStats: Map<String, Int>,
    currentStreak: Int,
    onOpenWrapped: (Int) -> Unit
) {
    val total = allBooks.size
    val completed = remember(allBooks) { allBooks.count { it.isCompleted } }
    val reading = remember(allBooks) { allBooks.count { it.readingProgress > 0.0 && !it.isCompleted } }
    val unread = remember(allBooks) { allBooks.count { it.readingProgress == 0.0 } }
    val totalSeconds = remember(dailyStats) { dailyStats.values.sum() }
    val hours = totalSeconds / 3600
    val mins = (totalSeconds % 3600) / 60
    val currentYear = LocalDate.now().year

    val genreCounts = remember(allBooks) {
        allBooks
            .flatMap { it.genre.split(",") }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(6)
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "row_streak") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatMiniCard("Streak", "$currentStreak days", Icons.Rounded.LocalFireDepartment, AppColors.Orange, Modifier.weight(1f))
                StatMiniCard("Time Read", "${hours}h ${mins}m", Icons.Rounded.Timer, AppColors.Heatmap4, Modifier.weight(1f))
            }
        }
        item(key = "row_totals") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatMiniCard("Total Books", "$total", Icons.Rounded.LibraryBooks, AppColors.TextPrimary, Modifier.weight(1f))
                StatMiniCard("Completed", "$completed", Icons.Rounded.CheckCircle, AppColors.Green, Modifier.weight(1f))
            }
        }
        item(key = "row_progress") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatMiniCard("Reading", "$reading", Icons.Rounded.MenuBook, AppColors.Yellow, Modifier.weight(1f))
                StatMiniCard("Unread", "$unread", Icons.Rounded.BookmarkBorder, AppColors.TextSecondary, Modifier.weight(1f))
            }
        }
        item(key = "wrapped_card") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(AppColors.Surface2)
                    .border(1.dp, AppColors.BorderBright, RoundedCornerShape(16.dp))
                    .clickable { onOpenWrapped(currentYear) }
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "$currentYear Yearly Wrapped",
                            color = AppColors.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "View your reading summary for $currentYear",
                            color = AppColors.TextMuted,
                            fontSize = 12.sp
                        )
                    }
                    Icon(Icons.Rounded.AutoAwesome, null, tint = AppColors.Heatmap4)
                }
            }
        }
        item(key = "heatmap") { ReadingHeatmap(dailyData = dailyStats) }
        item(key = "trend_chart") { ReadingTrendChart(dailyData = dailyStats) }
        if (genreCounts.isNotEmpty()) {
            item(key = "top_genres") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(AppColors.Surface2)
                        .padding(16.dp)
                ) {
                    Text("Top Genres", color = AppColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(12.dp))
                    genreCounts.forEach { (genre, count) ->
                        val frac = if (total > 0) count.toFloat() / total else 0f
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(genre, color = AppColors.TextSecondary, fontSize = 12.sp)
                                Text("$count", color = AppColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { frac },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = AppColors.Heatmap4,
                                trackColor = AppColors.Surface3
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatMiniCard(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(AppColors.Surface2)
            .border(1.dp, AppColors.Border, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(8.dp))
        Text(value, color = AppColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(label, color = AppColors.TextMuted, fontSize = 11.sp)
    }
}

private fun resolveTreeUriToPath(uri: Uri): String? {
    return try {
        val docId = DocumentsContract.getTreeDocumentId(uri)
        val split = docId.split(":")
        val type = split[0]
        val rel = split.getOrNull(1) ?: ""
        if (type.equals("primary", ignoreCase = true)) {
            val base = Environment.getExternalStorageDirectory().absolutePath
            if (rel.isEmpty()) base else "$base/$rel"
        } else {
            "/storage/$type/$rel"
        }
    } catch (_: Exception) {
        null
    }
}
