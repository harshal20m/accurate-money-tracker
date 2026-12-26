package com.androidwalesir.accuratemoneytracker.ui.feature.lending

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.graphics.scale
import com.androidwalesir.accuratemoneytracker.domain.Upi
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AskPictureTest {
    /** The whole picture as a friend's UPI app sees it, also after a chat app made it smaller. */
    @Test fun theCodeCanBeReadFromThePicture() {
        for (link in listOf(
            Upi.link("asha@upi", "Asha", 120_000, "Dinner"),
            Upi.link("a.very.long.name.of.somebody@okhdfcbank", "Somebody With A Long Name Of Forty Letter", 99_999_999, "रात का खाना और बहुत सारी चीज़ें दोस्तों के"),
        )) {
            val picture = AskPicture.draw("Pay Somebody With A Long Name Of Forty Letter", "₹9,99,999.99", "a.very.long.name.of.somebody@okhdfcbank", "Scan with any UPI app", link)
            assertEquals(link, read(picture))
            assertEquals(link, read(compressed(picture.scale(AskPicture.WIDTH * 2 / 3, AskPicture.HEIGHT * 2 / 3))))
        }
    }

    private fun compressed(b: Bitmap): Bitmap = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 60, it) }.toByteArray().let { BitmapFactory.decodeByteArray(it, 0, it.size) }

    private fun read(b: Bitmap): String {
        val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(b.width, b.height, px)))).text
    }
}
