package com.androidwalesir.accuratemoneytracker.ai

import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Gemini Nano through the ML Kit GenAI Prompt API: on-device, on the phones that ship it (AICore). */
@Singleton
class NanoProvider @Inject constructor(private val prefs: UserPrefsRepository) : AiProvider {
    override val id = AiProviderId.NANO
    override val onDevice = true

    private val model: GenerativeModel by lazy { Generation.getClient() }

    suspend fun state(): NanoState = runCatching {
        when (model.checkStatus()) {
            FeatureStatus.AVAILABLE -> NanoState.AVAILABLE
            FeatureStatus.DOWNLOADABLE -> NanoState.DOWNLOADABLE
            FeatureStatus.DOWNLOADING -> NanoState.DOWNLOADING
            else -> NanoState.UNSUPPORTED
        }
    }.getOrDefault(NanoState.UNSUPPORTED)

    /** Asks AICore to fetch the model; emits bytes downloaded and completes when ready. */
    fun download(): Flow<Long> = model.download().mapNotNull { s ->
        when (s) {
            is DownloadStatus.DownloadProgress -> s.totalBytesDownloaded
            is DownloadStatus.DownloadFailed -> throw IOException(s.e.message)
            else -> null
        }
    }

    override suspend fun isReady(): Boolean = prefs.prefs.first().ai.nanoEnabled && state() == NanoState.AVAILABLE

    override suspend fun complete(request: AiRequest): String {
        val response = model.generateContent(request.system + "\n\n" + request.plainPrompt())
        return response.candidates.firstOrNull()?.text ?: throw IOException("Empty reply")
    }
}
