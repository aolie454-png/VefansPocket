package com.vefans.pocket

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.vefans.pocket.ui.theme.VefansDarkColors
import com.vefans.pocket.ui.theme.VefansLightColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeTest {
    private val themes = listOf(VefansLightColors, VefansDarkColors)

    @Test fun tagTextRemainsLegibleInBothThemes() {
        for (theme in themes) {
            for (label in listOf("原", "转", "改", "精华", "免费", "付费", "其他")) {
                val (bg, ink) = theme.threadTagColors(label)
                val a = bg.luminance()
                val b = ink.luminance()
                val ratio = (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
                assertTrue("label=$label dark=" + theme.isDark + " ratio=$ratio", ratio >= 4.5f)
            }
        }
    }

    @Test fun priceTagsKeepTheirMeaningEvenWithCustomTitleColor() {
        for (theme in themes) {
            assertEquals(theme.threadTagColors("免费"), theme.threadTagColors("免費", Color.Red))
            assertEquals(theme.threadTagColors("付费"), theme.threadTagColors("付費", Color.Green))
            assertEquals(theme.threadTagColors("转"), theme.threadTagColors("轉載"))
            assertEquals(Color.Blue, theme.threadTagColors("其他", Color.Blue).second)
        }
    }
}
