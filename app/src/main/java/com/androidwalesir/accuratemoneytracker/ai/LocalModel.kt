package com.androidwalesir.accuratemoneytracker.ai

import com.google.ai.edge.litertlm.RepetitionPenaltyConfig
import com.google.ai.edge.litertlm.NoRepeatNgramConfig
import com.google.ai.edge.litertlm.Message
import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.concurrent.thread
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Downloadable on-device models (LiteRT-LM format). Not bundled: the user opts in, sees the size first,
 * downloads on Wi-Fi unless they allow mobile data, and can delete the file at any time. All are Apache-2.0 models from the
 * litert-community Hugging Face organisation that need no account (Gemma files there are gated).
 */
enum class LocalModel(
    val id: String,
    val displayName: String,
    val url: String,
    val sizeBytes: Long,
    val sha256: String,
    /** Total device RAM this model needs to run comfortably (decimal bytes, as Android shows sizes). */
    val minRamBytes: Long,
    val licence: String,
) {
    /** Kept for phones with little memory; much weaker in conversation. */
    LIGHT(
        "qwen3-0.6b", "Qwen3 0.6B (light)",
        "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
        343_490_560L, "bf1aba9ce8d963124407353c6aa4cbf72eba78db21ae133de983eac672ce83e0",
        3_000_000_000L, "Qwen3 by Alibaba Cloud (Qwen team), Apache License 2.0. Converted to LiteRT-LM by Google's litert-community.",
    ),
    BETTER(
        "qwen3.5-0.8b", "Qwen3.5 0.8B",
        "https://huggingface.co/litert-community/Qwen3.5-0.8B/resolve/main/Qwen3.5-0.8B_mixed48_h1024.litertlm",
        486_539_264L, "61c65dbcaa86461184df1b60a82941c5d3e65fb535411d1b2192ccf222e98b35",
        4_000_000_000L, "Qwen3.5 by Alibaba Cloud (Qwen team), Apache License 2.0. Converted to LiteRT-LM by Google's litert-community.",
    ),
    /** For strong phones: answers from the user's data well (measured), where 0.8B mostly doesn't. */
    ACCURATE(
        "qwen3.5-2b", "Qwen3.5 2B",
        "https://huggingface.co/litert-community/Qwen3.5-2B/resolve/main/Qwen3.5-2B_int8.litertlm",
        2_119_843_840L, "c2438cb9c050220e667366b4beeca4daac56e693b226420674f53fc40f007c49",
        8_000_000_000L, "Qwen3.5 by Alibaba Cloud (Qwen team), Apache License 2.0. Converted to LiteRT-LM by Google's litert-community.",
    );

    companion object {
        fun byId(id: String?): LocalModel? = entries.firstOrNull { it.id == id }
        const val FILE_ID = "file"
        /** Phones sold with 12 GB report a bit less. With 8 GB the accurate model runs too, but as a choice. */
        private const val PLENTY_OF_RAM = 10_500_000_000L

        /** What the app suggests on a phone with [ram] bytes in total. */
        fun recommended(ram: Long) = if (ram >= PLENTY_OF_RAM) ACCURATE else BETTER

        /** The choices on a phone, best first. The light one only where nothing else runs. */
        fun offered(ram: Long, installed: (LocalModel) -> Boolean = { false }) =
            listOf(ACCURATE, BETTER, LIGHT).filter { it != LIGHT || ram < BETTER.minRamBytes * 9 / 10 || installed(it) }
    }
}

/** Model files on disk, device checks, and the download job. */
@Singleton
class LocalModelStore @Inject constructor(@ApplicationContext private val context: Context) {
    private val dir get() = File(context.filesDir, "models").apply { mkdirs() }

    /** The file for a model id (a catalog id or [LocalModel.FILE_ID]). */
    fun file(id: String?): File? = id?.let { File(dir, "$it.litertlm") }
    fun partFile(m: LocalModel) = File(dir, "${m.id}.part")
    fun isInstalled(id: String?): Boolean = file(id)?.let { it.isFile && it.length() > 0 } == true

    fun totalRam(): Long = (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager)
        .let { am -> ActivityManager.MemoryInfo().also(am::getMemoryInfo).totalMem }

    fun freeSpace(): Long = context.filesDir.usableSpace

    /** Why this device can't take the model, or null. Leaves a margin of 200 MB of storage. */
    fun problem(m: LocalModel): Problem? = when {
        totalRam() < m.minRamBytes * 9 / 10 -> Problem.RAM
        freeSpace() < m.sizeBytes - partFile(m).length() + SPARE_BYTES -> Problem.STORAGE
        else -> null
    }

    enum class Problem { RAM, STORAGE }

    /** [anyNetwork] = the user agreed to use mobile data. */
    fun download(m: LocalModel, anyNetwork: Boolean = false) {
        val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
            .setInputData(workDataOf(ModelDownloadWorker.KEY_MODEL to m.id))
            .addTag(TAG + m.id)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(if (anyNetwork) NetworkType.CONNECTED else NetworkType.UNMETERED).setRequiresStorageNotLow(true).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, if (anyNetwork) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, request)
    }

    fun cancelDownload() {
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }

    /** Progress of the running download: (model id, bytes so far, total), or null when none runs. */
    fun progress(): Flow<DownloadState?> = WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(WORK).map { infos ->
        val info = infos.firstOrNull() ?: return@map null
        // Downloads started by an older version carry no tag: there was only one model to suggest then.
        val model = info.tags.firstNotNullOfOrNull { LocalModel.byId(it.removePrefix(TAG)) } ?: LocalModel.BETTER
        when (info.state) {
            WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> DownloadState.Waiting(model)
            WorkInfo.State.RUNNING -> DownloadState.Running(model, info.progress.getLong(ModelDownloadWorker.KEY_DONE, 0), info.progress.getLong(ModelDownloadWorker.KEY_TOTAL, 0))
            WorkInfo.State.FAILED -> DownloadState.Failed(model)
            else -> null
        }
    }

    sealed interface DownloadState {
        val model: LocalModel
        data class Waiting(override val model: LocalModel) : DownloadState
        data class Running(override val model: LocalModel, val done: Long, val total: Long) : DownloadState
        data class Failed(override val model: LocalModel) : DownloadState
    }

    fun delete(id: String?) {
        file(id)?.delete()
        LocalModel.byId(id)?.let { partFile(it).delete() }
    }

    /** Copies a .litertlm file the user picked; the engine needs a real path. */
    suspend fun importFile(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val target = file(LocalModel.FILE_ID)!!
        val tmp = File(dir, "file.part")
        runCatching {
            context.contentResolver.openInputStream(uri)!!.use { input -> tmp.outputStream().use { input.copyTo(it, 1 shl 20) } }
            if (tmp.length() < 1024 * 1024) error("Too small for a model")
            target.delete()
            tmp.renameTo(target)
        }.onFailure { tmp.delete() }.getOrDefault(false)
    }

    companion object {
        const val WORK = "local_model_download"
        /** Left free beside the model. */
        const val SPARE_BYTES = 200L * 1024 * 1024
        private const val TAG = "model:"
    }
}

/** Downloads a model on an unmetered network, resuming a partial file, and checks its SHA-256. */
@HiltWorker
class ModelDownloadWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val store: LocalModelStore,
    private val prefs: UserPrefsRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val model = LocalModel.byId(inputData.getString(KEY_MODEL)) ?: return@withContext Result.failure()
        val part = store.partFile(model)
        try {
            if (part.length() > model.sizeBytes) part.delete()
            if (part.length() < model.sizeBytes) fetch(model, part)
            if (sha256(part) != model.sha256) {
                part.delete()
                return@withContext Result.failure()
            }
            val target = store.file(model.id)!!
            target.delete()
            if (!part.renameTo(target)) return@withContext Result.retry()
            prefs.setAiLocal(true, model.id)
            prefs.markSetupDone(com.androidwalesir.accuratemoneytracker.data.prefs.SetupItem.AI_ASSISTANT)
            Result.success()
        } catch (e: IOException) {
            // Network dropped or the system stopped the job: the partial file stays and the next run resumes.
            if (runAttemptCount < 8) Result.retry() else Result.failure()
        }
    }

    private suspend fun fetch(model: LocalModel, part: File) {
        var url = URL(model.url)
        var conn: HttpURLConnection
        var redirects = 0
        while (true) {
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                if (part.length() > 0) setRequestProperty("Range", "bytes=${part.length()}-")
            }
            val code = conn.responseCode
            if (code in 300..399 && redirects++ < 5) {
                url = URL(url, conn.getHeaderField("Location"))
                conn.disconnect()
                continue
            }
            break
        }
        val code = conn.responseCode
        val append = code == HttpURLConnection.HTTP_PARTIAL
        if (code != HttpURLConnection.HTTP_OK && !append) throw IOException("HTTP $code")
        if (!append) part.delete()
        try {
            conn.inputStream.use { input ->
                java.io.FileOutputStream(part, append).use { out ->
                    val buf = ByteArray(256 * 1024)
                    var done = part.length()
                    var lastReport = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (done - lastReport > 2L * 1024 * 1024) {
                            lastReport = done
                            setProgress(workDataOf(KEY_DONE to done, KEY_TOTAL to model.sizeBytes))
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(1 shl 20)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val KEY_MODEL = "model"
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"
    }
}

/**
 * Runs the downloaded model with LiteRT-LM on the CPU (works on every device; GPU support varies).
 * The engine loads on first use and is released after three minutes idle, since it holds the model in RAM.
 */
@Singleton
class LiteRtProvider @Inject constructor(
    private val prefs: UserPrefsRepository,
    private val store: LocalModelStore,
) : AiProvider {
    override val id = AiProviderId.LOCAL
    override val onDevice = true
    override val small = true

    private val mutex = Mutex()
    private var engine: Engine? = null
    private var loadedPath: String? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var idleClose: Job? = null

    override suspend fun isReady(): Boolean = prefs.prefs.first().ai.let { it.localEnabled && store.isInstalled(it.localModel) }

    override suspend fun complete(request: AiRequest): String = mutex.withLock {
        idleClose?.cancel()
        val file = store.file(prefs.prefs.first().ai.localModel)?.takeIf { it.isFile } ?: throw IOException("No model")
        val e = withContext(Dispatchers.IO) { engineFor(file) }
        val conversation = e.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(request.system),
                // Extraction always takes the likeliest word; conversation needs variety or it repeats itself.
                samplerConfig = if (request.creative) SamplerConfig(40, 0.9, if (request.noRepeat) 0.8 else 0.6, kotlin.random.Random.nextInt(1, Int.MAX_VALUE)) else SamplerConfig(1, 1.0, 0.1, 0),
                initialMessages = request.history.flatMap { listOf(Message.user(it.said), Message.model(it.reply)) },
                maxOutputToken = request.maxTokens + if (request.conversation) 0 else 64,
                thinkingConfig = ThinkingConfig(false),
            ),
        )
        try {
            // sendMessage blocks; run it on its own thread so a cancel can stop generation.
            suspendCancellableCoroutine { cont ->
                cont.invokeOnCancellation { runCatching { conversation.cancelProcess() } }
                thread(name = "litertlm") {
                    runCatching {
                        val message = when {
                            !request.conversation -> conversation.sendMessage(request.plainPrompt() + "\n/no_think")
                            // Only on a second try: these limits also make ordinary answers worse.
                            request.noRepeat -> conversation.sendMessage(request.prompt, emptyMap(), RepetitionPenaltyConfig(1.05f, null, null, 64), NoRepeatNgramConfig(5, 400))
                            else -> conversation.sendMessage(request.prompt)
                        }
                        message.contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }
                    }.onSuccess { if (cont.isActive) cont.resume(it) }.onFailure { if (cont.isActive) cont.resumeWithException(it) }
                }
            }
        } finally {
            runCatching { conversation.close() }
            idleClose = scope.launch { delay(IDLE_MS); release() }
        }
    }

    /** Whether the model in use is the one that answers from the user's data well. */
    suspend fun isAccurate(): Boolean = prefs.prefs.first().ai.localModel == LocalModel.ACCURATE.id

    /** Loads the model ahead of the first answer, which otherwise waits for it. */
    suspend fun warmUp() {
        if (!isReady()) return
        mutex.withLock {
            idleClose?.cancel()
            val file = store.file(prefs.prefs.first().ai.localModel)?.takeIf { it.isFile } ?: return
            runCatching { withContext(Dispatchers.IO) { engineFor(file) } }
            idleClose = scope.launch { delay(IDLE_MS); release() }
        }
    }

    private companion object { const val IDLE_MS = 180_000L }

    private fun engineFor(file: File): Engine {
        engine?.takeIf { loadedPath == file.absolutePath }?.let { return it }
        engine?.close()
        val e = Engine(EngineConfig(modelPath = file.absolutePath, backend = Backend.CPU()))
        e.initialize()
        engine = e
        loadedPath = file.absolutePath
        return e
    }

    /** Frees the model's memory (also before its file is deleted). */
    suspend fun release() = mutex.withLock {
        runCatching { engine?.close() }
        engine = null
        loadedPath = null
    }
}

/** The request as one prompt, for models without a schema parameter: an example shape beats a schema. */
fun AiRequest.plainPrompt(): String =
    if (example.isNotEmpty()) "$prompt\n\nReply with only this JSON, filled in:\n$example"
    else "$prompt\n\nAnswer with only a JSON object matching this JSON schema:\n$schema"
