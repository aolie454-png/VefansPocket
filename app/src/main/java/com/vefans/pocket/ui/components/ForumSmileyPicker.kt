package com.vefans.pocket.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.vefans.pocket.data.model.ForumSmileyPack
import com.vefans.pocket.data.repository.ActionResult
import com.vefans.pocket.data.repository.VefansRepository
import com.vefans.pocket.ui.theme.VefansTheme
import kotlinx.coroutines.launch

@Composable
fun ForumSmileyPicker(
    repository: VefansRepository,
    onSelectSmiley: (code: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VefansTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTypeId by remember { mutableStateOf("8") }
    var tabs by remember {
        mutableStateOf(
            listOf(
                "8" to "本地表情",
                "3" to "QQ表情",
                "10" to "皮揣子猫",
                "2" to "悠嘻猴"
            )
        )
    }
    var currentPack by remember { mutableStateOf<ForumSmileyPack?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun loadPack(typeId: String) {
        scope.launch {
            isLoading = true
            errorMsg = null
            when (val res = repository.loadForumSmileyPack(typeId)) {
                is ActionResult.Success -> {
                    tabs = res.data.first
                    currentPack = res.data.second
                }
                is ActionResult.Error -> {
                    errorMsg = res.message
                }
            }
            isLoading = false
        }
    }

    LaunchedEffect(selectedTypeId) {
        loadPack(selectedTypeId)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(colors.surface)
            .border(0.75.dp, colors.hairline, RoundedCornerShape(6.dp))
    ) {
        // Pack tabs: 本地表情 | QQ表情 | 皮揣子猫 | 悠嘻猴
        LazyRow(
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(tabs, key = { it.first }) { (id, name) ->
                val selected = id == selectedTypeId
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) colors.primary else colors.inkSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (selected) colors.canvas else colors.surface)
                        .clickable {
                            if (selectedTypeId != id) selectedTypeId = id
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
        VefansHairline()

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp),
            contentAlignment = Alignment.Center
        ) {
            when {
                isLoading && (currentPack == null || currentPack?.stypeId != selectedTypeId) -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = colors.inkMuted
                        )
                        Text("加载表情中...", style = MaterialTheme.typography.labelMedium, color = colors.inkMuted)
                    }
                }
                errorMsg != null && (currentPack == null || currentPack?.stypeId != selectedTypeId) -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(errorMsg ?: "加载失败", style = MaterialTheme.typography.labelMedium, color = colors.inkMuted)
                        Text(
                            text = "重试",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.primary,
                            modifier = Modifier
                                .clickable { loadPack(selectedTypeId) }
                                .padding(8.dp)
                        )
                    }
                }
                else -> {
                    val items = currentPack?.items.orEmpty()
                    if (items.isEmpty()) {
                        Text("该分组暂无表情", style = MaterialTheme.typography.labelMedium, color = colors.inkMuted)
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(6),
                            contentPadding = PaddingValues(6.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(items, key = { "${selectedTypeId}_${it.code}" }) { smiley ->
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable { onSelectSmiley(smiley.code) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    val req = remember(smiley.imageUrl) {
                                        ImageRequest.Builder(context)
                                            .data(smiley.imageUrl)
                                            .size(96, 96)
                                            .precision(Precision.INEXACT)
                                            .build()
                                    }
                                    AsyncImage(
                                        model = req,
                                        contentDescription = smiley.code,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
