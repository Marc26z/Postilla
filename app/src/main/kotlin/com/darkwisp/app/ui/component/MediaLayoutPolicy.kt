package com.darkwisp.app.ui.component

/**
 * Layout metadata comes from untrusted remote events. Reject invalid and extreme
 * dimensions rather than letting Compose construct impossible constraints.
 * This affects the inline preview only; the original media is not modified.
 */
internal fun parseSafeMediaAspectRatio(dim: String?): Float? {
    val parts = dim?.split('x') ?: return null
    if (parts.size != 2) return null
    val w = parts[0].toFloatOrNull() ?: return null
    val h = parts[1].toFloatOrNull() ?: return null
    if (!w.isFinite() || !h.isFinite() || w <= 0f || h <= 0f) return null
    val ratio = w / h
    return ratio.takeIf { it.isFinite() && it in (1f / 16f)..16f }
}

/** Null means use the pager's available width rather than a fixed invalid tile. */
internal fun mediaCarouselTileWidth(availableWidthDp: Float): Float? {
    if (!availableWidthDp.isFinite()) return null
    val width = availableWidthDp - 56f
    return width.takeIf { it >= 1f }
}
