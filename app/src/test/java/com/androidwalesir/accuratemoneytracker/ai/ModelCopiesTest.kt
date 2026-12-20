package com.androidwalesir.accuratemoneytracker.ai

import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelCopiesTest {
    @Test fun onlyRealModelsAreTaken() {
        assertTrue(ModelCopies.isModel("LITERTLM\u0001".toByteArray()))
        assertFalse("a picture", ModelCopies.isModel(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)))
        assertFalse(ModelCopies.isModel("LITE".toByteArray()))
    }

    @Test fun aCopyIsWholeAndChecked() = runBlocking {
        val data = ByteArray(20_000_000) { (it * 31).toByte() }
        val out = ByteArrayOutputStream(); val steps = mutableListOf<Long>()
        val sum = ModelCopies.copy(data.inputStream(), out) { steps += it }
        assertArrayEquals(data, out.toByteArray())
        assertEquals(MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }, sum)
        assertEquals("starts at 0 and only grows", steps.sorted(), steps)
    }

    /** A copy is recognised by its size, so no two models may share one. */
    @Test fun sizesTellTheModelsApart() = assertEquals(LocalModel.entries.size, LocalModel.entries.map { it.sizeBytes }.toSet().size)
}
