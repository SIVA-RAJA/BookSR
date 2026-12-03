package com.sivaraja.books.service

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class TranslationService private constructor() {
    companion object {
        val instance: TranslationService by lazy { TranslationService() }
    }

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

    suspend fun downloadModel() = withContext(Dispatchers.IO) {
        // Allow Wi-Fi, Hotspot, and Cellular data
        val conditions = DownloadConditions.Builder().build()
        translator.downloadModelIfNeeded(conditions).await()
    }

    suspend fun translate(text: String): String = withContext(Dispatchers.IO) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return@withContext ""
        translator.translate(trimmed).await()
    }
}
