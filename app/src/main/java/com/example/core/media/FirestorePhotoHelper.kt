package com.example.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Compresses user-selected gallery photos into compact JPEG Base64 strings stored
 * directly inside Firebase Cloud Firestore (utilizing the 1 GiB free tier with zero
 * separate storage service and zero storage permissions via Android Photo Picker).
 */
object FirestorePhotoCodec {
    const val MAX_COVER_BASE64_CHARS = 140_000
    const val MAX_SERVICE_BASE64_CHARS = 140_000
    const val MAX_GALLERY_BASE64_CHARS = 110_000
    const val MAX_GALLERY_COUNT = 3

    private val bitmapCache = LruCache<Int, ImageBitmap>(48)

    suspend fun compressUriToBase64(
        context: Context,
        uri: Uri,
        maxDimensionPx: Int = 640,
        maxBase64Chars: Int = MAX_COVER_BASE64_CHARS
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: error("Unable to open selected image.")

            val origW = bounds.outWidth
            val origH = bounds.outHeight
            require(origW > 0 && origH > 0) { "Selected file is not a valid image." }

            var inSampleSize = 1
            while (max(origW / inSampleSize, origH / inSampleSize) > maxDimensionPx * 2) {
                inSampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: error("Failed to decode image.")

            val encoded = compressBitmapToBase64(decoded, maxDimensionPx, maxBase64Chars)
            decoded.recycle()
            encoded
        }
    }

    fun compressBitmapToBase64(
        source: Bitmap,
        maxDimensionPx: Int = 640,
        maxBase64Chars: Int = MAX_COVER_BASE64_CHARS
    ): String {
        var currentDim = maxDimensionPx
        var working = scaleDownIfNeeded(source, currentDim)
        try {
            val qualities = intArrayOf(74, 62, 50, 40, 30)
            var bestEncoded: String? = null
            repeat(3) { pass ->
                if (pass > 0) {
                    val prev = working
                    currentDim = (currentDim * 0.72f).roundToInt().coerceAtLeast(240)
                    working = scaleDownIfNeeded(source, currentDim)
                    if (prev !== source && prev !== working) prev.recycle()
                }
                for (quality in qualities) {
                    val baos = ByteArrayOutputStream()
                    working.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                    val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                    bestEncoded = encoded
                    if (encoded.length <= maxBase64Chars) {
                        return encoded
                    }
                }
            }
            val finalStr = bestEncoded ?: error("Could not compress image.")
            require(finalStr.length <= maxBase64Chars) {
                "Image is still too large after compression. Please pick a smaller photo."
            }
            return finalStr
        } finally {
            if (working !== source) {
                working.recycle()
            }
        }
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
 * Reusable zero-permission Photo Picker tile for selecting a single shop cover or service/item photo.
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isCompressing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isCompressing = true
            errorMessage = null
            scope.launch {
                val res = FirestorePhotoCodec.compressUriToBase64(
                    context = context,
                    uri = uri,
                    maxDimensionPx = maxDimensionPx,
                    maxBase64Chars = maxBase64Chars
                )
                isCompressing = false
                res.onSuccess { encoded ->
                    onPhotoChanged(encoded)
                }.onFailure { err ->
                    errorMessage = err.message ?: "Could not process photo."
                }
            }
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

            if (isCompressing) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(
                            if (isBn) "ফটো অপটিমাইজ হচ্ছে..." else "Optimizing photo for Firestore...",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            } else if (!photoBase64.isNullOrBlank()) {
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
                            pickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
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
                OutlinedButton(
                    onClick = {
                        pickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.fillMaxWidth().testTag("${testTagPrefix}_add")
                ) {
                    Icon(Icons.Rounded.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isBn) "গ্যালারি থেকে ফটো বেছে নিন" else "Pick Photo from Gallery")
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

/**
 * Multi-photo section for a Business: 1 Cover Photo + up to 3 Shop Gallery Photos stored directly in Firestore.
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isCompressingGallery by remember { mutableStateOf(false) }
    var galleryError by remember { mutableStateOf<String?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && galleryPhotosBase64.size < FirestorePhotoCodec.MAX_GALLERY_COUNT) {
            isCompressingGallery = true
            galleryError = null
            scope.launch {
                val res = FirestorePhotoCodec.compressUriToBase64(
                    context = context,
                    uri = uri,
                    maxDimensionPx = 520,
                    maxBase64Chars = FirestorePhotoCodec.MAX_GALLERY_BASE64_CHARS
                )
                isCompressingGallery = false
                res.onSuccess { encoded ->
                    onGalleryPhotosChanged((galleryPhotosBase64 + encoded).take(FirestorePhotoCodec.MAX_GALLERY_COUNT))
                }.onFailure { err ->
                    galleryError = err.message ?: "Failed to add gallery photo."
                }
            }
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
                        FilledTonalButton(
                            onClick = {
                                galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            enabled = !isCompressingGallery,
                            modifier = Modifier.testTag("add_gallery_photo_button")
                        ) {
                            if (isCompressingGallery) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (isBn) "যোগ" else "Add")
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

                if (!galleryError.isNullOrBlank()) {
                    Text(galleryError!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }

                if (showSaveButton && onSavePhotosClick != null) {
                    FilledTonalButton(
                        onClick = onSavePhotosClick,
                        enabled = isOnline && !isCompressingGallery,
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
