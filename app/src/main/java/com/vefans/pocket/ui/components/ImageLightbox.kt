package com.vefans.pocket.ui.components

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Hd
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.WindowCompat
import coil.Coil
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import coil.size.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Resolves the highest-resolution original URL for a Discuz! / Vefans image URL
 * (strips `.thumb.jpg` suffix and ensures `nothumb=yes` on attachment.php links).
 */
fun resolveOriginalImageUrl(url: String): String {
    val raw = url.trim()
    val base = raw.substringBefore('#')
    val fragment = raw.removePrefix(base)
    val path = base.substringBefore('?')
    val file = path.substringAfterLast('/')
    if (!file.equals("attachment.php", true) && !file.equals("attachment.html", true)) {
        val suffix = Regex("""\.thumb\.(jpe?g|png|gif|webp)$""", RegexOption.IGNORE_CASE)
        return path.replace(suffix, "") + raw.removePrefix(path)
    }
    val args = base.substringAfter('?', "").split('&').filterNot {
        val name = it.substringBefore('=')
        it.isBlank() || name.equals("thumb", true) || name.equals("nothumb", true)
    }
    return path + "?" + (args + "nothumb=yes").joinToString("&") + fragment
}

internal fun hasFullImage(preview: String, original: String, sampled: Boolean): Boolean =
    !sampled && preview == original

@Composable
fun ImageLightboxDialog(
    images: List<String>,
    initialIndex: Int,
    originalUrls: List<String>? = null,
    onDismiss: () -> Unit
) {
    if (images.isEmpty()) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, images.lastIndex),
        pageCount = { images.size }
    )
    var saving by remember { mutableStateOf(false) }

    val previews = remember(images) { mutableStateMapOf<Int, String>() }
    val fullPreviews = remember(images, originalUrls) { mutableStateMapOf<Int, Boolean>() }
    val originalRequested = remember(images, originalUrls) { mutableStateMapOf<Int, Boolean>() }
    val originalLoading = remember(images, originalUrls) { mutableStateMapOf<Int, Boolean>() }
    val originalResolution = remember(images, originalUrls) { mutableStateMapOf<Int, String>() }

    fun getOriginalUrl(page: Int): String {
        val explicit = originalUrls?.getOrNull(page)?.takeIf { it.isNotBlank() }
        return resolveOriginalImageUrl(explicit ?: images[page])
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.let { w ->
                WindowCompat.setDecorFitsSystemWindows(w, false)
                w.setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT
                )
                w.setDimAmount(1f)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                var scale by remember(page) { mutableFloatStateOf(1f) }
                var offset by remember(page) { mutableStateOf(Offset.Zero) }
                var containerSize by remember(page) { mutableStateOf(IntSize.Zero) }
                var imageAspectRatio by remember(page) { mutableFloatStateOf(0f) }
                val useOriginal = originalRequested[page] == true
                val targetUrl = if (useOriginal) getOriginalUrl(page) else images[page]

                fun clampOffset(raw: Offset, targetScale: Float): Offset {
                    if (targetScale <= 1.001f || containerSize.width <= 0 || containerSize.height <= 0) {
                        return Offset.Zero
                    }
                    val cw = containerSize.width.toFloat()
                    val ch = containerSize.height.toFloat()
                    val (fitW, fitH) = if (imageAspectRatio > 0f) {
                        val containerRatio = cw / ch
                        if (imageAspectRatio > containerRatio) {
                            cw to (cw / imageAspectRatio)
                        } else {
                            (ch * imageAspectRatio) to ch
                        }
                    } else {
                        cw to ch
                    }
                    val maxX = ((fitW * targetScale - cw) / 2f).coerceAtLeast(0f)
                    val maxY = ((fitH * targetScale - ch) / 2f).coerceAtLeast(0f)
                    return Offset(
                        x = raw.x.coerceIn(-maxX, maxX),
                        y = raw.y.coerceIn(-maxY, maxY)
                    )
                }

                val request = remember(targetUrl, useOriginal) {
                    ImageRequest.Builder(context)
                        .data(targetUrl)
                        .allowRgb565(false)
                        .apply {
                            if (useOriginal) {
                                size(Size.ORIGINAL)
                                precision(Precision.EXACT)
                                memoryCacheKey("orig:$targetUrl")
                            } else {
                                size(2048, 2048)
                                precision(Precision.INEXACT)
                                memoryCacheKey("hd:$targetUrl")
                            }
                        }
                        .build()
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { containerSize = it }
                        .pointerInput(page) {
                            detectTapGestures(
                                onDoubleTap = { tapPos ->
                                    if (scale > 1.1f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        val targetScale = 2.5f
                                        val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
                                        val desired = (center - tapPos) * (targetScale - 1f)
                                        scale = targetScale
                                        offset = clampOffset(desired, targetScale)
                                    }
                                }
                            )
                        }
                        .pointerInput(page) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                do {
                                    val event = awaitPointerEvent()
                                    val pointerCount = event.changes.count { it.pressed }
                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    if (pointerCount >= 2 || scale > 1.01f) {
                                        val oldScale = scale
                                        val newScale = (oldScale * zoom).coerceIn(1f, 5f)
                                        val scaleFactor = if (oldScale > 0f) newScale / oldScale else 1f
                                        val centroid = event.calculateCentroid(useCurrent = false)
                                        val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
                                        // Zoom smoothly around pinch centroid and proportionally pull offset back on zoom-out
                                        val adjustedOffset = if (centroid != Offset.Unspecified && pointerCount >= 2) {
                                            (offset - (centroid - center)) * scaleFactor + (centroid - center) + pan
                                        } else {
                                            offset * scaleFactor + pan
                                        }
                                        scale = newScale
                                        offset = clampOffset(adjustedOffset, newScale)
                                        event.changes.forEach { change ->
                                            if (change.positionChanged()) change.consume()
                                        }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = request,
                        contentDescription = "图片 ${page + 1}",
                        contentScale = ContentScale.Fit,
                        onLoading = {
                            if (useOriginal) originalLoading[page] = true
                        },
                        onSuccess = { state ->
                            val d = state.result.drawable
                            if (d.intrinsicWidth > 0 && d.intrinsicHeight > 0) {
                                imageAspectRatio = d.intrinsicWidth.toFloat() / d.intrinsicHeight.toFloat()
                                offset = clampOffset(offset, scale)
                            }
                            val pixels = (d as? android.graphics.drawable.BitmapDrawable)?.bitmap
                            val w = pixels?.width ?: d.intrinsicWidth
                            val h = pixels?.height ?: d.intrinsicHeight
                            val resolution = if (w > 0 && h > 0) "$w×$h" else ""
                            if (useOriginal) {
                                originalLoading[page] = false
                                originalResolution[page] = resolution
                            } else {
                                previews[page] = resolution
                                fullPreviews[page] = hasFullImage(targetUrl, getOriginalUrl(page), state.result.isSampled)
                            }
                        },
                        onError = {
                            if (useOriginal) {
                                originalLoading[page] = false
                                Toast.makeText(context, "原图加载失败，请重试", Toast.LENGTH_SHORT).show()
                                originalRequested[page] = false
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offset.x,
                                translationY = offset.y
                            )
                    )
                }
            }

            // Top overlay bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "关闭", tint = Color.White)
                }
                Text(
                    text = "${pagerState.currentPage + 1} / ${images.size}",
                    color = Color.White,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp
                )
                IconButton(
                    enabled = !saving,
                    onClick = {
                        val url = getOriginalUrl(pagerState.currentPage)
                        scope.launch {
                            saving = true
                            val ok = saveImageToGallery(context, url)
                            Toast.makeText(
                                context,
                                if (ok) "原图已保存到相册 (Pictures/Vefans)" else "保存图片失败",
                                Toast.LENGTH_SHORT
                            ).show()
                            saving = false
                        }
                    }
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = "保存原图", tint = Color.White)
                }
            }

            // Bottom overlay bar: View Original Image button (with explicit safe clearance above gesture bar)
            val curPage = pagerState.currentPage
            val isOrigRequested = originalRequested[curPage] == true
            val isOrigLoading = originalLoading[curPage] == true
            val origRes = originalResolution[curPage]
            val previewRes = previews[curPage].orEmpty()
            val alreadyFull = fullPreviews[curPage] == true

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 72.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.32f)),
                    modifier = Modifier.clickable(enabled = !alreadyFull && !isOrigRequested && !isOrigLoading) {
                        originalLoading[curPage] = true
                        originalRequested[curPage] = true
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isOrigLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 1.8.dp,
                                color = Color.White
                            )
                            Spacer(Modifier.width(7.dp))
                            Text("加载原图中...", color = Color.White, fontSize = 13.sp)
                        } else if (alreadyFull || (isOrigRequested && origRes != null)) {
                            Icon(Icons.Outlined.Hd, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when {
                                    alreadyFull -> "已是原图 $previewRes"
                                    origRes.isNullOrEmpty() -> "原图已加载"
                                    origRes == previewRes -> "分辨率未变 $origRes"
                                    previewRes.isBlank() -> "原图 $origRes"
                                    else -> "$previewRes → $origRes"
                                },
                                color = Color.White.copy(alpha = 0.9f),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.5.sp
                            )
                        } else {
                            Icon(Icons.Outlined.Hd, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("查看原图", color = Color.White, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

private suspend fun saveImageToGallery(context: Context, imageUrl: String): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val loader = Coil.imageLoader(context)
        val req = ImageRequest.Builder(context)
            .data(imageUrl)
            .size(Size.ORIGINAL)
            .precision(Precision.EXACT)
            .allowRgb565(false)
            .allowHardware(false)
            .build()
        val result = loader.execute(req) as? SuccessResult ?: return@runCatching false
        val bitmap = result.drawable.toBitmap()

        val fileName = "vefans_${System.currentTimeMillis()}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Vefans")
            }
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return@runCatching false
        context.contentResolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 96, out)
        }
        true
    }.getOrDefault(false)
}
