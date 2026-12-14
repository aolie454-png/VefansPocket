package com.vefans.pocket.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.vefans.pocket.ui.theme.VefansTheme

/**
 * Compact flat top bar (48dp row + single statusBarsPadding + 1px hairline).
 */
@Composable
fun VefansTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val colors = VefansTheme.colors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = if (onBack != null) 4.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "返回",
                        tint = colors.inkPrimary,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Spacer(Modifier.width(2.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = colors.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                content = actions
            )
        }
        VefansHairline()
    }
}

@Composable
fun VefansCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    Surface(
        shape = dimens.cardShape,
        color = colors.surface,
        border = BorderStroke(dimens.borderWidth, colors.hairline),
        modifier = if (onClick != null) modifier.clickable(onClick = onClick) else modifier
    ) {
        content()
    }
}

@Composable
fun VefansBadge(
    text: String,
    backgroundColor: Color = VefansTheme.colors.tagBg,
    contentColor: Color = VefansTheme.colors.tagInk,
    modifier: Modifier = Modifier
) {
    val dimens = VefansTheme.dimens
    Box(
        modifier = modifier
            .clip(dimens.badgeShape)
            .background(backgroundColor)
            .padding(horizontal = 7.dp, vertical = 2.5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun VefansAvatar(
    avatarUrl: String?,
    name: String,
    size: Dp = VefansTheme.dimens.avatarSize,
    fallbackUrls: List<String> = emptyList(),
    modifier: Modifier = Modifier
) {
    val colors = VefansTheme.colors
    val candidates = remember(avatarUrl, fallbackUrls) {
        buildList {
            avatarUrl?.takeIf { it.isNotBlank() }?.let { add(it) }
            fallbackUrls.filter { it.isNotBlank() && it != avatarUrl }.forEach { add(it) }
        }
    }
    var currentIdx by remember(candidates) { mutableIntStateOf(0) }
    val activeUrl = candidates.getOrNull(currentIdx)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(colors.surfaceRaised)
            .border(0.75.dp, colors.hairline, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = name.trim().take(1).uppercase().ifBlank { "V" },
            style = MaterialTheme.typography.titleSmall,
            color = colors.inkSecondary,
            fontWeight = FontWeight.SemiBold
        )
        if (!activeUrl.isNullOrBlank()) {
            val context = LocalContext.current
            val request = remember(activeUrl) {
                ImageRequest.Builder(context)
                    .data(activeUrl)
                    .size(120, 120)
                    .precision(Precision.INEXACT)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                onError = {
                    if (currentIdx < candidates.size) {
                        currentIdx += 1
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun VefansHairline(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = VefansTheme.dimens.borderWidth,
        color = VefansTheme.colors.hairline
    )
}

@Composable
fun VefansPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = dimens.buttonShape,
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.primary,
            contentColor = colors.onPrimary
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
        modifier = modifier
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(15.dp),
                strokeWidth = 2.dp,
                color = colors.onPrimary
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(text = text, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
fun LoadingStateView(
    message: String = "加载中...",
    modifier: Modifier = Modifier
) {
    val colors = VefansTheme.colors
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                color = colors.inkSecondary,
                strokeWidth = 2.dp,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkMuted
            )
        }
    }
}

/**
 * Calm static placeholder lines (no looping pulse animation).
 */
@Composable
fun ThreadListSkeleton(count: Int = 7, modifier: Modifier = Modifier) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    Column(modifier = modifier.fillMaxSize()) {
        repeat(count) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dimens.screenHorizontalPadding, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(Modifier.fillMaxWidth(0.86f).height(15.dp).clip(RoundedCornerShape(3.dp)).background(colors.surface))
                Box(Modifier.fillMaxWidth(0.48f).height(12.dp).clip(RoundedCornerShape(3.dp)).background(colors.surface))
            }
            VefansHairline(modifier = Modifier.padding(horizontal = dimens.screenHorizontalPadding))
        }
    }
}

@Composable
fun PostDetailSkeleton(modifier: Modifier = Modifier) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(dimens.screenHorizontalPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(Modifier.fillMaxWidth(0.88f).height(20.dp).clip(RoundedCornerShape(3.dp)).background(colors.surface))
        Box(Modifier.fillMaxWidth(0.35f).height(12.dp).clip(RoundedCornerShape(3.dp)).background(colors.surface))
        VefansHairline()
        repeat(2) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(colors.surface))
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.width(92.dp).height(13.dp).clip(RoundedCornerShape(3.dp)).background(colors.surface))
                    Box(Modifier.width(128.dp).height(11.dp).clip(RoundedCornerShape(3.dp)).background(colors.surface))
                }
            }
            Box(Modifier.fillMaxWidth().height(13.dp).clip(RoundedCornerShape(3.dp)).background(colors.surface))
            Box(Modifier.fillMaxWidth(0.78f).height(13.dp).clip(RoundedCornerShape(3.dp)).background(colors.surface))
            VefansHairline()
        }
    }
}

@Composable
fun ErrorStateView(
    message: String,
    onRetry: () -> Unit,
    secondaryActionText: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = VefansTheme.colors
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Outlined.WifiOff,
                contentDescription = null,
                tint = colors.danger,
                modifier = Modifier.size(32.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                VefansPrimaryButton(text = "重试", onClick = onRetry)
                if (secondaryActionText != null && onSecondaryAction != null) {
                    Surface(
                        shape = VefansTheme.dimens.buttonShape,
                        color = colors.canvas,
                        border = BorderStroke(0.75.dp, colors.hairline),
                        modifier = Modifier.clickable(onClick = onSecondaryAction)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                tint = colors.inkPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = secondaryActionText,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.inkPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MonoStatText(
    text: String,
    color: Color = VefansTheme.colors.inkMuted,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        modifier = modifier,
        fontFamily = FontFamily.Monospace,
        fontSize = 11.sp,
        fontWeight = FontWeight.Normal,
        color = color,
        maxLines = 1
    )
}
