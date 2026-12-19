package com.androidwalesir.accuratemoneytracker.backup

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress

/** Drive REST calls against a local server that behaves like the parts of Drive v3 we use. */
class CloudBackupTest {
    private lateinit var server: HttpServer
    private lateinit var api: String
    private val files = linkedMapOf<String, Pair<String, ByteArray>>() // id -> (metadata json, bytes)
    private val auth = mutableListOf<String?>()
    private var pendingMeta: String? = null
    private var nextId = 1

    @Before fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        api = "http://127.0.0.1:${server.address.port}"
        server.createContext("/") { ex -> handle(ex) }
        server.start()
    }

    @After fun tearDown() = server.stop(0)

    private fun handle(ex: HttpExchange) {
        auth += ex.requestHeaders.getFirst("Authorization")
        val path = ex.requestURI.path
        val body = ex.requestBody.readBytes()
        fun reply(code: Int, text: String = "", headers: Map<String, String> = emptyMap()) {
            headers.forEach { (k, v) -> ex.responseHeaders.add(k, v) }
            val b = text.toByteArray()
            ex.sendResponseHeaders(code, if (b.isEmpty()) -1 else b.size.toLong())
            if (b.isNotEmpty()) ex.responseBody.use { it.write(b) } else ex.close()
        }
        if (ex.requestHeaders.getFirst("Authorization") != "Bearer good") {
            return reply(401, """{"error":{"code":401,"message":"Invalid Credentials"}}""")
        }
        when {
            ex.requestMethod == "POST" && path == "/upload/drive/v3/files" -> {
                assertEquals("resumable", query(ex)["uploadType"])
                assertEquals("application/octet-stream", ex.requestHeaders.getFirst("X-Upload-Content-Type"))
                pendingMeta = String(body)
                reply(200, headers = mapOf("Location" to "$api/upload/session/1"))
            }
            ex.requestMethod == "PUT" && path == "/upload/session/1" -> {
                val id = "f${nextId++}"
                files[id] = pendingMeta!! to body
                reply(200, """{"id":"$id"}""")
            }
            ex.requestMethod == "GET" && path == "/drive/v3/files" -> {
                assertEquals("appDataFolder", query(ex)["spaces"])
                val list = files.entries.joinToString(",") { (id, v) ->
                    val meta = Json.parseToJsonElement(v.first).jsonObject
                    """{"id":"$id","name":${meta["name"]},"size":"${v.second.size}","createdTime":"2026-12-19T10:00:00Z","appProperties":${meta["appProperties"]}}"""
                }
                reply(200, """{"files":[$list]}""")
            }
            ex.requestMethod == "GET" && path.startsWith("/drive/v3/files/") -> {
                val f = files[path.substringAfterLast('/')] ?: return reply(404, """{"error":{"message":"File not found"}}""")
                assertEquals("media", query(ex)["alt"])
                ex.sendResponseHeaders(200, f.second.size.toLong()); ex.responseBody.use { it.write(f.second) }
            }
            ex.requestMethod == "DELETE" && path.startsWith("/drive/v3/files/") -> {
                files.remove(path.substringAfterLast('/')); reply(204)
            }
            path == "/drive/v3/about" -> reply(200, """{"user":{"emailAddress":"me@example.com"}}""")
            else -> reply(404)
        }
    }

    private fun query(ex: HttpExchange): Map<String, String> =
        ex.requestURI.query.orEmpty().split('&').filter { it.contains('=') }
            .associate { it.substringBefore('=') to java.net.URLDecoder.decode(it.substringAfter('='), "UTF-8") }

    @Test fun uploadListDownloadDeleteInTheAppDataFolder() {
        val drive = DriveClient(api)
        val bytes = ByteArray(300_000) { (it % 251).toByte() }
        val id = drive.upload("good", "money-backup-x.amtbackup", bytes, mapOf("createdAt" to "1000", "device" to "Pixel"))

        val meta = Json.parseToJsonElement(files.getValue(id).first).jsonObject
        assertEquals("appDataFolder", meta["parents"]!!.jsonArray.single().jsonPrimitive.content)
        assertEquals("Pixel", meta["appProperties"]!!.jsonObject["device"]!!.jsonPrimitive.content)

        drive.upload("good", "money-backup-y.amtbackup", byteArrayOf(1, 2, 3), mapOf("createdAt" to "2000"))
        val list = drive.list("good")
        assertEquals(listOf(2000L, 1000L), list.map { it.createdAt }) // newest first, from appProperties
        assertEquals(300_000L, list[1].size)
        assertEquals("Pixel", list[1].device)
        assertNull(list[0].device)

        assertArrayEquals(bytes, drive.download("good", id, 1_000_000))
        try {
            drive.download("good", id, 1_000); fail()
        } catch (e: DriveException) {
            assertTrue(e.message!!.contains("large"))
        }
        assertEquals("me@example.com", drive.email("good"))

        drive.delete("good", id)
        assertEquals(1, drive.list("good").size)
        assertTrue(auth.all { it == "Bearer good" })
    }

    @Test fun driveErrorsCarryTheCodeAndMessageButNotTheToken() {
        try {
            DriveClient(api).list("expired"); fail()
        } catch (e: DriveException) {
            assertEquals(401, e.code)
            assertEquals("Invalid Credentials", e.message)
        }
        try {
            DriveClient(api).download("good", "missing", 10); fail()
        } catch (e: DriveException) {
            assertEquals(404, e.code)
            assertEquals("File not found", e.message)
        }
    }

    @Test fun retentionKeepsTheFiveNewest() {
        val files = (1..8).map { RemoteBackup("id$it", "n", createdAt = it * 1000L, size = 1, device = null) }.shuffled()
        assertEquals(listOf("id3", "id2", "id1"), CloudRetention.toDelete(files).map { it.id })
        assertTrue(CloudRetention.toDelete(files.take(5)).isEmpty())
        assertEquals("money-backup-2026-12-19T10-05-30.amtbackup", CloudRetention.fileName(java.time.Instant.parse("2026-12-19T10:05:30Z").toEpochMilli()))
    }
}
