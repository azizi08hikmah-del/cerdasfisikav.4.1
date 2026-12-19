package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import com.example.sync.GoogleDriveMediaManager
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("CerdasFisika", appName)
  }

  @Test
  fun `compressBitmapBytesBounded scales large image and caps byte size`() {
    val bmp = Bitmap.createBitmap(2000, 1600, Bitmap.Config.ARGB_8888)
    val rawStream = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.PNG, 100, rawStream)
    val rawBytes = rawStream.toByteArray()
    bmp.recycle()

    val compressed = GoogleDriveMediaManager.compressBitmapBytesBounded(
      rawBytes = rawBytes,
      maxDim = 800,
      maxBytes = 90_000
    )
    assertNotNull(compressed)
    assertTrue(compressed!!.isNotEmpty())
    assertTrue(compressed.size <= 90_000)

    val decoded = BitmapFactory.decodeByteArray(compressed, 0, compressed.size)
    assertNotNull(decoded)
    assertTrue(decoded.width <= 800)
    assertTrue(decoded.height <= 800)
    decoded.recycle()
  }
}
