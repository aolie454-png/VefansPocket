package com.vefans.pocket.ui.screens.post

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.ui.Alignment
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vefans.pocket.data.model.PendingUploadFile
import com.vefans.pocket.ui.theme.VefansTheme

internal fun <T> movePhoto(items: List<T>, from: Int, to: Int): List<T> {
    if (from !in items.indices || to !in items.indices || from == to) return items
    return items.toMutableList().apply { add(to, removeAt(from)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ImageOrder(
    draft: PostDraft, enabled: Boolean, editor: WysiwygEditorState? = null
) {
    val files = draft.files.toList()
    val images = files.filter { it.isImage }
    if (images.isEmpty() || (editor != null && images.size < 2)) return
    val colors = VefansTheme.colors
    val bounds = remember(images) { mutableMapOf<Int, Rect>() }
    var source by remember(images, enabled) { mutableIntStateOf(-1) }
    var target by remember(images, enabled) { mutableIntStateOf(-1) }
    Column {
        if (images.size > 1) Text("长按图片拖动排序", style = MaterialTheme.typography.labelSmall, color = colors.inkSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            images.forEachIndexed { index, image ->
                Box(Modifier.size(if (editor == null) 56.dp else 48.dp).clip(VefansTheme.dimens.badgeShape)
                    .background(if (index == target || index == source) colors.primary else colors.surfaceRaised)
                    .onGloballyPositioned { bounds[index] = it.boundsInRoot() }
                    .pointerInput(files, enabled) {
                        if (!enabled || images.size < 2) return@pointerInput
                        var cursor = Offset.Zero
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                cursor = (bounds[index]?.topLeft ?: Offset.Zero) + it
                                source = index
                                target = index
                            },
                            onDragCancel = { source = -1; target = -1 },
                            onDragEnd = {
                                val to = target
                                source = -1
                                target = -1
                                if (to in images.indices && to != index && draft.files.toList() == files) {
                                    val sorted = movePhoto(images, index, to)
                                    val remaining = sorted.iterator()
                                    val next = files.map { if (it.isImage) remaining.next() else it }
                                    editor?.reorderPhotos(images, sorted)
                                    draft.files.clear()
                                    draft.files.addAll(next)
                                    if (editor != null) draft.body = editor.toBbcode(next)
                                    draft.persist()
                                }
                            },
                            onDrag = { change, delta ->
                                change.consume()
                                cursor += delta
                                target = bounds.entries.firstOrNull { cursor in it.value }?.key ?: -1
                            }
                        )
                    }.padding(3.dp)) {
                    AsyncImage(image.previewUri, "图片 " + (index + 1), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    if (editor == null) {
                        Icon(Icons.Outlined.Close, "移除图片 " + (index + 1),
                            Modifier.align(Alignment.TopEnd).size(24.dp).background(colors.surface, VefansTheme.dimens.badgeShape)
                                .clickable(enabled = enabled) { draft.remove(image) }.padding(3.dp),
                            tint = colors.inkPrimary)
                    }
                    Text((index + 1).toString(), Modifier.background(colors.surface).padding(horizontal = 3.dp),
                        style = MaterialTheme.typography.labelSmall, color = colors.inkPrimary)
                }
            }
        }
    }
}
