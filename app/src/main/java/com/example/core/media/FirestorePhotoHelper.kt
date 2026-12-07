package com.example.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.LruCache
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class PhotoFitMode {
    ORIGINAL,
    CENTER_CROP,
    FIT_CANVAS
}

data class ConvertedPhoto(
    val base64: String,
    val width: Int,
    val height: Int,
    val sizeKb: Int,
    val originalWidth: Int,
    val originalHeight: Int,
    val sourceFormatLabel: String
)

/**
 * Universal image loader & JPEG Base64 converter for Firebase Cloud Firestore's 1 GiB free tier.
 * Accepts ANY image format supported by Android (JPEG, PNG, WEBP, HEIC/HEIF, AVIF, GIF, BMP)
 * and ANY resolution/size, safely downscales, flattens transparency onto white, applies optional
 * crop/fit framing, and guarantees output stays within Firestore size caps.
 */
object FirestorePhotoCodec {
    const val MAX_COVER_BASE64_CHARS = 140_000
    const val MAX_SERVICE_BASE64_CHARS = 140_000
    const val MAX_GALLERY_BASE64_CHARS = 110_000
    const val MAX_GALLERY_COUNT = 3

    private val bitmapCache = LruCache<Int, ImageBitmap>(48)

    suspend fun convertUriForUpload(
        context: Context,
        uri: Uri,
        maxDimensionPx: Int = 640,
        maxBase64Chars: Int = MAX_COVER_BASE64_CHARS,
        targetAspectRatio: Float? = null,
        fitMode: PhotoFitMode = PhotoFitMode.ORIGINAL
    ): Result<ConvertedPhoto> = withContext(Dispatchers.IO) {
        runCatching {
            val mimeRaw = runCatching { context.contentResolver.getType(uri) }.getOrNull()
            val formatLabel = mimeRaw
                ?.substringAfter('/', "")
                ?.uppercase()
                ?.takeIf { it.isNotBlank() && it != "*" }
                ?: "IMAGE"

            val (decoded, origW, origH) = decodeUriSafely(context, uri, maxDimensionPx)
            try {
                convertBitmapForUpload(
                    source = decoded,
                    maxDimensionPx = maxDimensionPx,
                    maxBase64Chars = maxBase64Chars,
                    targetAspectRatio = targetAspectRatio,
                    fitMode = fitMode,
                    originalWidth = origW,
                    originalHeight = origH,
                    sourceFormatLabel = formatLabel
                )
            } finally {
                if (!decoded.isRecycled) {
                    decoded.recycle()
                }
            }
        }
    }

    /**
     * Multi-stage universal URI decoder:
     * 1) Android 9+ ImageDecoder (supports HEIC/HEIF, AVIF, WebP, PNG, JPG, GIF, BMP + auto EXIF orientation + cloud Photos)
     * 2) ContentResolver openInputStream / openTypedAssetFileDescriptor / openFileDescriptor -> read bytes -> BitmapFactory
     */
    private fun decodeUriSafely(
        context: Context,
        uri: Uri,
        maxDimensionPx: Int
    ): Triple<Bitmap, Int, Int> {
        val resolver = context.contentResolver
        val decodeCap = (maxDimensionPx * 2).coerceIn(640, 1440)

        // Path 1: Modern ImageDecoder on Android 9+ (handles HEIC, AVIF, WebP, PNG, JPG, GIF + auto-rotation!)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            var origW = 0
            var origH = 0
            val decodedViaImageDecoder = runCatching {
                val source = ImageDecoder.createSource(resolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    origW = info.size.width.coerceAtLeast(1)
                    origH = info.size.height.coerceAtLeast(1)
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                    val longest = max(origW, origH)
                    if (longest > decodeCap) {
                        val scale = decodeCap.toFloat() / longest.toFloat()
                        val targetW = (origW * scale).roundToInt().coerceAtLeast(1)
                        val targetH = (origH * scale).roundToInt().coerceAtLeast(1)
                        decoder.setTargetSize(targetW, targetH)
                    }
                }
            }.getOrNull()

            if (decodedViaImageDecoder != null && decodedViaImageDecoder.width > 0 && decodedViaImageDecoder.height > 0) {
                return Triple(
                    decodedViaImageDecoder,
                    if (origW > 0) origW else decodedViaImageDecoder.width,
                    if (origH > 0) origH else decodedViaImageDecoder.height
                )
            }
        }

        // Path 2: Universal fallback — read raw bytes ONCE via inputStream, typed AFD, or PFD
        val rawBytes: ByteArray = readBytesFromUri(context, uri)
            ?: error("Could not read image data from selected file.")

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        val origW = bounds.outWidth
        val origH = bounds.outHeight
        require(origW > 0 && origH > 0) {
            "Unsupported image format or corrupted file."
        }

        var inSampleSize = 1
        while (max(origW / inSampleSize, origH / inSampleSize) > decodeCap) {
            inSampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: error("Failed to decode selected image.")

        return Triple(bmp, origW, origH)
    }

    private fun readBytesFromUri(context: Context, uri: Uri): ByteArray? {
        val resolver = context.contentResolver

        // Try 1: Standard openInputStream
        runCatching {
            resolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return it }

        // Try 2: Typed AssetFileDescriptor (handles virtual / cloud-backed files)
        runCatching {
            resolver.openTypedAssetFileDescriptor(uri, "image/*", null)?.use { afd ->
                afd.createInputStream().use { it.readBytes() }
            }
        }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return it }

        // Try 3: ParcelFileDescriptor
        runCatching {
            resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes() }
            }
        }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return it }

        return null
    }

    fun convertBitmapForUpload(
        source: Bitmap,
        maxDimensionPx: Int = 640,
        maxBase64Chars: Int = MAX_COVER_BASE64_CHARS,
        targetAspectRatio: Float? = null,
        fitMode: PhotoFitMode = PhotoFitMode.ORIGINAL,
        originalWidth: Int = source.width,
        originalHeight: Int = source.height,
        sourceFormatLabel: String = "IMAGE"
    ): ConvertedPhoto {
        val prepared = prepareFramedOpaqueBitmap(
            source = source,
            maxDimensionPx = maxDimensionPx,
            targetAspectRatio = targetAspectRatio,
            fitMode = fitMode
        )

        var currentDim = max(prepared.width, prepared.height)
        var working = prepared
        try {
            val qualities = intArrayOf(80, 70, 60, 50, 40, 32, 24)
            var bestEncoded: String? = null
            var finalW = working.width
            var finalH = working.height

            repeat(5) { pass ->
                if (pass > 0) {
                    val prev = working
                    currentDim = (currentDim * 0.74f).roundToInt().coerceAtLeast(180)
                    working = scaleDownIfNeeded(prepared, currentDim)
                    if (prev !== prepared && prev !== working) prev.recycle()
                }
                finalW = working.width
                finalH = working.height
                for (quality in qualities) {
                    val baos = ByteArrayOutputStream()
                    working.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                    val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                    bestEncoded = encoded
                    if (encoded.length <= maxBase64Chars) {
                        return ConvertedPhoto(
                            base64 = encoded,
                            width = finalW,
                            height = finalH,
                            sizeKb = approximateSizeKb(encoded),
                            originalWidth = originalWidth,
                            originalHeight = originalHeight,
                            sourceFormatLabel = sourceFormatLabel
                        )
                    }
                }
            }

            val finalStr = bestEncoded ?: error("Could not convert image.")
            require(finalStr.length <= maxBase64Chars) {
                "Photo could not be reduced below Firestore limit. Try cropping or another photo."
            }
            return ConvertedPhoto(
                base64 = finalStr,
                width = finalW,
                height = finalH,
                sizeKb = approximateSizeKb(finalStr),
                originalWidth = originalWidth,
                originalHeight = originalHeight,
                sourceFormatLabel = sourceFormatLabel
            )
        } finally {
            if (working !== prepared && !working.isRecycled) {
                working.recycle()
            }
            if (prepared !== source && !prepared.isRecycled) {
                prepared.recycle()
            }
        }
    }

    /**
     * Converts any bitmap (including transparent PNG/WebP/GIF or HARDWARE bitmaps) into a clean
     * white-backed opaque ARGB_8888 bitmap resized/framed cleanly for JPEG export.
     */
    private fun prepareFramedOpaqueBitmap(
        source: Bitmap,
        maxDimensionPx: Int,
        targetAspectRatio: Float?,
        fitMode: PhotoFitMode
    ): Bitmap {
        val safeSource = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && source.config == Bitmap.Config.HARDWARE) {
            source.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            source
        }

        val srcW = safeSource.width.coerceAtLeast(1)
        val srcH = safeSource.height.coerceAtLeast(1)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val result: Bitmap = if (targetAspectRatio == null || targetAspectRatio <= 0f || fitMode == PhotoFitMode.ORIGINAL) {
            val scale = min(1f, maxDimensionPx.toFloat() / max(srcW, srcH).toFloat())
            val outW = (srcW * scale).roundToInt().coerceAtLeast(1)
            val outH = (srcH * scale).roundToInt().coerceAtLeast(1)
            val canvasBmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(canvasBmp)
            canvas.drawColor(android.graphics.Color.WHITE)
            canvas.drawBitmap(safeSource, null, RectF(0f, 0f, outW.toFloat(), outH.toFloat()), paint)
            canvasBmp
        } else {
            val (outW, outH) = if (targetAspectRatio >= 1f) {
                maxDimensionPx to (maxDimensionPx / targetAspectRatio).roundToInt().coerceAtLeast(1)
            } else {
                (maxDimensionPx * targetAspectRatio).roundToInt().coerceAtLeast(1) to maxDimensionPx
            }
            val canvasBmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(canvasBmp)
            canvas.drawColor(android.graphics.Color.WHITE)

            if (fitMode == PhotoFitMode.CENTER_CROP) {
                val scale = max(outW.toFloat() / srcW.toFloat(), outH.toFloat() / srcH.toFloat())
                val drawnW = srcW * scale
                val drawnH = srcH * scale
                val left = (outW - drawnW) / 2f
                val top = (outH - drawnH) / 2f
                canvas.drawBitmap(
                    safeSource,
                    Rect(0, 0, srcW, srcH),
                    RectF(left, top, left + drawnW, top + drawnH),
                    paint
                )
            } else {
                // FIT_CANVAS: preserve entire image with subtle neutral framing, zero cropping
                canvas.drawColor(android.graphics.Color.rgb(245, 246, 248))
                val scale = min(outW.toFloat() / srcW.toFloat(), outH.toFloat() / srcH.toFloat())
                val drawnW = srcW * scale
                val drawnH = srcH * scale
                val left = (outW - drawnW) / 2f
                val top = (outH - drawnH) / 2f
                val matrix = Matrix().apply {
                    postScale(scale, scale)
                    postTranslate(left, top)
                }
                canvas.drawBitmap(safeSource, matrix, paint)
            }
            canvasBmp
        }

        if (safeSource !== source && !safeSource.isRecycled) {
            safeSource.recycle()
        }
        return result
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val longest = max(w, h)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val targetW = (w * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (h * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    fun decodeBase64ToImageBitmap(base64: String?): ImageBitmap? {
        if (base64.isNullOrBlank()) return null
        val key = base64.hashCode()
        bitmapCache.get(key)?.let { return it }
        return runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            val imageBitmap = bmp.asImageBitmap()
            bitmapCache.put(key, imageBitmap)
            imageBitmap
        }.getOrNull()
    }

    fun approximateSizeKb(base64: String?): Int {
        if (base64.isNullOrBlank()) return 0
        return ((base64.length * 3) / 4 / 1024).coerceAtLeast(1)
    }
}

@Composable
fun FirestoreBase64Image(
    base64: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val imageBitmap = remember(base64) {
        FirestorePhotoCodec.decodeBase64ToImageBitmap(base64)
    }
    if (imageBitmap != null) {
        Image(
            bitmap = imageBitmap,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    }
}

/**
 * Preview-before-upload confirmation dialog: automatically converts any format/size image
 * and shows the user exactly how it will appear before confirming upload.
 */
@Composable
fun PhotoPreviewConfirmDialog(
    sourceUri: Uri,
    title: String,
    isBn: Boolean,
    maxDimensionPx: Int,
    maxBase64Chars: Int,
    aspectRatio: Float,
    onPickAnother: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (ConvertedPhoto) -> Unit
) {
    val context = LocalContext.current
    var fitMode by remember(sourceUri) { mutableStateOf(PhotoFitMode.CENTER_CROP) }
    var isConverting by remember(sourceUri) { mutableStateOf(true) }
    var convertedPhoto by remember(sourceUri) { mutableStateOf<ConvertedPhoto?>(null) }
    var conversionError by remember(sourceUri) { mutableStateOf<String?>(null) }

    LaunchedEffect(sourceUri, fitMode) {
        isConverting = true
        conversionError = null
        val res = FirestorePhotoCodec.convertUriForUpload(
            context = context,
            uri = sourceUri,
            maxDimensionPx = maxDimensionPx,
            maxBase64Chars = maxBase64Chars,
            targetAspectRatio = aspectRatio,
            fitMode = fitMode
        )
        isConverting = false
        res.onSuccess { converted ->
            convertedPhoto = converted
        }.onFailure { err ->
            convertedPhoto = null
            conversionError = err.message ?: if (isBn) "ছবিটি কনভার্ট করা যায়নি।" else "Could not convert selected image."
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isBn) "ফটো প্রিভিউ ও কনভার্সন" else "Preview Photo Before Upload",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (isBn) {
                        "$title — আপলোডের পর গ্রাহকরা ঠিক এইভাবে দেখতে পাবেন:"
                    } else {
                        "$title — Here is how customers will see your converted photo:"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Live Framing Toggle (Crop Fill vs Fit Full Image)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilterChip(
                        selected = fitMode == PhotoFitMode.CENTER_CROP,
                        onClick = { fitMode = PhotoFitMode.CENTER_CROP },
                        leadingIcon = { Icon(Icons.Rounded.Crop, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(if (isBn) "ফুল ফ্রেম (Crop)" else "Fill Frame") },
                        modifier = Modifier.weight(1f).testTag("preview_mode_crop")
                    )
                    FilterChip(
                        selected = fitMode == PhotoFitMode.FIT_CANVAS,
                        onClick = { fitMode = PhotoFitMode.FIT_CANVAS },
                        leadingIcon = { Icon(Icons.Rounded.FitScreen, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(if (isBn) "সম্পূর্ণ ছবি (Fit)" else "Fit Full") },
                        modifier = Modifier.weight(1f).testTag("preview_mode_fit")
                    )
                }

                // Live Preview Box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(aspectRatio)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isConverting -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                                Text(
                                    if (isBn) "ছবি কনভার্ট ও অপটিমাইজ হচ্ছে..." else "Converting & optimizing photo...",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        convertedPhoto != null -> {
                            FirestoreBase64Image(
                                base64 = convertedPhoto!!.base64,
                                contentDescription = title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        else -> {
                            Text(
                                text = conversionError ?: if (isBn) "ছবি প্রিভিউ পাওয়া যায়নি।" else "Preview unavailable.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }

                // Conversion metadata badge
                convertedPhoto?.let { info ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (isBn) {
                                    "অটো-কনভার্ট সম্পন্ন: ${info.sourceFormatLabel} → JPEG • ${info.width}×${info.height} px • ${info.sizeKb} KB"
                                } else {
                                    "Auto-converted: ${info.sourceFormatLabel} → JPEG • ${info.width}×${info.height} px • ${info.sizeKb} KB"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = if (isBn) {
                                    "আসল সাইজ: ${info.originalWidth}×${info.originalHeight} px • ফায়ারস্টোরের জন্য প্রস্তুত ✓"
                                } else {
                                    "Original: ${info.originalWidth}×${info.originalHeight} px • Ready for Firestore ✓"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = onPickAnother,
                    modifier = Modifier.fillMaxWidth().testTag("preview_pick_another_button")
                ) {
                    Icon(Icons.Rounded.AddAPhoto, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isBn) "অন্য ছবি বাছুন" else "Choose Another Photo")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { convertedPhoto?.let(onConfirm) },
                enabled = !isConverting && convertedPhoto != null,
                modifier = Modifier.testTag("preview_confirm_upload_button")
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isBn) "এই ছবি ব্যবহার করুন" else "Use This Photo")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isBn) "বাতিল" else "Cancel")
            }
        }
    )
}

/**
 * Reusable zero-permission Photo Picker tile for selecting a single shop cover or service/item photo.
 * Always shows a live converted preview dialog before applying the photo.
 */
@Composable
fun SinglePhotoPickerCard(
    title: String,
    subtitle: String,
    photoBase64: String?,
    isBn: Boolean,
    maxDimensionPx: Int = 560,
    maxBase64Chars: Int = FirestorePhotoCodec.MAX_SERVICE_BASE64_CHARS,
    aspectRatio: Float = 16f / 9f,
    testTagPrefix: String = "photo_picker",
    onPhotoChanged: (String?) -> Unit
) {
    var pendingPreviewUri by remember { mutableStateOf<Uri?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingPreviewUri = uri
        }
    }

    val documentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingPreviewUri = uri
        }
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!photoBase64.isNullOrBlank()) {
                    Text(
                        text = "${FirestorePhotoCodec.approximateSizeKb(photoBase64)} KB",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (!photoBase64.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(aspectRatio)
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    FirestoreBase64Image(
                        base64 = photoBase64,
                        contentDescription = title,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(
                        onClick = {
                            galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.weight(1f).testTag("${testTagPrefix}_change")
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isBn) "পরিবর্তন" else "Change Photo")
                    }
                    OutlinedButton(
                        onClick = { onPhotoChanged(null) },
                        modifier = Modifier.testTag("${testTagPrefix}_remove")
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isBn) "মুছুন" else "Remove")
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.weight(1f).testTag("${testTagPrefix}_add")
                    ) {
                        Icon(Icons.Rounded.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isBn) "গ্যালারি" else "Gallery", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { documentLauncher.launch(arrayOf("image/*")) },
                        modifier = Modifier.testTag("${testTagPrefix}_files")
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isBn) "ফাইল" else "Files")
                    }
                }
                Text(
                    text = if (isBn) {
                        "যেকোনো ফরম্যাট ও সাইজের ছবি অটো-কনভার্ট হয়ে প্রিভিউ দেখাবে"
                    } else {
                        "Any format & size supported — auto-converted with live preview"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    pendingPreviewUri?.let { uri ->
        PhotoPreviewConfirmDialog(
            sourceUri = uri,
            title = title,
            isBn = isBn,
            maxDimensionPx = maxDimensionPx,
            maxBase64Chars = maxBase64Chars,
            aspectRatio = aspectRatio,
            onPickAnother = {
                pendingPreviewUri = null
                galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onDismiss = { pendingPreviewUri = null },
            onConfirm = { converted ->
                onPhotoChanged(converted.base64)
                pendingPreviewUri = null
            }
        )
    }
}

/**
 * Multi-photo section for a Business: 1 Cover Photo + up to 3 Shop Gallery Photos stored directly in Firestore.
 * Every selected photo opens the live preview & auto-conversion dialog before being added.
 */
@Composable
fun ShopPhotosEditorSection(
    coverPhotoBase64: String?,
    galleryPhotosBase64: List<String>,
    isBn: Boolean,
    isOnline: Boolean = true,
    showSaveButton: Boolean = false,
    onCoverPhotoChanged: (String?) -> Unit,
    onGalleryPhotosChanged: (List<String>) -> Unit,
    onSavePhotosClick: (() -> Unit)? = null
) {
    var pendingGalleryUri by remember { mutableStateOf<Uri?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && galleryPhotosBase64.size < FirestorePhotoCodec.MAX_GALLERY_COUNT) {
            pendingGalleryUri = uri
        }
    }

    val documentGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && galleryPhotosBase64.size < FirestorePhotoCodec.MAX_GALLERY_COUNT) {
            pendingGalleryUri = uri
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        SinglePhotoPickerCard(
            title = if (isBn) "দোকানের প্রধান ফটো (Cover Photo)" else "Shop Cover Photo",
            subtitle = if (isBn) "গ্রাহকরা লিস্টে ও প্রোফাইলের শুরুতে এই ছবিটি দেখবেন" else "Shown on discovery cards & top of your shop page",
            photoBase64 = coverPhotoBase64,
            isBn = isBn,
            maxDimensionPx = 640,
            maxBase64Chars = FirestorePhotoCodec.MAX_COVER_BASE64_CHARS,
            aspectRatio = 16f / 9f,
            testTagPrefix = "shop_cover_photo",
            onPhotoChanged = onCoverPhotoChanged
        )

        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (isBn) "দোকানের আরও ছবি (${galleryPhotosBase64.size}/${FirestorePhotoCodec.MAX_GALLERY_COUNT})"
                            else "Shop Gallery Photos (${galleryPhotosBase64.size}/${FirestorePhotoCodec.MAX_GALLERY_COUNT})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            if (isBn) "দোকানের ভেতর-বাইরের ছবি যোগ করুন (ফায়ারস্টোরে সরাসরি সেভ হবে)"
                            else "Add up to 3 interior/exterior photos (stored directly in Firestore)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (galleryPhotosBase64.size < FirestorePhotoCodec.MAX_GALLERY_COUNT) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilledTonalButton(
                                onClick = {
                                    galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                modifier = Modifier.testTag("add_gallery_photo_button")
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (isBn) "যোগ" else "Add")
                            }
                            IconButton(
                                onClick = { documentGalleryLauncher.launch(arrayOf("image/*")) },
                                modifier = Modifier.testTag("add_gallery_photo_file_button")
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = "Pick from files")
                            }
                        }
                    }
                }

                if (galleryPhotosBase64.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        itemsIndexed(galleryPhotosBase64) { idx, photo ->
                            Box(
                                modifier = Modifier
                                    .size(96.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            ) {
                                FirestoreBase64Image(
                                    base64 = photo,
                                    contentDescription = "Shop gallery photo ${idx + 1}",
                                    modifier = Modifier.fillMaxSize()
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.65f),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(26.dp)
                                        .clickable {
                                            onGalleryPhotosChanged(galleryPhotosBase64.filterIndexed { i, _ -> i != idx })
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Remove gallery photo",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (showSaveButton && onSavePhotosClick != null) {
                    FilledTonalButton(
                        onClick = onSavePhotosClick,
                        enabled = isOnline,
                        modifier = Modifier.fillMaxWidth().testTag("save_shop_photos_button")
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isBn) "দোকানের ফটো সংরক্ষণ করুন" else "Save Shop Photos")
                    }
                }
            }
        }
    }

    pendingGalleryUri?.let { uri ->
        PhotoPreviewConfirmDialog(
            sourceUri = uri,
            title = if (isBn) "দোকানের গ্যালারি ফটো" else "Shop Gallery Photo",
            isBn = isBn,
            maxDimensionPx = 520,
            maxBase64Chars = FirestorePhotoCodec.MAX_GALLERY_BASE64_CHARS,
            aspectRatio = 4f / 3f,
            onPickAnother = {
                pendingGalleryUri = null
                galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onDismiss = { pendingGalleryUri = null },
            onConfirm = { converted ->
                onGalleryPhotosChanged((galleryPhotosBase64 + converted.base64).take(FirestorePhotoCodec.MAX_GALLERY_COUNT))
                pendingGalleryUri = null
            }
        )
    }
}

/**
 * Full-screen photo preview dialog so customers can tap any shop or service photo for a clear view.
 */
@Composable
fun FullScreenPhotoViewerDialog(
    photosBase64: List<String>,
    initialIndex: Int = 0,
    title: String,
    caption: String? = null,
    onDismiss: () -> Unit
) {
    if (photosBase64.isEmpty()) return
    var currentIndex by remember(photosBase64, initialIndex) {
        mutableIntStateOf(initialIndex.coerceIn(0, photosBase64.lastIndex))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color.Black.copy(alpha = 0.94f),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                FirestoreBase64Image(
                    base64 = photosBase64[currentIndex],
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = 72.dp, horizontal = 12.dp)
                )

                // Top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 12.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (photosBase64.size > 1) {
                            Text(
                                text = "${currentIndex + 1} / ${photosBase64.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.75f)
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close viewer", tint = Color.White)
                    }
                }

                // Bottom caption & prev/next controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!caption.isNullOrBlank()) {
                        Text(
                            text = caption,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.92f)
                        )
                    }
                    if (photosBase64.size > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = { currentIndex = (currentIndex - 1 + photosBase64.size) % photosBase64.size }
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Previous photo", tint = Color.White)
                            }
                            IconButton(
                                onClick = { currentIndex = (currentIndex + 1) % photosBase64.size }
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Next photo", tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}
