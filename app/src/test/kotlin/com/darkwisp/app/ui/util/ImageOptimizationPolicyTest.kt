package com.darkwisp.app.ui.util

import org.junit.Assert.*
import org.junit.Test

class ImageOptimizationPolicyTest {
    @Test fun onlySmallerFilesReplaceOriginal() {
        assertTrue(ImageOptimizationPolicy.smaller(100, 99))
        assertFalse(ImageOptimizationPolicy.smaller(100, 100))
        assertFalse(ImageOptimizationPolicy.smaller(100, 101))
        assertFalse(ImageOptimizationPolicy.smaller(100, 0))
    }
    @Test fun boundedDecode() {
        assertTrue(ImageOptimizationPolicy.canDecode(4000, 3000, 512L * 1024 * 1024, 4 * 1024 * 1024))
        assertTrue(ImageOptimizationPolicy.canDecode(4000, 8000, 512L * 1024 * 1024, 6 * 1024 * 1024))
        assertFalse(ImageOptimizationPolicy.canDecode(8000, 8000, Long.MAX_VALUE, 1))
        assertTrue(ImageOptimizationPolicy.canDecode(4000, 6000, 256L * 1024 * 1024, 6 * 1024 * 1024))
        assertFalse(ImageOptimizationPolicy.canDecode(4000, 3000, 64L * 1024 * 1024, 1))
        assertFalse(ImageOptimizationPolicy.canDecode(0, 3000, Long.MAX_VALUE, 1))
        assertFalse(ImageOptimizationPolicy.canDecode(Int.MAX_VALUE, Int.MAX_VALUE, Long.MAX_VALUE, 1))
    }
    @Test fun modes() {
        assertNull(ImageOptimizationMode.ORIGINAL.quality)
        assertEquals(92, ImageOptimizationMode.BALANCED.quality)
        assertEquals(80, ImageOptimizationMode.STORY_SIZE.quality)
        assertEquals(listOf(ImageOptimizationMode.ORIGINAL, ImageOptimizationMode.BALANCED,
            ImageOptimizationMode.STORY_SIZE), ImageOptimizationMode.entries.toList())
    }
    @Test fun supportsFiftyMegapixelWithSufficientMemory() {
        assertTrue(ImageOptimizationPolicy.canDecode(8192, 6144, 512L * 1024 * 1024, 6 * 1024 * 1024))
    }
    @Test fun migratesSavedPreferencesWithoutSilentQualityLoss() {
        assertEquals(ImageOptimizationMode.ORIGINAL, ImageOptimizationMode.fromSavedPreference("LOSSLESS"))
        assertEquals(ImageOptimizationMode.ORIGINAL, ImageOptimizationMode.fromSavedPreference("ORIGINAL"))
        assertEquals(ImageOptimizationMode.BALANCED, ImageOptimizationMode.fromSavedPreference("LIGHT"))
        assertEquals(ImageOptimizationMode.BALANCED, ImageOptimizationMode.fromSavedPreference("BALANCED"))
        assertEquals(ImageOptimizationMode.STORY_SIZE, ImageOptimizationMode.fromSavedPreference("STORY_SIZE"))
        assertEquals(ImageOptimizationMode.BALANCED, ImageOptimizationMode.fromSavedPreference(null))
        assertEquals(ImageOptimizationMode.BALANCED, ImageOptimizationMode.fromSavedPreference("unknown"))
    }
}
