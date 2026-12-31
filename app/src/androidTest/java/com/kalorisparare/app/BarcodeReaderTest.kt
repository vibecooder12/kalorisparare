package com.kalorisparare.app

import android.graphics.BitmapFactory
import android.graphics.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kalorisparare.app.ui.productBarcodeReader
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BarcodeReaderTest {
    /** A frame taken from the camera: tilted, and with jagged edges that the reader only copes with when downscaling. */
    @Test fun readsATiltedBarcodeFromACameraFrame() {
        val frame = InstrumentationRegistry.getInstrumentation().context.assets.open("barcode_frame.png")
            .use(BitmapFactory::decodeStream)
        assertEquals(listOf("7311071330525"), productBarcodeReader().read(frame, Rect(), 0).map { it.text })
    }
}
