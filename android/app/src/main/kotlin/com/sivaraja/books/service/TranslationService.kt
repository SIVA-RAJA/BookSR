package com.sivaraja.books.service

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.tasks.await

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

    suspend fun isModelDownloaded(): Boolean {
        return modelManager.isModelDownloaded(tamilModel).await()
    }

    suspend fun downloadModel() {
        // Allow both Wi-Fi and cellular data
        val conditions = DownloadConditions.Builder().build()
        modelManager.download(tamilModel, conditions).await()
    }

    suspend fun translate(text: String): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return ""
        return translator.translate(trimmed).await()
    }
}
