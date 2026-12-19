package com.androidwalesir.accuratemoneytracker.ai

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** `foss` has no Google Play services: Gemini Nano is never available. */
@Singleton
class NanoProvider @Inject constructor() : AiProvider {
    override val id = AiProviderId.NANO
    override val onDevice = true
    suspend fun state(): NanoState = NanoState.UNSUPPORTED
    fun download(): Flow<Long> = emptyFlow()
    override suspend fun isReady(): Boolean = false
    override suspend fun complete(request: AiRequest): String = throw IOException("Not available")
}
