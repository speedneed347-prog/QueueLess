package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.example.core.media.FirestorePhotoCodec
import com.example.core.media.PhotoFitMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FirestorePhotoCodecTest {

    private fun createSampleTransparentBitmap(width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.TRANSPARENT)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(33, 150, 243)
        }
        canvas.drawRect(width * 0.1f, height * 0.1f, width * 0.9f, height * 0.9f, paint)
        paint.color = Color.rgb(255, 193, 7)
        canvas.drawCircle(width * 0.5f, height * 0.5f, minOf(width, height) * 0.25f, paint)
        return bitmap
    }

    @Test
    fun convertBitmapForUpload_centerCropAndFitCanvas_stayWithinFirestoreLimit() {
        val largeBitmap = createSampleTransparentBitmap(1800, 1200)
        try {
            val cropped = FirestorePhotoCodec.convertBitmapForUpload(
                source = largeBitmap,
                maxDimensionPx = 640,
                maxBase64Chars = FirestorePhotoCodec.MAX_COVER_BASE64_CHARS,
                targetAspectRatio = 16f / 9f,
                fitMode = PhotoFitMode.CENTER_CROP,
                sourceFormatLabel = "PNG"
            )
            assertTrue("Base64 must not be blank", cropped.base64.isNotBlank())
            assertTrue(
                "Base64 must stay within MAX_COVER_BASE64_CHARS",
                cropped.base64.length <= FirestorePhotoCodec.MAX_COVER_BASE64_CHARS
            )
            assertTrue("Width must be <= 640", cropped.width <= 640)
            assertTrue("Height must be <= 360", cropped.height <= 360)
            assertEquals("PNG", cropped.sourceFormatLabel)
            assertEquals(1800, cropped.originalWidth)
            assertEquals(1200, cropped.originalHeight)
            assertNotNull(
                "Converted Base64 must decode back to ImageBitmap",
                FirestorePhotoCodec.decodeBase64ToImageBitmap(cropped.base64)
            )

            val fitted = FirestorePhotoCodec.convertBitmapForUpload(
                source = largeBitmap,
                maxDimensionPx = 520,
                maxBase64Chars = FirestorePhotoCodec.MAX_GALLERY_BASE64_CHARS,
                targetAspectRatio = 4f / 3f,
                fitMode = PhotoFitMode.FIT_CANVAS,
                sourceFormatLabel = "WEBP"
            )
            assertTrue("Fitted Base64 must not be blank", fitted.base64.isNotBlank())
            assertTrue(
                "Fitted Base64 must stay within MAX_GALLERY_BASE64_CHARS",
                fitted.base64.length <= FirestorePhotoCodec.MAX_GALLERY_BASE64_CHARS
            )
            assertTrue("Width must be <= 520", fitted.width <= 520)
            assertTrue("Height must be <= 390", fitted.height <= 390)
            val decodedBytes = Base64.decode(fitted.base64, Base64.DEFAULT)
            assertTrue("Decoded JPEG bytes must be non-empty", decodedBytes.isNotEmpty())
        } finally {
            largeBitmap.recycle()
        }
    }

    @Test
    fun convertUriForUpload_opensRealPngAndJpegFilesWithoutUnableToOpenError() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sourceBitmap = createSampleTransparentBitmap(1200, 900)
        val tempPng = File(context.cacheDir, "test_upload_sample.png")
        val tempJpg = File(context.cacheDir, "test_upload_sample.jpg")
        try {
            FileOutputStream(tempPng).use { out ->
                sourceBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            FileOutputStream(tempJpg).use { out ->
                sourceBitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }

            val pngResult = FirestorePhotoCodec.convertUriForUpload(
                context = context,
                uri = Uri.fromFile(tempPng),
                maxDimensionPx = 560,
                maxBase64Chars = FirestorePhotoCodec.MAX_SERVICE_BASE64_CHARS,
                targetAspectRatio = 4f / 3f,
                fitMode = PhotoFitMode.CENTER_CROP
            )
            assertTrue(
                "PNG URI conversion must succeed (error: ${pngResult.exceptionOrNull()?.message})",
                pngResult.isSuccess
            )
            val convertedPng = pngResult.getOrThrow()
            assertTrue(convertedPng.base64.isNotBlank())
            assertTrue(convertedPng.base64.length <= FirestorePhotoCodec.MAX_SERVICE_BASE64_CHARS)
            assertTrue(convertedPng.sizeKb >= 1)

            val jpgResult = FirestorePhotoCodec.convertUriForUpload(
                context = context,
                uri = Uri.fromFile(tempJpg),
                maxDimensionPx = 640,
                maxBase64Chars = FirestorePhotoCodec.MAX_COVER_BASE64_CHARS,
                targetAspectRatio = 16f / 9f,
                fitMode = PhotoFitMode.FIT_CANVAS
            )
            assertTrue(
                "JPEG URI conversion must succeed (error: ${jpgResult.exceptionOrNull()?.message})",
                jpgResult.isSuccess
            )
            val convertedJpg = jpgResult.getOrThrow()
            assertTrue(convertedJpg.base64.isNotBlank())
            assertTrue(convertedJpg.base64.length <= FirestorePhotoCodec.MAX_COVER_BASE64_CHARS)
        } finally {
            sourceBitmap.recycle()
            tempPng.delete()
            tempJpg.delete()
        }
    }
}
