package com.androidwalesir.accuratemoneytracker.ai

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.annotation.VisibleForTesting
import com.androidwalesir.accuratemoneytracker.data.prefs.SetupItem
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Keeps a model beyond the app: Android deletes the app's own storage when it is uninstalled. A copy goes to
 * Downloads (no permission needed); after installing again the user picks it there, because a new install may not
 * open files the old one made. A picked file is checked against the catalog, so it ends up as the same model.
 */
@Singleton
class ModelCopies @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val store: LocalModelStore,
    private val local: LiteRtProvider,
    private val prefs: UserPrefsRepository,
) {
    enum class Problem { SPACE, NOT_A_MODEL, DAMAGED, FAILED }

    sealed interface State {
        data object Idle : State
        /** [saving]: to Downloads; otherwise back from a copy. */
        data class Copying(val saving: Boolean, val done: Long, val total: Long) : State
        data class Saved(val model: LocalModel) : State
        data object Restored : State
        data class Failed(val problem: Problem) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    // Goes on when the user leaves the screen; a half-finished copy is removed.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    private class Stop(val problem: Problem) : Exception()

    fun cancel() { job?.cancel() }

    /** Back to nothing to report, e.g. when the screen is left after a message was read. */
    fun seen() { if (_state.value !is State.Copying) _state.value = State.Idle }

    private fun run(block: suspend () -> State) {
        if (job?.isActive == true) return
        job = scope.launch {
            _state.value = try {
                block()
            } catch (e: CancellationException) {
                _state.value = State.Idle
                throw e
            } catch (e: Stop) {
                State.Failed(e.problem)
            } catch (_: IOException) {
                State.Failed(Problem.FAILED)
            } catch (_: SecurityException) {
                State.Failed(Problem.FAILED)
            } catch (_: IllegalStateException) {
                State.Failed(Problem.FAILED) // Downloads isn't available
            }
        }
    }

    /** Whether this install's copy of [m] is complete in Downloads. Copies by an earlier install can't be seen. */
    fun isSaved(m: LocalModel): Boolean = runCatching {
        context.contentResolver.query(
            DOWNLOADS, arrayOf(MediaStore.Downloads._ID),
            "${MediaStore.Downloads.DISPLAY_NAME} = ? AND ${MediaStore.Downloads.SIZE} = ?", arrayOf(fileName(m), m.sizeBytes.toString()), null,
        )?.use { it.count > 0 } == true
    }.getOrDefault(false)

    fun save(m: LocalModel) = run {
        if (isSaved(m)) return@run State.Saved(m)
        val source = store.file(m.id)?.takeIf { it.isFile } ?: throw Stop(Problem.FAILED)
        if (Environment.getExternalStorageDirectory().usableSpace < source.length() + LocalModelStore.SPARE_BYTES) throw Stop(Problem.SPACE)
        val resolver = context.contentResolver
        val uri = resolver.insert(DOWNLOADS, ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName(m))
            put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }) ?: throw Stop(Problem.FAILED)
        var complete = false
        try {
            val out = resolver.openOutputStream(uri) ?: throw Stop(Problem.FAILED)
            val sum = out.use { o -> source.inputStream().use { copy(it, o) { done -> _state.value = State.Copying(true, done, source.length()) } } }
            if (sum != m.sha256) throw Stop(Problem.DAMAGED)
            resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            complete = true
        } finally {
            if (!complete) runCatching { resolver.delete(uri, null, null) }
        }
        State.Saved(m)
    }

    /** Takes back a copy, or any other LiteRT-LM model the user has, and switches it on. */
    fun restore(uri: Uri) = run {
        val resolver = context.contentResolver
        val size = resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
            ?.use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null } ?: -1
        val head = ByteArray(MAGIC.length)
        (resolver.openInputStream(uri) ?: throw Stop(Problem.FAILED)).use { if (it.readUpTo(head) < head.size) throw Stop(Problem.NOT_A_MODEL) }
        if (!isModel(head)) throw Stop(Problem.NOT_A_MODEL)
        val known = LocalModel.entries.firstOrNull { it.sizeBytes == size }
        val id = known?.id ?: LocalModel.FILE_ID
        val target = store.file(id)!!
        val part = File(target.parentFile, "$id.copy")
        // Left over from a copy that was killed.
        target.parentFile?.listFiles { f -> f.name.endsWith(".copy") }?.forEach { it.delete() }
        if (store.freeSpace() < size + LocalModelStore.SPARE_BYTES) throw Stop(Problem.SPACE)
        try {
            val sum = (resolver.openInputStream(uri) ?: throw Stop(Problem.FAILED)).use { i -> part.outputStream().use { o -> copy(i, o) { done -> _state.value = State.Copying(false, done, size) } } }
            if (known != null && sum != known.sha256) throw Stop(Problem.DAMAGED)
            local.release()
            target.delete()
            if (!part.renameTo(target)) throw Stop(Problem.FAILED)
        } finally {
            part.delete()
        }
        if (known != null) { store.cancelDownload(); store.partFile(known).delete() }
        prefs.setAiLocal(true, id)
        prefs.markSetupDone(SetupItem.AI_ASSISTANT)
        State.Restored
    }

    companion object {
        const val FOLDER = "Accurate Money Tracker"
        private const val MAGIC = "LITERTLM"
        private val DOWNLOADS: Uri get() = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

        fun fileName(m: LocalModel) = "${m.id}.litertlm"

        /** Only a real model reaches the engine: anything else could crash it. */
        @VisibleForTesting internal fun isModel(head: ByteArray) = head.size >= MAGIC.length && String(head, 0, MAGIC.length, Charsets.US_ASCII) == MAGIC

        private fun InputStream.readUpTo(b: ByteArray): Int {
            var n = 0
            while (n < b.size) { val r = read(b, n, b.size - n); if (r < 0) break; n += r }
            return n
        }

        /** Copies everything, reporting the bytes done now and then, and returns the SHA-256. */
        @VisibleForTesting internal suspend fun copy(input: InputStream, out: OutputStream, report: (Long) -> Unit): String {
            val md = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(1 shl 20)
            var done = 0L; var last = 0L
            report(0)
            while (true) {
                currentCoroutineContext().ensureActive()
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n); md.update(buf, 0, n)
                done += n
                if (done - last >= 8L shl 20) { last = done; report(done) }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
