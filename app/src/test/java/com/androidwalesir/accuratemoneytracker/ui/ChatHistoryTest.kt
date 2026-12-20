package com.androidwalesir.accuratemoneytracker.ui

import com.androidwalesir.accuratemoneytracker.ui.feature.smartadd.ChatGroup
import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.androidwalesir.accuratemoneytracker.data.db.AppDatabase
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.ui.feature.smartadd.ChatHistory
import com.androidwalesir.accuratemoneytracker.ui.feature.smartadd.ChatTurn
import com.androidwalesir.accuratemoneytracker.ui.feature.smartadd.Reply
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ChatHistoryTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var db: AppDatabase
    private lateinit var prefs: UserPrefsRepository
    private lateinit var chats: ChatHistory

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        prefs = UserPrefsRepository(PreferenceDataStoreFactory.create(scope = scope) { File.createTempFile("chat", ".preferences_pb").also { it.delete() } })
        chats = ChatHistory(db.chatDao(), prefs, Clock.fixed(Instant.ofEpochSecond(1_797_000_000), ZoneOffset.UTC))
    }

    @After fun tearDown() { db.close(); scope.cancel() }

    private suspend fun say(id: Long, said: String, reply: String, ai: Boolean = false) {
        chats.turns += ChatTurn(id, said, Reply.FromAi(reply), null)
        chats.keep(id, said, reply, ai)
    }
    private suspend fun list(q: String = "") = chats.observe(q).first()

    @Test fun aChatIsKeptAndOpenedAgain() = runBlocking {
        say(1, "hello\n there", "Hi!", ai = true)
        say(2, "how much this month?", "You spent ₹500")
        chats.keep(2, "how much this month?", "You spent ₹500", false)
        val row = list().single()
        assertEquals("hello there", row.chat.title)
        assertEquals(2, row.turns)
        assertEquals("You spent ₹500", row.lastReply)
        chats.startNew()
        val back = chats.open(row.chat.id)
        assertEquals(listOf(Reply.FromAi("Hi!"), Reply.Past("You spent ₹500")), back.map { it.reply })
        say(3, "thanks", "Anytime", ai = true)
        assertEquals("it goes on in the same chat", 3, list().single().turns)
    }

    @Test fun aDecidedQuestionChangesItsAnswer() = runBlocking {
        say(1, "delete the chai", "Delete Chai?")
        chats.keep(1, "delete the chai", "Deleted Chai", false)
        assertEquals("Deleted Chai", list().single().lastReply)
        chats.forget(1)
        assertTrue("an empty chat isn't listed", list().isEmpty())
    }

    @Test fun deletingOneSomeOrAllWithUndo() = runBlocking {
        for (i in 1L..3L) { chats.startNew(); say(i, "chat $i", "answer $i") }
        val ids = list().map { it.chat.id }
        val undo = chats.delete(ids.take(2))
        assertEquals(1, list().size)
        undo()
        assertEquals(ids.toSet(), list().map { it.chat.id }.toSet())
        assertEquals("with its messages", "answer 1", list("chat 1").single().lastReply)
        chats.delete(null)
        assertTrue(list().isEmpty())
        // The open chat was deleted: the next message starts another one.
        say(9, "new", "ok")
        assertEquals("new", list().single().chat.title)
    }

    @Test fun searchPinAndRename() = runBlocking {
        say(1, "pani puri 50%", "Saved"); chats.startNew(); say(2, "rent", "₹14,000 on rent")
        assertEquals("a % is just a character", listOf("pani puri 50%"), list("50%").map { it.chat.title })
        assertEquals("answers are searched too", listOf("rent"), list("14,000").map { it.chat.title })
        val puri = list("pani").single().chat.id
        chats.pin(puri, true); chats.rename(puri, "  Street food "); chats.rename(puri, "  ")
        assertEquals(listOf("Street food", "rent"), list().map { it.chat.title })
    }

    @Test fun chatsStandUnderTheirDay() {
        val today = java.time.LocalDate.of(2026, 12, 20)
        fun group(day: Int, month: Int = 12, pinned: Boolean = false) = ChatGroup.of(
            com.androidwalesir.accuratemoneytracker.data.db.entity.ChatEntity(1, "x", pinned, 0, java.time.LocalDate.of(2026, month, day).atTime(23, 0).toInstant(ZoneOffset.UTC).toEpochMilli()), today, ZoneOffset.UTC,
        )
        assertEquals(listOf(ChatGroup.Today, ChatGroup.Yesterday, ChatGroup.Week, ChatGroup.Week), listOf(20, 19, 18, 14).map { group(it) })
        assertEquals(ChatGroup.Month(java.time.YearMonth.of(2026, 12)), group(13))
        assertEquals(ChatGroup.Pinned, group(2, 3, pinned = true))
    }

    @Test fun nothingIsKeptWhenTurnedOff() = runBlocking {
        prefs.setKeepChats(false)
        say(1, "hello", "Hi!")
        assertTrue(list().isEmpty())
    }
}
