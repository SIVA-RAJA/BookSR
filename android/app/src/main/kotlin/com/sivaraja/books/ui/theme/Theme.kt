package com.sivaraja.books.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.sivaraja.books.R

object AppColors {
    val Primary = Color(0xFF404040)
    val PrimaryDim = Color(0xFF262626)
    val Accent = Color(0xFF606060)
    val AccentDim = Color(0xFF333333)

    val Bg = Color(0xFF000000)
    val Surface = Color(0xFF080808)
    val Surface2 = Color(0xFF121212)
    val Surface3 = Color(0xFF1A1A1A)

    val TextPrimary = Color(0xFFCCCCCC)
    val TextSecondary = Color(0xFF888888)
    val TextMuted = Color(0xFF555555)

    val Green = Color(0xFF4A6B4A)
    val Orange = Color(0xFF8B6343)
    val Red = Color(0xFF824545)
    val Yellow = Color(0xFF8C824A)

    val Border = Color(0xFF1A1A1A)
    val BorderBright = Color(0xFF2B2B2B)

    // Heatmap cyan-teal ramp
    val Heatmap0 = Color(0xFF1A1A2E)
    val Heatmap1 = Color(0xFF003344)
    val Heatmap2 = Color(0xFF005577)
    val Heatmap3 = Color(0xFF0099BB)
    val Heatmap4 = Color(0xFF00D2FF)
}

object AppConstants {
    val genres = listOf(
        "All", "Adventure", "Anthropology", "Business", "Criminology",
        "Economics", "Entrepreneurship", "Ethics", "Fiction", "Finance",
        "History", "Investing", "Journalism", "Leadership", "Logic",
        "Marketing", "Memoir", "Neuroscience", "Non-Fiction", "Philosophy",
        "Political Theory", "Psychology", "Relationships", "Sales",
        "Science", "Self-Help", "Social Science", "Society",
        "Spirituality", "Strategy", "Technology", "Other"
    )

    val supportedExtensions = listOf("pdf", "epub", "txt")

    val sortOptions = listOf(
        "Recently Added",
        "Title A-Z",
        "Title Z-A",
        "Author A-Z",
        "Last Read"
    )
}

val PoppinsFamily = FontFamily(
    Font(R.font.poppins_regular, FontWeight.Normal),
    Font(R.font.poppins_medium, FontWeight.Medium),
    Font(R.font.poppins_semibold, FontWeight.SemiBold),
    Font(R.font.poppins_bold, FontWeight.Bold)
)

private val DarkColorScheme = darkColorScheme(
    primary = AppColors.Primary,
    secondary = AppColors.Accent,
    background = AppColors.Bg,
    surface = AppColors.Surface2,
    surfaceVariant = AppColors.Surface3,
    onPrimary = AppColors.TextPrimary,
    onSecondary = AppColors.TextPrimary,
    onBackground = AppColors.TextPrimary,
    onSurface = AppColors.TextPrimary,
    outline = AppColors.BorderBright
)

private val BookSRTypography = Typography(
    displayLarge = TextStyle(fontFamily = PoppinsFamily, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontFamily = PoppinsFamily, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontFamily = PoppinsFamily, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontFamily = PoppinsFamily, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontFamily = PoppinsFamily, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontFamily = PoppinsFamily, fontWeight = FontWeight.Normal),
    labelMedium = TextStyle(fontFamily = PoppinsFamily, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontFamily = PoppinsFamily, fontWeight = FontWeight.Normal)
)

@Composable
fun BookSRTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = BookSRTypography,
        content = content
    )
}
