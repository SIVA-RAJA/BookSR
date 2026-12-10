package com.sivaraja.books.service

import android.content.Context
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

class TranslationService private constructor() {
    companion object {
        val instance: TranslationService by lazy { TranslationService() }

        private const val BUNDLED_MODEL_ASSET = "mlkit_en_ta.zip"
        private const val ZIP_INNER_PREFIX = "dict.en_ta_25/"
        private val REQUIRED_FILES = listOf(
            "merged_dict_en_ta_25_update.bin",
            "merged_dict_en_ta_25_both.bin",
            "merged_dict_en_ta_25_from_en.bin",
            "merged_dict_en_ta_25_from_ta.bin"
        )
    }

    private val installMutex = Mutex()
    private val modelManager = RemoteModelManager.getInstance()
    private val tamilModel = TranslateRemoteModel.Builder(TranslateLanguage.TAMIL).build()

    private val translator: Translator = Translation.getClient(
        TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.ENGLISH)
            .setTargetLanguage(TranslateLanguage.TAMIL)
            .build()
    )

    suspend fun isModelDownloaded(): Boolean = withContext(Dispatchers.IO) {
        modelManager.isModelDownloaded(tamilModel).await()
    }

    /**
     * Extracts the bundled official ML Kit English-Tamil model from app assets into ML Kit's
     * local model directory so translation works 100% offline with zero network downloads.
     */
    suspend fun ensureBundledModelInstalled(context: Context): Boolean = withContext(Dispatchers.IO) {
        installMutex.withLock {
            if (modelManager.isModelDownloaded(tamilModel).await()) {
                return@withLock true
            }

            val modelsRoot = File(context.noBackupFilesDir, "com.google.mlkit.translate.models")
            val targetDir = File(modelsRoot, "en_ta")
            val tmpDir = File(modelsRoot, "en_ta_tmp")

            if (tmpDir.exists()) tmpDir.deleteRecursively()
            if (!tmpDir.mkdirs() && !tmpDir.isDirectory) {
                throw IllegalStateException("Could not create model temp directory: ${tmpDir.absolutePath}")
            }

            val tmpRootCanonical = tmpDir.canonicalPath + File.separator
            val buffer = ByteArray(16 * 1024)

            context.assets.open(BUNDLED_MODEL_ASSET).use { rawStream ->
                ZipInputStream(BufferedInputStream(rawStream)).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val relName = entry.name.removePrefix(ZIP_INNER_PREFIX)
                            if (relName.isNotEmpty()) {
                                val outFile = File(tmpDir, relName)
                                val canonical = outFile.canonicalPath
                                if (!canonical.startsWith(tmpRootCanonical)) {
                                    throw SecurityException("Invalid zip entry: ${entry.name}")
                                }
                                outFile.parentFile?.mkdirs()
                                FileOutputStream(outFile).use { out ->
                                    while (true) {
                                        val read = zip.read(buffer)
                                        if (read == -1) break
                                        out.write(buffer, 0, read)
                                    }
                                }
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            }

            val allPresent = REQUIRED_FILES.all { File(tmpDir, it).exists() }
            if (!allPresent) {
                tmpDir.deleteRecursively()
                throw IllegalStateException("Bundled translation model files are incomplete")
            }

            if (targetDir.exists()) {
                targetDir.deleteRecursively()
            }
            targetDir.parentFile?.mkdirs()
            if (!tmpDir.renameTo(targetDir)) {
                tmpDir.copyRecursively(targetDir, overwrite = true)
                tmpDir.deleteRecursively()
            }

            modelManager.isModelDownloaded(tamilModel).await()
        }
    }

    suspend fun translate(text: String): String = withContext(Dispatchers.IO) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return@withContext ""
        translator.translate(trimmed).await()
    }
}
