# BookSR 📚 — Personal Ebook Organizer

A minimalist, 100% offline Android ebook organizer and reader built natively with **Kotlin** and **Jetpack Compose** in a Vanta Black (`#000000`) & Surface 2 (`#121212`) design system.

---

## ✨ Features

- **Multi-Format Reader**: Read **PDF**, **EPUB**, and **TXT** files natively inside the app.
  - **PDF**: Native `PdfRenderer` with Vanta Dark, High Contrast, Warm Night, and Original Light themes, Vertical Continuous & Page Snap Turn modes, pinch-to-zoom, LRU page caching, and text extraction via `pdfbox-android`.
  - **EPUB & TXT**: Fast lazy paragraph scrolling, Dark / Sepia / Light themes, font size controls, and Table of Contents.
- **Auto Cover Extraction & Bulk Folder Scan**: Select your library folder to recursively import books, auto-extract PDF first-page covers, or extract missing PDF covers in one tap.
- **Multi-Genre Tagging**: Assign multiple genres per book, filter by genre, sort, search, and toggle between Staggered Grid and List views.
- **100% Offline English → Tamil Translation**: Powered natively by Google ML Kit On-Device Translation (`com.google.mlkit:translate`).
- **Reading Analytics**:
  - Daily reading time & streak tracking (`daily_stats` SQLite table).
  - GitHub-style yearly **Reading Heatmap** and **Reading Trend Chart**.
  - **Yearly Wrapped** reading summary.
- **Backup, Restore & Weekly Auto-Scan**: Export/restore `ebook_library.db` to `/storage/emulated/0/MyLibrary/backup.db` and run weekly Sunday midnight background scans via Android `WorkManager`.
- **Privacy First**: Everything stays on your device. No cloud sync, no tracking, no accounts.

---

## 🛠️ Building & Running (Android / Kotlin)

### Prerequisites
- [Android Studio](https://developer.android.com/studio) (latest stable) or JDK 17+
- Android SDK 36 (minSdk 24)
- An Android device (USB debugging enabled) or Android Emulator

### Build & Install via Terminal
```bash
cd android
./gradlew assembleDebug
./gradlew installDebug
```

Or open the `android/` folder directly in **Android Studio** and click **Run**.

---

## 🧱 Tech Stack

- **UI**: Kotlin + Jetpack Compose (Material 3, Navigation Compose, `Poppins` typography)
- **Database**: Native Android `SQLiteOpenHelper` (`ebook_library.db`)
- **PDF**: Android `PdfRenderer` + `com.tom-roush:pdfbox-android`
- **EPUB**: `ZipFile` + `org.jsoup:jsoup`
- **Translation**: `com.google.mlkit:translate`
- **Background Work**: `androidx.work:work-runtime-ktx` (`WorkManager`)

---

_Built for readers, by a reader._
