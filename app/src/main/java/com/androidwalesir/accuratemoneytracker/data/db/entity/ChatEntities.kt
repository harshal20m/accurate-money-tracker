package com.androidwalesir.accuratemoneytracker.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** A conversation in Tell AI. The title is its first message until the user renames it. */
@Entity(tableName = "chats", indices = [Index("updatedAt")])
data class ChatEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val isPinned: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
)

/**
 * One exchange, as it was shown: [reply] is the answer's text, so old figures stay what they were that day.
 * [fromAi]: the assistant's own words, which it may see again when the conversation goes on.
 */
@Entity(
    tableName = "chat_turns", primaryKeys = ["chatId", "turn"],
    foreignKeys = [ForeignKey(entity = ChatEntity::class, parentColumns = ["id"], childColumns = ["chatId"], onDelete = ForeignKey.CASCADE)],
)
data class ChatTurnEntity(
    val chatId: Long,
    val turn: Long,
    val said: String,
    val reply: String,
    val fromAi: Boolean,
)
