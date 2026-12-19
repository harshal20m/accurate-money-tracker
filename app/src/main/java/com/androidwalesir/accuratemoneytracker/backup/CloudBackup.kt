package com.androidwalesir.accuratemoneytracker.backup

import android.app.PendingIntent
import android.content.Context
import android.os.Build
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.androidwalesir.accuratemoneytracker.core.security.SecretBox
import com.androidwalesir.accuratemoneytracker.data.prefs.SetupItem
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.work.WorkScheduler
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/** What the flavor's Google authorization ([DriveAuthorizer]) gives back. */
sealed interface DriveToken {
    data class Ok(val token: String) : DriveToken
    /** The user has to pick an account or grant the scope: launch this, then pass the result to [DriveAuthorizer.fromIntent]. */
    data class NeedsConsent(val intent: PendingIntent) : DriveToken
    data class Failed(val message: String?) : DriveToken
}

/** Why the last scheduled backup didn't happen; shown in Settings. Stored by name: don't rename. */
enum class CloudError { NO_PASSWORD, SIGN_IN, NETWORK, DRIVE }

class DriveException(val code: Int, message: String) : IOException(message)

/** A backup file in the app data folder. */
data class RemoteBackup(val id: String, val name: String, val createdAt: Long, val size: Long, val device: String?)

/**
 * Google Drive REST v3, only the app data folder (`drive.appdata` scope): a hidden folder the user
 * can't browse and other apps can't read. Plain HTTPS, one call per step; [api] is swappable for tests.
 */
class DriveClient(private val api: String = "https://www.googleapis.com", private val timeoutMs: Int = 60_000) {
    private val json = Json { ignoreUnknownKeys = true }

    fun list(token: String): List<RemoteBackup> {
        val q = mapOf(
            "spaces" to "appDataFolder",
            "fields" to "files(id,name,size,createdTime,appProperties)",
            "orderBy" to "createdTime desc",
            "pageSize" to "100",
        ).entries.joinToString("&") { (k, v) -> "$k=" + URLEncoder.encode(v, "UTF-8").replace("+", "%20") }
        val body = request("GET", "$api/drive/v3/files?$q", token).text()
        return json.parseToJsonElement(body).jsonObject["files"]?.jsonArray.orEmpty().map { e ->
            val o = e.jsonObject
            val props = o["appProperties"] as? JsonObject
            RemoteBackup(
                id = o.str("id") ?: throw DriveException(0, "No id"),
                name = o.str("name").orEmpty(),
                createdAt = props?.str("createdAt")?.toLongOrNull()
                    ?: o.str("createdTime")?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: 0,
                size = o.str("size")?.toLongOrNull() ?: 0,
                device = props?.str("device"),
            )
        }.sortedByDescending { it.createdAt }
    }

    /** Resumable upload (no 5 MB limit): the first call sends the metadata, the second the bytes. */
    fun upload(token: String, name: String, bytes: ByteArray, props: Map<String, String>): String {
        val meta = buildJsonObject {
            put("name", name)
            putJsonArray("parents") { add(kotlinx.serialization.json.JsonPrimitive("appDataFolder")) }
            putJsonObject("appProperties") { props.forEach { (k, v) -> put(k, v) } }
        }.toString().toByteArray()
        val start = request(
            "POST", "$api/upload/drive/v3/files?uploadType=resumable&fields=id", token, meta, "application/json; charset=UTF-8",
            mapOf("X-Upload-Content-Type" to "application/octet-stream", "X-Upload-Content-Length" to bytes.size.toString()),
        )
        val location = start.getHeaderField("Location").also { start.disconnect() } ?: throw DriveException(0, "No upload URL")
        val body = request("PUT", location, token, bytes, "application/octet-stream").text()
        return json.parseToJsonElement(body).jsonObject.str("id") ?: throw DriveException(0, "No id")
    }

    fun download(token: String, id: String, maxBytes: Int): ByteArray {
        val c = request("GET", "$api/drive/v3/files/${URLEncoder.encode(id, "UTF-8")}?alt=media", token)
        return c.inputStream.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > maxBytes) throw DriveException(0, "File too large")
            }
            out.toByteArray()
        }.also { c.disconnect() }
    }

    /** The signed-in account's email, for Settings and for revoking access later. */
    fun email(token: String): String? =
        (json.parseToJsonElement(request("GET", "$api/drive/v3/about?fields=user(emailAddress)", token).text()).jsonObject["user"] as? JsonObject)
            ?.str("emailAddress")

    fun delete(token: String, id: String) {
        request("DELETE", "$api/drive/v3/files/${URLEncoder.encode(id, "UTF-8")}", token).disconnect()
    }

    private fun request(
        method: String, url: String, token: String, body: ByteArray? = null, type: String? = null,
        headers: Map<String, String> = emptyMap(),
    ): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = timeoutMs
        c.readTimeout = timeoutMs
        c.setRequestProperty("Authorization", "Bearer $token")
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", type)
            c.setFixedLengthStreamingMode(body.size)
            c.outputStream.use { it.write(body) }
        }
        val code = c.responseCode
        if (code !in 200..299) {
            // Drive's error JSON carries a message; never include the token or the payload.
            val msg = runCatching { c.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull()
                ?.let { runCatching { json.parseToJsonElement(it).jsonObject["error"]?.jsonObject?.str("message") }.getOrNull() }
            c.disconnect()
            throw DriveException(code, msg ?: "HTTP $code")
        }
        return c
    }

    private fun HttpURLConnection.text(): String = inputStream.bufferedReader().use { it.readText() }.also { disconnect() }

    private fun JsonObject.str(k: String) = (this[k] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
}

object CloudRetention {
    const val KEEP = 5

    /** The backups to delete after a new one is uploaded: all but the [keep] newest. */
    fun toDelete(files: List<RemoteBackup>, keep: Int = KEEP): List<RemoteBackup> =
        files.sortedByDescending { it.createdAt }.drop(keep)

    fun fileName(at: Long): String =
        "money-backup-" + DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH-mm-ss").withZone(ZoneOffset.UTC).format(Instant.ofEpochMilli(at)) + ".amtbackup"
}

/** The password for scheduled Drive backups, sealed with a Keystore key so the worker can run unattended. */
@Singleton
class CloudPassword @Inject constructor(@ApplicationContext context: Context) {
    private val box = SecretBox(context, "cloud_secret", "cloud_backup_password")
    fun save(password: CharArray) = box.save(String(password))
    fun load(): CharArray? = box.load()?.toCharArray()
    fun clear() = box.clear()
}

/**
 * Google Drive backup (play only; [available] is false in foss). Uploads the same encrypted archive as
 * a local backup, keeps the [CloudRetention.KEEP] newest, and restores through [BackupManager].
 */
@Singleton
class CloudBackupRepository @Inject constructor(
    private val auth: DriveAuthorizer,
    private val backup: BackupManager,
    private val password: CloudPassword,
    private val prefs: UserPrefsRepository,
    private val scheduler: WorkScheduler,
    private val clock: Clock,
) {
    private val drive = DriveClient()
    val available: Boolean get() = DriveAuthorizer.AVAILABLE

    suspend fun token(): DriveToken = auth.token()
    fun fromIntent(data: android.content.Intent?): DriveToken = auth.fromIntent(data)

    /** Turns scheduled backups on after one successful upload, so a bad setup fails while the user is watching. */
    suspend fun enable(token: DriveToken.Ok, pw: CharArray) {
        upload(token.token, pw)
        password.save(pw)
        val email = runCatching { io { drive.email(token.token) } }.getOrNull()
        prefs.setCloudBackup(true, email)
        reschedule()
    }

    suspend fun disable() {
        val account = prefs.prefs.first().cloud.account
        scheduler.setCloudBackup(false, weekly = false, wifiOnly = true)
        password.clear()
        prefs.setCloudBackup(false, null)
        runCatching { auth.revoke(account) }
    }

    suspend fun setSchedule(weekly: Boolean, wifiOnly: Boolean) {
        prefs.setCloudSchedule(weekly, wifiOnly)
        reschedule()
    }

    private suspend fun reschedule() {
        val c = prefs.prefs.first().cloud
        scheduler.setCloudBackup(c.enabled, c.weekly, c.wifiOnly)
    }

    /** "Back up now" with the saved password. */
    suspend fun backupNow(token: DriveToken.Ok) {
        val pw = password.load() ?: throw CloudFailure(CloudError.NO_PASSWORD)
        try {
            withRetry(token.token) { upload(it, pw) }
        } finally {
            pw.fill(' ')
        }
    }

    suspend fun list(token: DriveToken.Ok): List<RemoteBackup> = withRetry(token.token) { t -> io { drive.list(t) } }

    suspend fun download(token: DriveToken.Ok, id: String): ByteArray = withRetry(token.token) { t -> io { drive.download(t, id, MAX_BYTES) } }

    /** The worker's run: true = done (or nothing to do), false = try again later. */
    suspend fun runScheduled(): Boolean {
        val c = prefs.prefs.first().cloud
        if (!c.enabled) return true
        val pw = password.load() ?: return fail(CloudError.NO_PASSWORD, retry = false)
        try {
            return when (val t = auth.token()) {
                is DriveToken.Ok -> try {
                    withRetry(t.token) { upload(it, pw) }
                    true
                } catch (e: DriveException) {
                    fail(if (e.code == 401 || e.code == 403) CloudError.SIGN_IN else CloudError.DRIVE, retry = e.code >= 500 || e.code == 429)
                } catch (_: IOException) {
                    fail(CloudError.NETWORK, retry = true)
                }
                // Access was revoked or the account removed: only the user can fix it.
                is DriveToken.NeedsConsent -> fail(CloudError.SIGN_IN, retry = false)
                is DriveToken.Failed -> fail(CloudError.NETWORK, retry = true)
            }
        } finally {
            pw.fill(' ')
        }
    }

    private suspend fun fail(e: CloudError, retry: Boolean): Boolean {
        prefs.setCloudResult(null, e.name)
        return !retry
    }

    private suspend fun upload(token: String, pw: CharArray) {
        val bytes = backup.createBytes(pw)
        val at = clock.millis()
        io {
            drive.upload(token, CloudRetention.fileName(at), bytes, mapOf("createdAt" to at.toString(), "device" to Build.MODEL.take(60)))
            // Pruning is best effort: a failed delete only leaves an extra old copy.
            runCatching { CloudRetention.toDelete(drive.list(token)).forEach { drive.delete(token, it.id) } }
        }
        prefs.setCloudResult(at, null)
        prefs.markSetupDone(SetupItem.BACKUP)
    }

    /** An expired token answers 401: clear it from the cache and try once with a fresh one. */
    private suspend fun <T> withRetry(token: String, block: suspend (String) -> T): T = try {
        block(token)
    } catch (e: DriveException) {
        if (e.code != 401) throw e
        auth.clearToken(token)
        val fresh = auth.token() as? DriveToken.Ok ?: throw e
        block(fresh.token)
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    companion object {
        /** Same cap as a local backup file. */
        const val MAX_BYTES = 200 * 1024 * 1024
    }
}

class CloudFailure(val error: CloudError) : Exception(error.name)

@HiltWorker
class CloudBackupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repo: CloudBackupRepository,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        if (runCatching { repo.runScheduled() }.getOrDefault(false)) Result.success()
        else if (runAttemptCount < 3) Result.retry() else Result.success()
}
