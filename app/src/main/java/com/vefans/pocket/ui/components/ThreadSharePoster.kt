package com.vefans.pocket.ui.components

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.vefans.pocket.ui.theme.VefansTheme
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

data class ThreadSharePosterData(
    val tid: String,
    val title: String,
    val forumName: String,
    val author: String,
    val postTime: String,
    val coverImageUrl: String?,
    val shareUrl: String
)

data class RecognizedThreadResult(
    val tid: String,
    val source: String
)

private val TID_QUERY_REGEX = Regex("""(?:[?&]|^|\b)tid\s*[=:\s]\s*(\d{3,9})\b""", RegexOption.IGNORE_CASE)
private val THREAD_STATIC_REGEX = Regex("""thread-(\d{3,9})-\d+""", RegexOption.IGNORE_CASE)

internal fun extractTidFromRecognizedText(raw: String): String? {
    if (raw.isBlank()) return null
    val normalized = raw
        .replace('\n', ' ')
        .replace('\r', ' ')
        .replace("tid =", "tid=", ignoreCase = true)
        .replace("tid：", "tid=", ignoreCase = true)
        .replace("tid:", "tid=", ignoreCase = true)
    TID_QUERY_REGEX.find(normalized)?.groupValues?.getOrNull(1)?.let { return it }
    THREAD_STATIC_REGEX.find(normalized)?.groupValues?.getOrNull(1)?.let { return it }
    return null
}

@Composable
fun ThreadSharePosterDialog(
    data: ThreadSharePosterData,
    onDismiss: () -> Unit
) {
    val colors = VefansTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var posterBitmap by remember(data.tid, data.coverImageUrl) { mutableStateOf<Bitmap?>(null) }
    var isGenerating by remember(data.tid, data.coverImageUrl) { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(data.tid, data.coverImageUrl) {
        isGenerating = true
        posterBitmap = withContext(Dispatchers.IO) {
            runCatching { generateThreadShareBitmap(context, data) }.getOrNull()
        }
        isGenerating = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.surface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "分享为图片",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.inkPrimary
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "关闭",
                            tint = colors.inkSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 240.dp, max = 460.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceRaised),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = posterBitmap
                    when {
                        isGenerating -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(26.dp),
                                    strokeWidth = 2.2.dp,
                                    color = colors.primary
                                )
                                Text(
                                    text = "正在生成分享图片...",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.inkMuted
                                )
                            }
                        }
                        bmp != null -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "帖子分享图片预览",
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        else -> {
                            Text(
                                text = "图片生成失败，请重试",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.danger
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VefansPrimaryButton(
                        text = "保存 PNG 图片",
                        loading = isSaving,
                        enabled = posterBitmap != null && !isGenerating,
                        onClick = {
                            val bmp = posterBitmap ?: return@VefansPrimaryButton
                            scope.launch {
                                isSaving = true
                                val res = withContext(Dispatchers.IO) {
                                    savePosterToGallery(context, bmp, data.tid)
                                }
                                isSaving = false
                                res.onSuccess {
                                    Toast.makeText(context, "已保存至系统相册 Pictures/VefansPocket", Toast.LENGTH_SHORT).show()
                                }.onFailure { err ->
                                    Toast.makeText(context, err.message ?: "保存失败", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    VefansSecondaryButton(
                        text = "分享",
                        leadingIcon = Icons.Outlined.Share,
                        enabled = posterBitmap != null && !isGenerating,
                        onClick = {
                            val bmp = posterBitmap ?: return@VefansSecondaryButton
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    sharePosterViaIntent(context, bmp, data.tid)
                                }
                                res.onFailure { err ->
                                    Toast.makeText(context, err.message ?: "无法分享图片", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

suspend fun generateThreadShareBitmap(
    context: Context,
    data: ThreadSharePosterData
): Bitmap {
    val coverBitmap: Bitmap? = data.coverImageUrl?.takeIf { it.isNotBlank() }?.let { url ->
        runCatching {
            val req = ImageRequest.Builder(context)
                .data(url)
                .allowHardware(false)
                .size(1080, 1080)
                .build()
            val result = Coil.imageLoader(context).execute(req)
            if (result is SuccessResult) {
                (result.drawable as? BitmapDrawable)?.bitmap
            } else null
        }.getOrNull()
    }

    val width = 1080
    val cardMargin = 44f
    val cardWidth = width - cardMargin * 2
    val innerPad = 52f
    val contentWidth = (cardWidth - innerPad * 2).toInt()
    val heroHeight = if (coverBitmap != null) 620f else 240f

    val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#111827")
        textSize = 46f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val titleLayout = StaticLayout.Builder
        .obtain(data.title.ifBlank { "帖子 #${data.tid}" }, 0, data.title.ifBlank { "帖子 #${data.tid}" }.length, titlePaint, contentWidth)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(12f, 1.0f)
        .setMaxLines(3)
        .setEllipsize(TextUtils.TruncateAt.END)
        .build()

    val metaHeight = 52f
    val footerHeight = 250f
    val bodyPaddingTop = 44f
    val bodyPaddingBottom = 40f
    val badgeRowHeight = if (data.forumName.isNotBlank()) 56f else 0f
    val cardHeight = heroHeight + bodyPaddingTop + badgeRowHeight + titleLayout.height + 28f + metaHeight + 36f + footerHeight + bodyPaddingBottom
    val totalHeight = (cardHeight + cardMargin * 2).toInt()

    val output = Bitmap.createBitmap(width, totalHeight, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)

    // Clean studio backdrop
    canvas.drawColor(AndroidColor.parseColor("#F3F5F8"))

    val cardRect = RectF(cardMargin, cardMargin, width - cardMargin, totalHeight - cardMargin)
    val cardRadius = 32f

    // Crisp white main poster card
    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawRoundRect(cardRect, cardRadius, cardRadius, cardPaint)

    // Clip inside card for top hero image/header
    val clipPath = Path().apply { addRoundRect(cardRect, cardRadius, cardRadius, Path.Direction.CW) }
    val saveCount = canvas.save()
    canvas.clipPath(clipPath)

    val heroRect = RectF(cardRect.left, cardRect.top, cardRect.right, cardRect.top + heroHeight)
    if (coverBitmap != null && coverBitmap.width > 0 && coverBitmap.height > 0) {
        val srcRatio = coverBitmap.width.toFloat() / coverBitmap.height.toFloat()
        val dstRatio = heroRect.width() / heroRect.height()
        val srcRect = if (srcRatio > dstRatio) {
            val newW = (coverBitmap.height * dstRatio).toInt().coerceAtLeast(1)
            val left = (coverBitmap.width - newW) / 2
            Rect(left, 0, left + newW, coverBitmap.height)
        } else {
            val newH = (coverBitmap.width / dstRatio).toInt().coerceAtLeast(1)
            val top = (coverBitmap.height - newH) / 2
            Rect(0, top, coverBitmap.width, top + newH)
        }
        val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(coverBitmap, srcRect, heroRect, imgPaint)
    } else {
        // Deep Vefans forest green header when post has no cover photo
        val headerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#14532D")
        }
        canvas.drawRect(heroRect, headerBg)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            textSize = 56f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val brandSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.argb(200, 255, 255, 255)
            textSize = 28f
        }
        canvas.drawText("掌上Vefans", cardRect.left + innerPad, cardRect.top + 118f, brandPaint)
        canvas.drawText("模载联合支援站 · 社区好帖分享", cardRect.left + innerPad, cardRect.top + 172f, brandSubPaint)
    }
    canvas.restoreToCount(saveCount)

    // Subtle 1px hairline border around card
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#E2E7EE")
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }
    canvas.drawRoundRect(cardRect, cardRadius, cardRadius, borderPaint)

    // Body content
    var cursorY = cardRect.top + heroHeight + bodyPaddingTop
    val contentLeft = cardRect.left + innerPad

    if (data.forumName.isNotBlank()) {
        val badgeText = data.forumName
        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#C81E3A")
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val badgeW = badgeTextPaint.measureText(badgeText) + 34f
        val badgeRect = RectF(contentLeft, cursorY, contentLeft + badgeW, cursorY + 42f)
        val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#FDECEF")
        }
        canvas.drawRoundRect(badgeRect, 10f, 10f, badgeBg)
        canvas.drawText(badgeText, contentLeft + 17f, cursorY + 30f, badgeTextPaint)
        cursorY += badgeRowHeight
    }

    // Thread title
    canvas.save()
    canvas.translate(contentLeft, cursorY)
    titleLayout.draw(canvas)
    canvas.restore()
    cursorY += titleLayout.height + 28f

    // Author & date line
    val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#5C6676")
        textSize = 29f
    }
    val metaText = buildString {
        if (data.author.isNotBlank()) append("楼主：${data.author}")
        if (data.postTime.isNotBlank()) {
            if (isNotEmpty()) append("  ·  ")
            append(data.postTime)
        }
    }
    canvas.drawText(metaText, contentLeft, cursorY + 30f, metaPaint)
    cursorY += metaHeight + 36f

    // Divider hairline
    val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#E8ECF1")
        strokeWidth = 2f
    }
    canvas.drawLine(contentLeft, cursorY, cardRect.right - innerPad, cursorY, divPaint)
    cursorY += 36f

    // Footer: left info + right QR code
    val qrSize = 188
    val qrLeft = cardRect.right - innerPad - qrSize
    val qrTop = cursorY + 6f
    val qrBitmap = createQrBitmap(data.shareUrl, qrSize)
    if (qrBitmap != null) {
        val qrFrame = RectF(qrLeft - 10f, qrTop - 10f, qrLeft + qrSize + 10f, qrTop + qrSize + 10f)
        canvas.drawRoundRect(qrFrame, 16f, 16f, cardPaint)
        canvas.drawRoundRect(qrFrame, 16f, 16f, borderPaint)
        canvas.drawBitmap(qrBitmap, qrLeft, qrTop, null)
    }

    val footerMaxW = (qrLeft - 32f - contentLeft).toInt().coerceAtLeast(240)
    val appTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#111827")
        textSize = 34f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#6B7280")
        textSize = 25f
    }
    val urlPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#4B5563")
        textSize = 23f
        typeface = Typeface.MONOSPACE
    }

    canvas.drawText("掌上Vefans · 分享好帖", contentLeft, cursorY + 42f, appTitlePaint)
    canvas.drawText("在首页右上角「识图」选择此图直达原帖", contentLeft, cursorY + 88f, hintPaint)

    val urlLayout = StaticLayout.Builder
        .obtain(data.shareUrl, 0, data.shareUrl.length, urlPaint, footerMaxW)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(6f, 1.0f)
        .setMaxLines(2)
        .setEllipsize(TextUtils.TruncateAt.END)
        .build()
    canvas.save()
    canvas.translate(contentLeft, cursorY + 118f)
    urlLayout.draw(canvas)
    canvas.restore()

    return output
}

private fun createQrBitmap(content: String, sizePx: Int): Bitmap? = runCatching {
    val hints = mapOf(
        EncodeHintType.CHARACTER_SET to "UTF-8",
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        EncodeHintType.MARGIN to 1
    )
    val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
    val pixels = IntArray(sizePx * sizePx)
    val dark = AndroidColor.parseColor("#111827")
    for (y in 0 until sizePx) {
        val offset = y * sizePx
        for (x in 0 until sizePx) {
            pixels[offset + x] = if (matrix[x, y]) dark else AndroidColor.WHITE
        }
    }
    Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
    }
}.getOrNull()

fun savePosterToGallery(context: Context, bitmap: Bitmap, tid: String): Result<String> = runCatching {
    val fileName = "Vefans_tid${tid}_${System.currentTimeMillis()}.png"
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/VefansPocket")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("无法创建相册文件")
        resolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        } ?: error("无法写入相册文件")
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        fileName
    } else {
        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "VefansPocket")
        dir.mkdirs()
        val file = File(dir, fileName)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        file.absolutePath
    }
}

fun sharePosterViaIntent(context: Context, bitmap: Bitmap, tid: String): Result<Unit> = runCatching {
    val dir = File(context.cacheDir, "share").apply { mkdirs() }
    val file = File(dir, "vefans_tid_${tid}.png")
    FileOutputStream(file).use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(intent, "分享帖子图片").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
}

/**
 * Recognizes a Vefans thread ID from a gallery image:
 * 1) Fast ZXing QR decode (full image + bottom-right quadrant crop) for app-generated posters.
 * 2) Offline ML Kit Latin OCR fallback for desktop website share cards (e.g. "viewthread.php?tid=256607").
 */
suspend fun recognizeThreadTidFromImageUri(
    context: Context,
    uri: Uri
): RecognizedThreadResult? = withContext(Dispatchers.IO) {
    val bitmap = decodeScaledBitmap(context, uri, maxDim = 1600) ?: return@withContext null
    try {
        // 1. Try ZXing QR decode on full image
        decodeQrFromBitmap(bitmap)?.let { qrText ->
            extractTidFromRecognizedText(qrText)?.let { tid ->
                return@withContext RecognizedThreadResult(tid = tid, source = "二维码")
            }
        }
        // 1b. Try bottom-right crop where share-poster QR lives (helps on tall screenshots)
        if (bitmap.width >= 300 && bitmap.height >= 300) {
            val cropW = (bitmap.width * 0.55f).toInt().coerceAtLeast(100)
            val cropH = (bitmap.height * 0.45f).toInt().coerceAtLeast(100)
            val crop = Bitmap.createBitmap(
                bitmap,
                (bitmap.width - cropW).coerceAtLeast(0),
                (bitmap.height - cropH).coerceAtLeast(0),
                cropW,
                cropH
            )
            try {
                decodeQrFromBitmap(crop)?.let { qrText ->
                    extractTidFromRecognizedText(qrText)?.let { tid ->
                        return@withContext RecognizedThreadResult(tid = tid, source = "二维码")
                    }
                }
            } finally {
                crop.recycle()
            }
        }

        // 2. Fallback: offline ML Kit Latin OCR (handles desktop web share cards without QR)
        val ocrText = runOfflineLatinOcr(bitmap)
        if (!ocrText.isNullOrBlank()) {
            extractTidFromRecognizedText(ocrText)?.let { tid ->
                return@withContext RecognizedThreadResult(tid = tid, source = "文字链接")
            }
        }
        null
    } finally {
        bitmap.recycle()
    }
}

private fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    var sample = 1
    while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
        sample *= 2
    }
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
}.getOrNull()

private fun decodeQrFromBitmap(bitmap: Bitmap): String? = runCatching {
    val w = bitmap.width
    val h = bitmap.height
    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    val source = RGBLuminanceSource(w, h, pixels)
    val binary = BinaryBitmap(HybridBinarizer(source))
    val hints = mapOf(
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)
    )
    MultiFormatReader().decode(binary, hints).text
}.getOrNull()

private suspend fun runOfflineLatinOcr(bitmap: Bitmap): String? = suspendCancellableCoroutine { cont ->
    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    val image = InputImage.fromBitmap(bitmap, 0)
    recognizer.process(image)
        .addOnSuccessListener { result ->
            recognizer.close()
            if (cont.isActive) cont.resume(result.text)
        }
        .addOnFailureListener {
            recognizer.close()
            if (cont.isActive) cont.resume(null)
        }
}
