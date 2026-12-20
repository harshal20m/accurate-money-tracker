package com.androidwalesir.accuratemoneytracker.data.db.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.androidwalesir.accuratemoneytracker.data.db.entity.ChatEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.ChatTurnEntity
import kotlinx.coroutines.flow.Flow

/** A chat in the list, with its last answer as a preview. */
data class ChatRow(@Embedded val chat: ChatEntity, val lastReply: String?, val turns: Int)

@Dao
interface ChatDao {
    /** Pinned first, then the latest. [like] is an escaped pattern looked for in titles, messages and answers. */
    @Query(
        """
        SELECT c.*, (SELECT reply FROM chat_turns t WHERE t.chatId = c.id ORDER BY turn DESC LIMIT 1) AS lastReply,
          (SELECT COUNT(*) FROM chat_turns t WHERE t.chatId = c.id) AS turns
        FROM chats c
        WHERE c.title LIKE :like ESCAPE '\'
          OR EXISTS (SELECT 1 FROM chat_turns t WHERE t.chatId = c.id AND (t.said LIKE :like ESCAPE '\' OR t.reply LIKE :like ESCAPE '\'))
        ORDER BY c.isPinned DESC, c.updatedAt DESC, c.id DESC
        """
    )
    fun observe(like: String): Flow<List<ChatRow>>

    @Query("SELECT * FROM chats WHERE id = :id") suspend fun get(id: Long): ChatEntity?
    @Query("SELECT * FROM chat_turns WHERE chatId = :chatId ORDER BY turn") suspend fun turns(chatId: Long): List<ChatTurnEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(c: ChatEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(t: ChatTurnEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putAll(t: List<ChatTurnEntity>)
    @Query("UPDATE chats SET updatedAt = :at WHERE id = :id") suspend fun touch(id: Long, at: Long)
    @Query("UPDATE chats SET title = :title WHERE id = :id") suspend fun rename(id: Long, title: String)
    @Query("UPDATE chats SET isPinned = :on WHERE id = :id") suspend fun pin(id: Long, on: Boolean)
    @Query("DELETE FROM chat_turns WHERE chatId = :chatId AND turn = :turn") suspend fun deleteTurn(chatId: Long, turn: Long)
    @Query("DELETE FROM chats WHERE id IN (:ids)") suspend fun delete(ids: List<Long>)
    @Query("SELECT id FROM chats") suspend fun ids(): List<Long>

    /** Back exactly as they were, after Undo. */
    @Transaction
    suspend fun restore(chats: List<ChatEntity>, turns: List<ChatTurnEntity>) { chats.forEach { insert(it) }; putAll(turns) }
}
