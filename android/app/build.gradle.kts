import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.sivaraja.books"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.sivaraja.books"
        minSdk = 24
        targetSdk = 36
        versionCode = 11
        versionName = "3.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    val isBuildingBundle = gradle.startParameter.taskNames.any {
        it.contains("bundle", ignoreCase = true)
    }

    splits {
        abi {
            isEnable = !isBuildingBundle
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
        }
    }

    androidResources {
        noCompress += "zip"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/DEPENDENCIES"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.activity:activity-compose:1.10.0")

    val composeBom = platform("androidx.compose:compose-bom:2025.02.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.8.7")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")

    // WorkManager (weekly background scan)
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    // ML Kit on-device English -> Tamil translation
    implementation("com.google.mlkit:translate:17.0.3")

    // PDF text extraction (complementing Android's native PdfRenderer)
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")

    // HTML parsing for EPUB chapters
    implementation("org.jsoup:jsoup:1.18.3")

    debugImplementation("androidx.compose.ui:ui-tooling")
}

val bundledModelFile = layout.projectDirectory.file("src/main/assets/mlkit_en_ta.zip").asFile
val bundledModelExpectedSize = 33_101_138L
val bundledModelSha256 = "ed42192ae4a6f867f993d6ff666a1f2e2f7118d20cd14918697cdc1accc226ad"
val bundledModelUrl = "https://dl.google.com/translate/offline/v5/high/r29/en_ta.zip"

val ensureBundledTranslationModel = tasks.register("ensureBundledTranslationModel") {
    outputs.file(bundledModelFile)
    outputs.upToDateWhen {
        bundledModelFile.exists() && bundledModelFile.length() == bundledModelExpectedSize
    }
    doLast {
        if (bundledModelFile.exists() && bundledModelFile.length() == bundledModelExpectedSize) {
            return@doLast
        }
        bundledModelFile.parentFile.mkdirs()
        val tmpFile = bundledModelFile.resolveSibling("${bundledModelFile.name}.tmp")
        if (tmpFile.exists()) tmpFile.delete()

        logger.lifecycle("Downloading bundled ML Kit English-Tamil model (~32 MB)...")
        val conn = (URI(bundledModelUrl).toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 60_000
            setRequestProperty("User-Agent", "TRANSLATE_OPM5_TEST_1")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw GradleException("Failed to download ML Kit model: HTTP $code")
            }
            val digest = MessageDigest.getInstance("SHA-256")
            conn.inputStream.use { input ->
                tmpFile.outputStream().use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        digest.update(buf, 0, read)
                        output.write(buf, 0, read)
                    }
                }
            }
            val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actualHash.equals(bundledModelSha256, ignoreCase = true)) {
                tmpFile.delete()
                throw GradleException("ML Kit model SHA-256 mismatch: expected $bundledModelSha256, got $actualHash")
            }
            if (bundledModelFile.exists()) bundledModelFile.delete()
            if (!tmpFile.renameTo(bundledModelFile)) {
                tmpFile.copyTo(bundledModelFile, overwrite = true)
                tmpFile.delete()
            }
        } finally {
            conn.disconnect()
        }
    }
}

tasks.named("preBuild").configure {
    dependsOn(ensureBundledTranslationModel)
}
