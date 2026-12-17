package com.darkwisp.app.ui.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaLayoutPolicyTest {
    @Test fun normalPortraitLandscapeAndPanorama() {
        assertEquals(0.75f, parseSafeMediaAspectRatio("900x1200")!!, 0.0001f)
        assertEquals(1.5f, parseSafeMediaAspectRatio("1800x1200")!!, 0.0001f)
        assertEquals(8f, parseSafeMediaAspectRatio("8000x1000")!!, 0.0001f)
    }

    @Test fun malformedRemoteDimensionsCannotBecomeLayoutRatios() {
        listOf(null, "", "1", "1x2x3", "0x100", "100x0", "-20x100",
            "100x-20", "NaNx100", "Infinityx100", "100xInfinity",
            "InfinityxInfinity", "1e-40x1e38", "1e38x1e-40",
            "1x1000000", "1000000x1").forEach {
            assertNull("Invalid dimensions: $it", parseSafeMediaAspectRatio(it))
        }
    }

    @Test fun pagerNeverUsesNonpositiveOrNonfiniteFixedWidth() {
        listOf(Float.NaN, Float.POSITIVE_INFINITY, -1f, 0f, 55f, 56f, 56.5f)
            .forEach { assertNull(mediaCarouselTileWidth(it)) }
        assertEquals(264f, mediaCarouselTileWidth(320f)!!, 0f)
    }
}
