package com.vefans.pocket.ui.components

import android.content.ContentValues
import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import com.vefans.pocket.data.model.ThreadDetailData
import com.vefans.pocket.data.model.PostContentBlock
import com.vefans.pocket.data.repository.ActionResult
import com.vefans.pocket.data.repository.VefansRepository
import com.vefans.pocket.ui.navigation.VefansClipboardGuard
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Shader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import coil.compose.AsyncImage
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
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
    val shareUrl: String,
    val avatarUrl: String? = null,
    val compact: Boolean = false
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

internal fun threadPosterData(
    tid: String, fallbackTitle: String, url: String, page: ThreadDetailData?
): ThreadSharePosterData {
    val first = page?.takeIf { it.tid == tid && it.currentPage == 1 && it.accessDeniedMessage == null }
    val opener = first?.poll?.opener ?: first?.posts?.firstOrNull { it.floorNumber == 1 }
    val image = opener?.blocks?.filterIsInstance<PostContentBlock.Image>()?.firstOrNull()
    return ThreadSharePosterData(
        tid = tid,
        title = first?.title.orEmpty().ifBlank { fallbackTitle },
        forumName = first?.forumName.orEmpty(),
        author = opener?.author.orEmpty(),
        avatarUrl = opener?.avatarUrl?.takeIf { it.isNotBlank() },
        postTime = opener?.postTime.orEmpty(),
        coverImageUrl = image?.originalUrl ?: image?.url,
        shareUrl = url
    )
}

internal fun posterCovers(page: ThreadDetailData?, tid: String): List<String> {
    if (page == null || page.tid != tid || page.currentPage != 1 || page.accessDeniedMessage != null) return emptyList()
    val post = page.poll?.opener ?: page.posts.firstOrNull { it.floorNumber == 1 } ?: return emptyList()
    return (post.blocks.filterIsInstance<PostContentBlock.Image>().map { it.originalUrl ?: it.url } +
        post.attachments.filter { it.isImage && !it.needsPurchase }.map { it.previewImageUrl ?: it.downloadUrl })
        .filter { it.isNotBlank() }.distinct()
}

@Composable
fun ThreadSharePosterDialog(
    tid: String,
    title: String,
    repository: VefansRepository,
    onDismiss: () -> Unit
) {
    val colors = VefansTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val url = remember(tid) { repository.mirrorManager.buildUrl("viewthread.php?tid=$tid") }
    var posterBitmap by remember(tid) { mutableStateOf<Bitmap?>(null) }
    var isGenerating by remember(tid) { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }

    var selected by remember(tid) { mutableStateOf(0) }
    var compact by remember(tid) { mutableStateOf(false) }
    var page by remember(tid) { mutableStateOf<ThreadDetailData?>(null) }
    var fetched by remember(tid) { mutableStateOf(false) }
    LaunchedEffect(tid) {
        page = repository.getCachedThread(tid, 1, null)
            ?: (repository.loadThread(tid, 1) as? ActionResult.Success)?.data
        fetched = true
    }
    val covers = remember(page) { posterCovers(page, tid) }
    LaunchedEffect(fetched, selected, compact, attempt) {
        if (!fetched) return@LaunchedEffect
        isGenerating = true
        posterBitmap = null
        val data = threadPosterData(tid, title, url, page).copy(coverImageUrl = covers.getOrNull(selected), compact = compact)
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
            shape = VefansTheme.dimens.cardShape,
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
                        text = "分享帖子",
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
                        .weight(1f, fill = false)
                        .heightIn(min = 160.dp, max = 460.dp)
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
                            VefansSecondaryButton("重新生成图片", onClick = { attempt++ })
                        }
                    }
                }

                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VefansFilterTab("标准", !compact) { if (!isSaving && compact) { isGenerating = true; compact = false } }
                    VefansFilterTab("紧凑", compact) { if (!isSaving && !compact) { isGenerating = true; compact = true } }
                }
                if (covers.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    item { VefansFilterTab("无封面", selected == -1) {
                        if (!isSaving && selected != -1) { isGenerating = true; selected = -1 }
                    } }
                    itemsIndexed(covers) { index, image ->
                        AsyncImage(image, "封面 " + (index + 1), contentScale = ContentScale.Crop,
                            modifier = Modifier.size(48.dp).clip(VefansTheme.dimens.badgeShape)
                                .border(if (selected == index) 2.dp else 1.dp,
                                    if (selected == index) colors.primary else colors.hairline, VefansTheme.dimens.badgeShape)
                                .clickable(enabled = !isSaving && selected != index) { isGenerating = true; selected = index })
                    }
                }
                val save: () -> Unit = {
                    val bmp = posterBitmap
                    if (!isSaving && bmp != null) {
                        isSaving = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) { savePosterToGallery(context, bmp, tid) }
                            isSaving = false
                            val message = result.fold({ "已保存到相册" }, { it.message ?: "保存失败" })
                            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                val copy: () -> Unit = {
                    val copied = runCatching {
                        val clipboard = checkNotNull(context.getSystemService(ClipboardManager::class.java))
                        VefansClipboardGuard.markHandled(context, url)
                        clipboard.setPrimaryClip(ClipData.newPlainText(title, url))
                    }.isSuccess
                    Toast.makeText(context, if (copied) "链接已复制" else "复制失败，请重试", Toast.LENGTH_SHORT).show()
                }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val scale = LocalDensity.current.fontScale * VefansTheme.design.fontScale
                    val ready = posterBitmap != null && !isGenerating
                    if (maxWidth < 255.dp * scale) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            VefansPrimaryButton("保存 PNG 图片", save, Modifier.fillMaxWidth(), ready, isSaving)
                            VefansSecondaryButton("分享链接", copy, Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            VefansPrimaryButton("保存 PNG 图片", save, Modifier.weight(1f), ready, isSaving)
                            VefansSecondaryButton("分享链接", copy)
                        }
                    }
                }
            }
        }
    }
}

private suspend fun posterImage(context: Context, url: String?, size: Int): Bitmap? {
    if (url.isNullOrBlank()) return null
    return try {
        val request = ImageRequest.Builder(context)
            .data(url)
            .allowHardware(false)
            .size(size, size)
            .build()
        val result = Coil.imageLoader(context).execute(request) as? SuccessResult
        (result?.drawable as? BitmapDrawable)?.bitmap
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}

private fun Canvas.drawPosterAuthor(
    data: ThreadSharePosterData, avatar: Bitmap?, left: Float, top: Float, width: Float, size: Float
) {
    val radius = size / 2f
    val centerY = top + radius
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    paint.color = AndroidColor.parseColor("#F0F2F5")
    drawCircle(left + radius, centerY, radius, paint)
    if (avatar != null) {
        val scale = size / minOf(avatar.width, avatar.height)
        val crop = Matrix().apply {
            setScale(scale, scale)
            postTranslate(left + (size - avatar.width * scale) / 2f, top + (size - avatar.height * scale) / 2f)
        }
        paint.shader = BitmapShader(avatar, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(crop)
        }
        drawCircle(left + radius, centerY, radius, paint)
    } else {
        val name = data.author.trim().ifBlank { "V" }
        val initial = name.substring(0, name.offsetByCodePoints(0, 1))
        paint.color = AndroidColor.parseColor("#525866")
        paint.textSize = 40f
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        drawText(initial, left + radius, centerY - (paint.ascent() + paint.descent()) / 2f, paint)
    }

    val textLeft = left + size + 22f
    val available = left + width - textLeft
    fun line(text: String, y: Float, bold: Boolean) {
        val style = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor(if (bold) "#14171F" else "#525866")
            textSize = if (bold) 34f else 27f
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        val label = TextUtils.ellipsize(text, style, available, TextUtils.TruncateAt.END)
        drawText(label.toString(), textLeft, y - (style.ascent() + style.descent()) / 2f, style)
    }
    val both = data.author.isNotBlank() && data.postTime.isNotBlank()
    if (data.author.isNotBlank()) line(data.author, if (both) centerY - 21f else centerY, true)
    if (data.postTime.isNotBlank()) line(data.postTime, if (both) centerY + 22f else centerY, false)
}

suspend fun generateThreadShareBitmap(
    context: Context,
    data: ThreadSharePosterData
): Bitmap {
    val (coverBitmap, avatarBitmap) = coroutineScope {
        val avatar = async {
            withTimeoutOrNull(3000L) { posterImage(context, data.avatarUrl, 192) }
        }
        posterImage(context, data.coverImageUrl, 1080) to avatar.await()
    }

    val width = 1080
    val cardMargin = 44f
    val cardWidth = width - cardMargin * 2
    val innerPad = 52f
    val contentWidth = (cardWidth - innerPad * 2).toInt()
    val heroHeight = when {
        data.compact && coverBitmap == null -> 0f
        data.compact -> 330f
        coverBitmap != null -> 620f
        else -> 240f
    }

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

    val metaHeight = if (data.author.isNotBlank() || data.postTime.isNotBlank() || data.avatarUrl != null) 96f else 0f
    val footerHeight = 250f
    val bodyPaddingTop = if (data.compact) 28f else 44f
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
    } else if (heroHeight > 0f) {
        val headerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#D11D42")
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

    if (metaHeight > 0f) {
        canvas.drawPosterAuthor(data, avatarBitmap, contentLeft, cursorY, contentWidth.toFloat(), metaHeight)
    }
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
