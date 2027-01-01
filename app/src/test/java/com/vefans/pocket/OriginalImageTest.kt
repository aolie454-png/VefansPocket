package com.vefans.pocket

import com.vefans.pocket.ui.components.hasFullImage
import com.vefans.pocket.ui.components.resolveOriginalImageUrl
import org.junit.Assert.*
import org.junit.Test

class OriginalImageTest {
    @Test fun originalUrlsKeepParametersAndFragments() {
        val base = "https://bbs.vefans.com/attachment.php?"
        for (thumb in listOf("thumb=1", "thumb=yes", "nothumb=no", "thumb=true&nothumb=yes")) {
            val expected = base + "aid=12&key=a%2Bb&nothumb=yes#img"
            assertEquals(expected, resolveOriginalImageUrl(base + thumb + "&aid=12&key=a%2Bb#img"))
            assertEquals(expected, resolveOriginalImageUrl(expected))
        }
        assertEquals("pic.jpg?v=1#x", resolveOriginalImageUrl("pic.jpg.thumb.jpg?v=1#x"))
    }

    @Test fun sameUrlStillNeedsFullDecodeWhenPreviewWasSampled() {
        assertFalse(hasFullImage("a.jpg", "a.jpg", true))
        assertFalse(hasFullImage("thumb.jpg", "a.jpg", false))
        assertTrue(hasFullImage("a.jpg", "a.jpg", false))
    }
}
