package com.vefans.pocket.ui.screens.forum

import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import com.vefans.pocket.ui.components.VefansCard
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vefans.pocket.data.model.BoardRuleBlock
import com.vefans.pocket.ui.components.ImageLightboxDialog
import com.vefans.pocket.ui.components.VefansHairline
import com.vefans.pocket.ui.screens.thread.FastThreadImage
import com.vefans.pocket.ui.screens.thread.RichSpansText
import com.vefans.pocket.ui.theme.VefansTheme

@Composable
internal fun BoardRules(rules: List<BoardRuleBlock>, openLink: (String) -> Unit) {
    if (rules.isEmpty()) return
    val colors = VefansTheme.colors
    val images = remember(rules) { rules.filterIsInstance<BoardRuleBlock.Image>() }
    var selected by remember(rules) { mutableIntStateOf(-1) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    VefansCard(Modifier.fillMaxWidth().padding(horizontal = VefansTheme.dimens.screenHorizontalPadding)
        .padding(top = 10.dp)) {
        Column {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clickable(role = Role.Button) { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Description, null, Modifier.size(19.dp), tint = colors.primary)
                Spacer(Modifier.width(8.dp))
                Text("版规与发帖须知", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                    color = colors.primary, fontWeight = FontWeight.Bold)
                Text(if (expanded) "收起" else "展开查看", style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary)
                Icon(if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                    null, Modifier.size(18.dp), tint = colors.inkSecondary)
            }
            if (expanded) {
                VefansHairline()
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    var nextImage = 0
                    rules.forEach { block ->
                        when (block) {
                            is BoardRuleBlock.Paragraph -> RichSpansText(block.spans, block.align, colors.inkPrimary, false, openLink)
                            is BoardRuleBlock.Image -> {
                                val index = nextImage++
                                FastThreadImage(block.url, block.originalUrl, null, 6.dp) { selected = index }
                            }
                        }
                    }
                }
            }
        }
    }
    if (selected in images.indices) {
        ImageLightboxDialog(images.map { it.url }, selected, images.map { it.originalUrl ?: it.url }) { selected = -1 }
    }
}
