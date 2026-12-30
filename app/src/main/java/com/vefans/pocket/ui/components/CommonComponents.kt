package com.vefans.pocket.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.NavigateBefore
import androidx.compose.material.icons.automirrored.outlined.NavigateNext
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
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
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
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
        modifier = modifier.height(40.dp)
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
fun VefansSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = dimens.buttonShape,
        border = BorderStroke(0.75.dp, colors.hairline),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = colors.canvas,
            contentColor = colors.inkPrimary
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
        modifier = modifier.height(40.dp)
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = colors.inkPrimary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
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
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VefansPrimaryButton(text = "重试", onClick = onRetry)
                if (secondaryActionText != null && onSecondaryAction != null) {
                    VefansSecondaryButton(
                        text = secondaryActionText,
                        leadingIcon = Icons.Outlined.Refresh,
                        onClick = onSecondaryAction
                    )
                }
            }
        }
    }
}

/**
 * Clean floating scroll-to-top button (appears only when scrolled down, zero heavy drop shadow).
 */
@Composable
fun ScrollToTopButton(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VefansTheme.colors
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(initialScale = 0.85f),
        exit = fadeOut() + scaleOut(targetScale = 0.85f),
        modifier = modifier
    ) {
        Surface(
            shape = CircleShape,
            color = colors.surface,
            border = BorderStroke(0.75.dp, colors.hairline),
            modifier = Modifier
                .size(42.dp)
                .clickable(onClick = onClick)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowUp,
                    contentDescription = "回到顶部",
                    tint = colors.inkPrimary,
                    modifier = Modifier.size(22.dp)
                )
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

private val MOD_PREFIX_TAG_REGEX = Regex(
    """^(?:\[\s*(原|转|轉|改|原创|原創|转载|轉載|免费|免費|付费|付費|投票)\s*]|【\s*(原|转|轉|改|原创|原創|转载|轉載|免费|免費|付费|付費|投票)\s*】)\s*(.+)$"""
)

/**
 * Renders a thread title while extracting OMSI/Mod prefix tags
 * (`[原]`/`[转]`/`[改]`/`[免费]`/`[付费]` with [] or 【】) into a standalone badge right in front of the title.
 * - `免费`/`免費` is always green; `付费`/`付費` is always red.
 * - Other tags (`原`/`转`/`改`) follow moderator highlight color/bold/italic/underline settings.
 */
@Composable
fun ThreadTitleWithModTag(
    rawTitle: String,
    titleColorHex: String? = null,
    titleBold: Boolean = false,
    titleItalic: Boolean = false,
    titleUnderline: Boolean = false,
    textStyle: TextStyle = MaterialTheme.typography.titleMedium,
    maxLines: Int = 2,
    modifier: Modifier = Modifier
) {
    val colors = VefansTheme.colors
    val parsedColor = remember(titleColorHex, colors.isDark) {
        titleColorHex?.let { hex ->
            runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrNull()?.takeIf { c ->
                val lum = 0.299f * c.red + 0.587f * c.green + 0.114f * c.blue
                !(!colors.isDark && lum > 0.84f) && !(colors.isDark && lum < 0.18f)
            }
        }
    }
    val effectiveColor = parsedColor ?: colors.inkPrimary
    val match = remember(rawTitle) { MOD_PREFIX_TAG_REGEX.find(rawTitle.trim()) }
    val modTag = match?.let { it.groupValues[1].ifBlank { it.groupValues[2] } }
    val cleanTitle = match?.groupValues?.getOrNull(3)?.trim()?.ifBlank { rawTitle } ?: rawTitle

    val resolvedStyle = textStyle.copy(
        fontWeight = if (titleBold) FontWeight.Bold else textStyle.fontWeight,
        fontStyle = if (titleItalic) FontStyle.Italic else FontStyle.Normal,
        textDecoration = if (titleUnderline) TextDecoration.Underline else null
    )

    if (modTag.isNullOrBlank()) {
        Text(
            text = cleanTitle,
            style = resolvedStyle,
            color = effectiveColor,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier
        )
    } else {
        val (tagBg, tagInk) = when (modTag) {
            "免费", "免費" -> if (colors.isDark) Color(0xFF162920) to Color(0xFF4ADE80) else Color(0xFFE8F7EE) to Color(0xFF16794B)
            "付费", "付費" -> if (colors.isDark) Color(0xFF3A1720) to Color(0xFFFB7185) else Color(0xFFFDECEC) to Color(0xFFD11D42)
            else -> if (parsedColor != null) {
                parsedColor.copy(alpha = if (colors.isDark) 0.22f else 0.12f) to parsedColor
            } else {
                when (modTag) {
                    "原", "原创", "原創" -> if (colors.isDark) Color(0xFF162920) to Color(0xFF4ADE80) else Color(0xFFE8F7EE) to Color(0xFF16794B)
                    "转", "轉", "转载", "轉載" -> if (colors.isDark) Color(0xFF172538) to Color(0xFF60A5FA) else Color(0xFFEAF2FF) to Color(0xFF1D5FD1)
                    "改" -> if (colors.isDark) Color(0xFF2C2415) to Color(0xFFFBBF24) else Color(0xFFFEF6E6) to Color(0xFFB4690E)
                    else -> colors.surfaceRaised to effectiveColor
                }
            }
        }
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(tagBg)
                    .padding(horizontal = 6.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = modTag,
                    style = resolvedStyle.copy(
                        fontWeight = if (titleBold) FontWeight.Bold else FontWeight.SemiBold
                    ),
                    color = tagInk,
                    maxLines = 1
                )
            }
            Text(
                text = cleanTitle,
                style = resolvedStyle,
                color = effectiveColor,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun ThreadPreviewImagesGrid(
    previewImages: List<String>,
    totalImageCount: Int,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    if (previewImages.isEmpty()) return
    val colors = VefansTheme.colors
    val context = LocalContext.current

    when (previewImages.size) {
        1 -> {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(previewImages[0])
                    .size(640, 400)
                    .precision(Precision.INEXACT)
                    .allowRgb565(true)
                    .crossfade(true)
                    .build(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceRaised)
            )
        }
        2 -> {
            Row(
                modifier = modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                previewImages.forEach { imgUrl ->
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(imgUrl)
                            .size(480, 360)
                            .precision(Precision.INEXACT)
                            .allowRgb565(true)
                            .crossfade(true)
                            .build(),
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .height(132.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceRaised)
                    )
                }
            }
        }
        else -> {
            val extraCount = (totalImageCount - 3).coerceAtLeast(0)
            Row(
                modifier = modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                previewImages.take(3).forEachIndexed { idx, imgUrl ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(104.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceRaised)
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(imgUrl)
                                .size(360, 360)
                                .precision(Precision.INEXACT)
                                .allowRgb565(true)
                                .crossfade(true)
                                .build(),
                            contentDescription = contentDescription,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (idx == 2 && extraCount > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.45f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "+$extraCount",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ThreadStatPill(
    replies: String,
    views: String,
    modifier: Modifier = Modifier
) {
    val hasReplies = replies.isNotBlank()
    val hasViews = views.isNotBlank()
    if (!hasReplies && !hasViews) return
    val colors = VefansTheme.colors
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceRaised)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (hasReplies) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ChatBubbleOutline,
                    contentDescription = "回复数",
                    tint = colors.inkMuted,
                    modifier = Modifier.size(12.dp)
                )
                MonoStatText(text = replies, color = colors.inkSecondary)
            }
        }
        if (hasViews) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Visibility,
                    contentDescription = "浏览数",
                    tint = colors.inkMuted,
                    modifier = Modifier.size(13.dp)
                )
                MonoStatText(text = views, color = colors.inkSecondary)
            }
        }
    }
}

internal sealed interface PaginationToken {
    data class Page(val number: Int) : PaginationToken
    data class Ellipsis(val key: String) : PaginationToken
}

internal fun buildPaginationTokens(currentPage: Int, totalPages: Int): List<PaginationToken> {
    if (totalPages <= 5) {
        return (1..totalPages).map { PaginationToken.Page(it) }
    }
    return when {
        currentPage <= 3 -> listOf(
            PaginationToken.Page(1),
            PaginationToken.Page(2),
            PaginationToken.Page(3),
            PaginationToken.Ellipsis("right"),
            PaginationToken.Page(totalPages)
        )
        currentPage >= totalPages - 2 -> listOf(
            PaginationToken.Page(1),
            PaginationToken.Ellipsis("left"),
            PaginationToken.Page(totalPages - 2),
            PaginationToken.Page(totalPages - 1),
            PaginationToken.Page(totalPages)
        )
        else -> listOf(
            PaginationToken.Page(1),
            PaginationToken.Ellipsis("left"),
            PaginationToken.Page(currentPage - 1),
            PaginationToken.Page(currentPage),
            PaginationToken.Page(currentPage + 1),
            PaginationToken.Ellipsis("right"),
            PaginationToken.Page(totalPages)
        )
    }
}

/**
 * Numbered pagination bar (`< 1 2 3 ... 473 >`). Tapping `...` opens the unified jump-page dialog.
 */
@Composable
fun VefansPaginationBar(
    currentPage: Int,
    totalPages: Int,
    onSelectPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (totalPages <= 1) return
    val colors = VefansTheme.colors
    var showJumpDialog by remember { mutableStateOf(false) }
    val tokens = remember(currentPage, totalPages) { buildPaginationTokens(currentPage, totalPages) }

    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp)) {
        val scale = LocalDensity.current.fontScale
        val columns = pagerColumns(maxWidth.value, tokens.size, totalPages, scale)
        val cellWidth = maxOf(48f, pagerCellWidth(totalPages, scale))
        val rows = tokens.chunked(columns)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Prev button
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = colors.surface,
                border = BorderStroke(0.75.dp, colors.hairline),
                modifier = Modifier
                    .size(48.dp)
                    .clickable(enabled = currentPage > 1) { onSelectPage(currentPage - 1) }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.NavigateBefore,
                        contentDescription = "上一页",
                        tint = if (currentPage > 1) colors.inkPrimary else colors.inkMuted.copy(alpha = 0.45f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Reserve both arrows. Wrap the numbers instead of replacing them with a label.
            Column(
                modifier = Modifier.weight(1f, fill = false),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                rows.forEach { pages ->
                    Row(
                        modifier = Modifier.width((pages.size * (cellWidth + 4) - 4).dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        pages.forEach { token ->
                            when (token) {
                                is PaginationToken.Page -> {
                                    val active = token.number == currentPage
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (active) colors.primary else colors.surface,
                                        border = if (active) null else BorderStroke(0.75.dp, colors.hairline),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clickable(enabled = !active) { onSelectPage(token.number) }
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 2.dp)
                                        ) {
                                            Text(
                                                text = token.number.toString(),
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 13.sp,
                                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                                color = if (active) colors.onPrimary else colors.inkPrimary,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                                is PaginationToken.Ellipsis -> {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = colors.surfaceRaised,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clickable { showJumpDialog = true }
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 2.dp)
                                        ) {
                                            Text(
                                                text = "…",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.inkSecondary,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Next button
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = colors.surface,
                border = BorderStroke(0.75.dp, colors.hairline),
                modifier = Modifier
                    .size(48.dp)
                    .clickable(enabled = currentPage < totalPages) { onSelectPage(currentPage + 1) }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.NavigateNext,
                        contentDescription = "下一页",
                        tint = if (currentPage < totalPages) colors.inkPrimary else colors.inkMuted.copy(alpha = 0.45f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }

    if (showJumpDialog) {
        VefansJumpPageDialog(
            currentPage = currentPage,
            totalPages = totalPages,
            onDismiss = { showJumpDialog = false },
            onJump = { target ->
                showJumpDialog = false
                if (target != currentPage) onSelectPage(target)
            }
        )
    }
}

/**
 * Unified jump-page dialog matching VefansPocket's card/tonal UI style.
 */
@Composable
fun VefansJumpPageDialog(
    currentPage: Int,
    totalPages: Int,
    onDismiss: () -> Unit,
    onJump: (Int) -> Unit
) {
    val colors = VefansTheme.colors
    var input by remember(currentPage) { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val validPage = input.toIntOrNull()?.takeIf { it in 1..totalPages }

    fun submit() {
        validPage?.let(onJump)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.surface,
            border = BorderStroke(0.75.dp, colors.hairline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "跳转到指定页",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.inkPrimary
                    )
                    MonoStatText(text = "$currentPage / $totalPages", color = colors.inkMuted)
                }

                // Tonal numeric input matching the app's search/reply bar style
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceRaised)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    if (input.isEmpty()) {
                        Text(
                            text = "输入页码 (1 ~ $totalPages)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkMuted
                        )
                    }
                    BasicTextField(
                        value = input,
                        onValueChange = { raw ->
                            input = raw.filter(Char::isDigit).take(10)
                        },
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.inkPrimary
                        ),
                        cursorBrush = SolidColor(colors.primary),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Go
                        ),
                        keyboardActions = KeyboardActions(onGo = { submit() }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus)
                    )
                }

                LaunchedEffect(focus) { focus.requestFocus() }
                if (input.isNotEmpty() && validPage == null) Text("页码范围为 1 到 $totalPages")
                // Quick shortcuts: 首页 / 末页
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = colors.surfaceRaised,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onJump(1) }
                    ) {
                        Text(
                            text = "首页 (1)",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.inkSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = colors.surfaceRaised,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onJump(totalPages) }
                    ) {
                        Text(
                            text = "末页 ($totalPages)",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.inkSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }

                VefansHairline()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = VefansTheme.dimens.buttonShape,
                        color = colors.surfaceRaised,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onDismiss)
                    ) {
                        Text(
                            text = "取消",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.inkSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )
                    }
                    VefansPrimaryButton(
                        text = "跳转",
                        enabled = validPage != null,
                        onClick = ::submit,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/**
 * Web-faithful user group badge (e.g. champagne gold for 超级贵宾 (SVIP), crimson for admins,
 * indigo for moderators, metallic tiers for 金/银/铜牌驾驶员).
 */
@Composable
fun UserGroupBadge(
    userGroup: String,
    modifier: Modifier = Modifier
) {
    val colors = VefansTheme.colors
    val label = userGroup.trim()
    if (label.isBlank()) return

    val (bg, fg, bold) = when {
        label.contains("超级贵宾", true) || label.contains("SVIP", true) ->
            Triple(Color(0xFFCFA972), Color.White, true)
        label.contains("贵宾", true) || label.contains("VIP", true) ->
            Triple(Color(0xFFD99B43), Color.White, true)
        label.contains("管理员") || label.contains("站长") || label.contains("站务") ->
            Triple(Color(0xFFB91C1C), Color.White, true)
        label.contains("超级版主") || label.contains("版主") ->
            Triple(Color(0xFF4F46E5), Color.White, true)
        label.contains("作者") || label.contains("认证") || label.contains("制作") ->
            Triple(Color(0xFF0F766E), Color.White, true)
        label.contains("钻石") || label.contains("白金") || label.contains("王牌") ->
            Triple(Color(0xFF2563EB), Color.White, true)
        label.contains("金牌") ->
            Triple(Color(0xFFC28E2C), Color.White, true)
        label.contains("银牌") ->
            Triple(Color(0xFF64748B), Color.White, true)
        label.contains("铜牌") ->
            Triple(Color(0xFFA1623B), Color.White, true)
        else ->
            Triple(colors.surfaceRaised, colors.inkSecondary, false)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 2.5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Option C: Compact single-line soft-green pill for "正版认证" Mod ownership.
 * Flows cleanly side-by-side without overpowering post body text, with light & dark mode palettes.
 */
@Composable
fun VerifiedModBadgeCard(
    title: String,
    hasLink: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VefansTheme.colors
    val pillBg = if (colors.isDark) Color(0xFF14532D).copy(alpha = 0.36f) else Color(0xFFE6F4EC)
    val pillBorder = if (colors.isDark) Color(0xFF4ADE80).copy(alpha = 0.34f) else Color(0xFFBBE0CC)
    val pillInk = if (colors.isDark) Color(0xFF86EFAC) else Color(0xFF14532D)

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = pillBg,
        border = BorderStroke(0.75.dp, pillBorder),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = pillInk,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = "正版 · $title",
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium,
                color = pillInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun DiscardChangesDialog(onKeep: () -> Unit, onDiscard: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onKeep,
        title = { Text("放弃未保存的修改？") },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onDiscard) { Text("放弃修改") } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onKeep) { Text("继续编辑") } }
    )
}

@Composable
internal fun PageFeedback(loading: Boolean, error: String?, retry: () -> Unit) {
    if (loading) {
        androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
    } else if (error != null) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(error, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall, color = VefansTheme.colors.inkSecondary)
            androidx.compose.material3.TextButton(onClick = retry) { Text("重试") }
        }
    }
}

private fun pagerCellWidth(total: Int, fontScale: Float) =
    maxOf(36f, 6f + total.toString().length * 8f * fontScale)

internal fun pagerColumns(availableDp: Float, tokens: Int, total: Int, fontScale: Float): Int {
    // Two 48 dp arrows and 4 dp gaps. Balance short rows so a final page never sits alone if avoidable.
    val cell = pagerCellWidth(total, fontScale)
    val capacity = ((availableDp - 100f) / (cell + 4f)).toInt().coerceAtLeast(1)
    val rows = (tokens + capacity - 1) / capacity
    return (tokens + rows - 1) / rows
}
