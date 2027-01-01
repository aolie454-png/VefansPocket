package com.vefans.pocket.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vefans.pocket.data.model.ThemeMode

@Immutable
data class VefansColors(
    val canvas: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val hairline: Color,
    val primary: Color,
    val onPrimary: Color,
    val accent: Color,
    val link: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val stickyBg: Color,
    val stickyInk: Color,
    val digestBg: Color,
    val digestInk: Color,
    val tagBg: Color,
    val tagInk: Color,
    val quoteBg: Color,
    val quoteBar: Color,
    val isDark: Boolean
) {
    fun threadTagColors(label: String?, custom: Color? = null): Pair<Color, Color> {
        val tag = label?.trim()
        if (custom != null && tag !in listOf("免费", "免費", "付费", "付費")) {
            return custom.copy(alpha = if (isDark) 0.22f else 0.12f) to custom
        }
        return when (tag) {
            "免费", "免費", "原", "原创", "原創" ->
                if (isDark) Color(0xFF162920) to success else Color(0xFFE8F7EE) to Color(0xFF16794B)
            "付费", "付費" ->
                if (isDark) Color(0xFF3A1720) to Color(0xFFFB7185) else Color(0xFFFDECEC) to primary
            "转", "轉", "转载", "轉載" -> (if (isDark) Color(0xFF172538) else Color(0xFFEAF2FF)) to link
            "改", "地图", "车头", "小车", "涂装", "精华", "精華" -> digestBg to digestInk
            else -> tagBg to tagInk
        }
    }
}

@Immutable
data class VefansDimens(
    val screenHorizontalPadding: Dp = 14.dp,
    val rowVerticalPadding: Dp = 13.dp,
    val cardCornerRadius: Dp = 14.dp,
    val buttonCornerRadius: Dp = 10.dp,
    val badgeCornerRadius: Dp = 6.dp,
    val borderWidth: Dp = 0.75.dp,
    val sectionSpacing: Dp = 12.dp,
    val avatarSize: Dp = 36.dp
) {
    val cardShape: Shape get() = RoundedCornerShape(cardCornerRadius)
    val buttonShape: Shape get() = RoundedCornerShape(buttonCornerRadius)
    val badgeShape: Shape get() = RoundedCornerShape(badgeCornerRadius)
}

@Immutable
data class VefansDesignSystem(
    val colors: VefansColors,
    val dimens: VefansDimens,
    val fontScale: Float
)

// Crisp soft-gray canvas + pure white rounded cards + Vefans crimson accent (zero shadows/gradients)
internal val VefansLightColors = VefansColors(
    canvas = Color(0xFFF4F5F7),
    surface = Color(0xFFFFFFFF),
    surfaceRaised = Color(0xFFF0F2F5),
    hairline = Color(0xFFE7EAF0),
    primary = Color(0xFFD11D42),
    onPrimary = Color(0xFFFFFFFF),
    accent = Color(0xFFD11D42),
    link = Color(0xFF1D5FD1),
    inkPrimary = Color(0xFF14171F),
    inkSecondary = Color(0xFF525866),
    inkMuted = Color(0xFF8A919F),
    success = Color(0xFF15803D),
    warning = Color(0xFFB4690E),
    danger = Color(0xFFDC2626),
    stickyBg = Color(0xFFFDF0F3),
    stickyInk = Color(0xFFD11D42),
    digestBg = Color(0xFFFEF6E6),
    digestInk = Color(0xFF995807),
    tagBg = Color(0xFFF0F2F5),
    tagInk = Color(0xFF525866),
    quoteBg = Color(0xFFF5F6F9),
    quoteBar = Color(0xFFD11D42),
    isDark = false
)

internal val VefansDarkColors = VefansColors(
    canvas = Color(0xFF0E1015),
    surface = Color(0xFF171A21),
    surfaceRaised = Color(0xFF20242E),
    hairline = Color(0xFF272C38),
    primary = Color(0xFFF04E6D),
    onPrimary = Color(0xFFFFFFFF),
    accent = Color(0xFFF04E6D),
    link = Color(0xFF60A5FA),
    inkPrimary = Color(0xFFF1F3F6),
    inkSecondary = Color(0xFFA1A8B6),
    inkMuted = Color(0xFF6E7585),
    success = Color(0xFF4ADE80),
    warning = Color(0xFFFBBF24),
    danger = Color(0xFFF87171),
    stickyBg = Color(0xFF2D1820),
    stickyInk = Color(0xFFFF7A94),
    digestBg = Color(0xFF2B2314),
    digestInk = Color(0xFFFBBF24),
    tagBg = Color(0xFF222733),
    tagInk = Color(0xFFA1A8B6),
    quoteBg = Color(0xFF1E222C),
    quoteBar = Color(0xFFF04E6D),
    isDark = true
)

/**
 * Soft semantic pastel tag colors by forum board topic (green for mods, blue for OMSI, amber for Q&A, rose for announcements).
 */
fun boardTagColors(boardName: String, isDark: Boolean): Pair<Color, Color> {
    val n = boardName.lowercase()
    return when {
        n.contains("答疑") || n.contains("提问") || n.contains("学院") || n.contains("教程") -> {
            if (isDark) Color(0xFF2C2415) to Color(0xFFFBBF24) else Color(0xFFFEF6E6) to Color(0xFFB4690E)
        }
        n.contains("mod") || n.contains("涂装") || n.contains("塗裝") || n.contains("巴士") -> {
            if (isDark) Color(0xFF162920) to Color(0xFF4ADE80) else Color(0xFFE8F7EE) to Color(0xFF16794B)
        }
        n.contains("公告") || n.contains("活动") || n.contains("活動") || n.contains("报到") -> {
            if (isDark) Color(0xFF2E1820) to Color(0xFFFF7A94) else Color(0xFFFDF0F3) to Color(0xFFD11D42)
        }
        else -> {
            if (isDark) Color(0xFF172538) to Color(0xFF60A5FA) else Color(0xFFEAF2FF) to Color(0xFF1D5FD1)
        }
    }
}

private val DefaultDimens = VefansDimens()

val LocalVefansDesign = staticCompositionLocalOf {
    VefansDesignSystem(
        colors = VefansLightColors,
        dimens = DefaultDimens,
        fontScale = 1.0f
    )
}

object VefansTheme {
    val design: VefansDesignSystem
        @Composable
        @ReadOnlyComposable
        get() = LocalVefansDesign.current

    val colors: VefansColors
        @Composable
        @ReadOnlyComposable
        get() = LocalVefansDesign.current.colors

    val dimens: VefansDimens
        @Composable
        @ReadOnlyComposable
        get() = LocalVefansDesign.current.dimens
}

@Composable
fun VefansTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    fontScale: Float = 1.0f,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.OLED -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val vefansColors = when {
        themeMode == ThemeMode.OLED -> VefansDarkColors.copy(
            canvas = Color.Black, surface = Color.Black, surfaceRaised = Color(0xFF141414),
            hairline = Color(0xFF292929), tagBg = Color(0xFF181818), quoteBg = Color(0xFF111111)
        )
        darkTheme -> VefansDarkColors
        else -> VefansLightColors
    }
    val scale = fontScale.coerceIn(0.85f, 1.35f)

    val typography = Typography(
        headlineMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = (20f * scale).sp,
            lineHeight = (26f * scale).sp,
            letterSpacing = (-0.2).sp
        ),
        headlineSmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = (18f * scale).sp,
            lineHeight = (24f * scale).sp
        ),
        titleLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = (17f * scale).sp,
            lineHeight = (23f * scale).sp
        ),
        titleMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = (15.5f * scale).sp,
            lineHeight = (22f * scale).sp
        ),
        titleSmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
            fontSize = (14f * scale).sp,
            lineHeight = (20f * scale).sp
        ),
        bodyLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = (15f * scale).sp,
            lineHeight = (24f * scale).sp
        ),
        bodyMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = (14f * scale).sp,
            lineHeight = (21f * scale).sp
        ),
        bodySmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = (12.5f * scale).sp,
            lineHeight = (18f * scale).sp
        ),
        labelLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
            fontSize = (13.5f * scale).sp,
            lineHeight = (18f * scale).sp
        ),
        labelMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
            fontSize = (12f * scale).sp,
            lineHeight = (16f * scale).sp
        ),
        labelSmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = (11f * scale).sp,
            lineHeight = (15f * scale).sp
        )
    )

    val base = if (darkTheme) darkColorScheme() else lightColorScheme()
    val m3Scheme = with(vefansColors) {
        base.copy(
            primary = primary, onPrimary = onPrimary, surfaceTint = primary,
            secondary = accent, onSecondary = onPrimary,
            primaryContainer = stickyBg, onPrimaryContainer = stickyInk,
            secondaryContainer = surfaceRaised, onSecondaryContainer = inkPrimary,
            background = canvas, onBackground = inkPrimary,
            surface = surface, surfaceVariant = surfaceRaised,
            surfaceContainerLowest = canvas, surfaceContainerLow = surface,
            surfaceContainer = surface, surfaceContainerHigh = surface,
            surfaceContainerHighest = surfaceRaised,
            onSurface = inkPrimary, onSurfaceVariant = inkSecondary,
            outline = hairline, outlineVariant = hairline, error = danger
        )
    }

    CompositionLocalProvider(
        LocalVefansDesign provides VefansDesignSystem(
            colors = vefansColors,
            dimens = DefaultDimens,
            fontScale = scale
        )
    ) {
        MaterialTheme(
            colorScheme = m3Scheme,
            shapes = androidx.compose.material3.Shapes(
                extraSmall = RoundedCornerShape(DefaultDimens.buttonCornerRadius),
                small = RoundedCornerShape(DefaultDimens.buttonCornerRadius),
                medium = RoundedCornerShape(DefaultDimens.cardCornerRadius),
                large = RoundedCornerShape(DefaultDimens.cardCornerRadius),
                extraLarge = RoundedCornerShape(DefaultDimens.cardCornerRadius)
            ),
            typography = typography,
            content = content
        )
    }
}
