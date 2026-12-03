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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sivaraja.books.data.db.DBHelper
import com.sivaraja.books.data.model.WrappedStats
import com.sivaraja.books.ui.theme.AppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WrappedScreen(
    year: Int,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val db = remember { DBHelper.getInstance(context) }
    var stats by remember { mutableStateOf<WrappedStats?>(null) }

    LaunchedEffect(year) {
        stats = withContext(Dispatchers.IO) { db.getWrappedStats(year) }
    }

    val s = stats
    if (s == null) {
        Box(Modifier.fillMaxSize().background(AppColors.Bg), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AppColors.TextPrimary)
        }
        return
    }

    val hours = s.totalSeconds / 3600
    val minutes = (s.totalSeconds % 3600) / 60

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
                title = {
                    Text("$year Wrapped", color = AppColors.TextPrimary, fontWeight = FontWeight.Bold)
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Your Year in Books",
                color = AppColors.TextPrimary,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            WrappedStatCard("Time Spent Reading", "${hours}h ${minutes}m", Icons.Rounded.Timer, Color(0xFF448AFF))
            WrappedStatCard("Books Finished", "${s.totalBooksCompleted}", Icons.Rounded.LibraryBooks, AppColors.Green)
            WrappedStatCard("Pages Devoured", "${s.totalPages}", Icons.Rounded.MenuBook, AppColors.TextPrimary)
            WrappedStatCard("Top Author", s.mostReadAuthor, Icons.Rounded.Person, AppColors.Accent)
            WrappedStatCard("Busiest Month", s.busiestMonth, Icons.Rounded.CalendarToday, AppColors.Orange)
        }
    }
}

@Composable
private fun WrappedStatCard(
    title: String,
    value: String,
    icon: ImageVector,
    tint: Color
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(AppColors.Surface2)
            .border(1.dp, tint.copy(alpha = 0.3f), RoundedCornerShape(20.dp))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(44.dp))
        Spacer(Modifier.height(12.dp))
        Text(title, color = AppColors.TextSecondary, fontSize = 15.sp)
        Spacer(Modifier.height(8.dp))
        Text(
            value,
            color = AppColors.TextPrimary,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
    }
}
