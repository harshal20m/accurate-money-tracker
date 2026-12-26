package com.androidwalesir.accuratemoneytracker.domain

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class UpiTest {
    @Test fun ids() {
        for (ok in listOf("asha@upi", "asha.k-1@okhdfcbank", "9876543210@ybl", "a_b@paytm")) assertTrue(ok, Upi.isId(ok))
        for (no in listOf("", "asha", "asha@", "@upi", "asha@gmail.com", "asha @upi", "asha@upi&am=1", "a@b@c", "आशा@upi")) assertFalse(no, Upi.isId(no))
    }

    @Test fun theLinkHoldsWhomAndHowMuch() {
        assertEquals("upi://pay?pa=asha@upi&pn=Asha%20Rao&am=1200.00&cu=INR&tn=Dinner%2014%20Dec", Upi.link("asha@upi", " Asha Rao ", 120_000, "Dinner, 14 Dec!"))
        assertEquals("upi://pay?pa=asha@upi&pn=asha&am=0.05&cu=INR", Upi.link("asha@upi", "", 5, "—"))
        assertTrue("nothing can be added to it", Upi.link("asha@upi", "A&am=1", 100, "x&pa=evil@upi").let { it.count { c -> c == '&' } == 4 && "evil@" !in it })
        assertEquals("%E0%A4%9A%E0%A4%BE%E0%A4%AF", Upi.link("asha@upi", "A", 100, "चाय").substringAfter("tn="))
        assertThrows(IllegalArgumentException::class.java) { Upi.link("asha", "A", 100, "") }
        assertThrows(IllegalArgumentException::class.java) { Upi.link("asha@upi", "A", 0, "") }
    }

    @Test fun theCodeReadsBackTheSame() {
        for (text in listOf(Upi.link("asha@upi", "Asha", 120_000, "Dinner"), Upi.link("a.very.long.name.of.somebody@okhdfcbank", "आशा राव", 99_999_999_99, "रात का खाना 14 दिसंबर"))) {
            val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 600, 600)
            val px = IntArray(600 * 600) { if (m[it % 600, it / 600]) 0xff000000.toInt() else -1 }
            assertEquals(text, QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(600, 600, px)))).text)
        }
    }
}
