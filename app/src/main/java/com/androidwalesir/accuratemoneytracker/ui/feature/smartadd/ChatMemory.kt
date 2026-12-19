package com.androidwalesir.accuratemoneytracker.ui.feature.smartadd

import javax.inject.Inject
import javax.inject.Singleton

/**
 * The conversation in "Tell AI" while the app is running, so leaving the screen doesn't make the assistant
 * forget it. Only in memory: never written to storage or backups.
 */
@Singleton
class ChatMemory @Inject constructor() {
    @Volatile var turns: List<ChatTurn> = emptyList()
}
