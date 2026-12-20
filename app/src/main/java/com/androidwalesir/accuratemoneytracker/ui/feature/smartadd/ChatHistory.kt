package com.androidwalesir.accuratemoneytracker.ui.feature.smartadd

import com.androidwalesir.accuratemoneytracker.data.db.dao.ChatDao
import com.androidwalesir.accuratemoneytracker.data.db.dao.ChatRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.ChatEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.ChatTurnEntity
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The conversations in "Tell AI". The running one stays in memory ([turns], with everything needed to go on with it),
 * so leaving the screen doesn't make the assistant forget it. Unless the user turned that off, each exchange is also
 * kept on the phone as the text that was shown.
 */
@Singleton
class ChatHistory @Inject constructor(private val dao: ChatDao, private val prefs: UserPrefsRepository, private val clock: Clock) {
    @Volatile var turns: List<ChatTurn> = emptyList()
    /** The stored chat the running conversation belongs to; 0 before its first answer. */
    @Volatile var current: Long = 0
        private set
    private val lock = Mutex()

    fun startNew() { turns = emptyList(); current = 0 }

    fun observe(search: String): Flow<List<ChatRow>> = dao.observe("%" + search.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%")

    /** Keeps [said] and its answer, or the answer's new text (a question that was decided). */
    suspend fun keep(turn: Long, said: String, reply: String, fromAi: Boolean) = lock.withLock {
        // The conversation may have been left while its text was on the way here.
        if (turns.none { it.id == turn } || !prefs.prefs.first().keepChats) return@withLock
        val now = clock.millis()
        // Gone after a restored backup, or deleted in the list while it was open.
        if (current == 0L || dao.get(current) == null) current = dao.insert(ChatEntity(title = title(said), createdAt = now, updatedAt = now))
        val before = dao.turns(current).firstOrNull { it.turn == turn }
        if (before?.reply == reply) return@withLock
        dao.put(ChatTurnEntity(current, turn, said, reply, fromAi))
        dao.touch(current, now)
    }

    /** Opens a stored chat as the running one. */
    suspend fun open(id: Long): List<ChatTurn> = lock.withLock {
        turns = dao.turns(id).map { ChatTurn(it.turn, it.said, if (it.fromAi) Reply.FromAi(it.reply) else Reply.Past(it.reply), null) }
        current = id
        turns
    }

    /** Takes one exchange out, e.g. when the entries it reported were undone. */
    suspend fun forget(turn: Long) = lock.withLock {
        if (current == 0L) return@withLock
        dao.deleteTurn(current, turn)
        if (dao.turns(current).isEmpty()) { dao.delete(listOf(current)); current = 0 }
    }

    suspend fun rename(id: Long, title: String) { title.trim().take(TITLE).ifEmpty { null }?.let { dao.rename(id, it) } }
    suspend fun pin(id: Long, on: Boolean) = dao.pin(id, on)

    /** Deletes the chats ([ids] null: all) and returns the way back. */
    suspend fun delete(ids: List<Long>?): suspend () -> Unit = lock.withLock {
        val gone = (ids ?: dao.ids()).mapNotNull { dao.get(it) }
        val said = gone.flatMap { dao.turns(it.id) }
        dao.delete(gone.map { it.id })
        // The open one is deleted too, so it must not come back with the next message.
        if (gone.any { it.id == current }) startNew()
        return@withLock { dao.restore(gone, said) }
    }

    companion object {
        private const val TITLE = 60
        fun title(said: String) = said.trim().replace(Regex("\\s+"), " ").take(TITLE)
    }
}
