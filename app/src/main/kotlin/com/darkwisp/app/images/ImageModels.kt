package com.darkwisp.app.images

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.request.maxBitmapSize
import coil3.size.Size
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal val LocalPrivateImages = compositionLocalOf { false }

@Composable
internal fun avatarModel(url: String?, dp: Int): ImageRequest? {
    if (url == null) return null
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val settings by PublicImages.settings.collectAsState()
    val version by remember(url) {
        PublicImages.avatarVersions.map { it[url] }.distinctUntilChanged()
    }.collectAsState(initial = PublicImages.avatarVersions.value[url])
    val pixels = settings.pixels((dp * density).roundToInt(), if (dp <= 48) 128 else 256)
    return remember(context, url, pixels, version) {
        if (remoteImage(url) == null) null else ImageRequest.Builder(context)
            .data(url).memoryCacheKey("avatar:$url:$pixels:${version ?: 0}").size(pixels).maxBitmapSize(Size(512, 512)).crossfade(false)
            .memoryCacheKeyExtra("avatar", pixels.toString())
            .memoryCacheKeyExtra("revision", version?.toString()).build()
    }
}

/** Compose resolves the actual size from constraints. The ceiling also bounds extreme aspect ratios. */
@Composable
internal fun displayModel(data: Any?, edge: Int = 1080, full: Boolean = false): Any? {
    val sensitive = LocalPrivateImages.current
    if (data !is String) return if (sensitive) null else data
    val context = LocalContext.current
    val settings by PublicImages.settings.collectAsState()
    val max = if (full) 4096 else settings.pixels(3072, edge)
    return remember(context, data, max, sensitive) {
        if (remoteImage(data) == null) return@remember null
        ImageRequest.Builder(context).data(data).memoryCacheKey(if (sensitive) null as String? else "display:$max:$data").maxBitmapSize(Size(max, max))
            .memoryCacheKeyExtra("ceiling", max.toString()).apply {
                if (sensitive) {
                    diskCachePolicy(CachePolicy.DISABLED)
                    memoryCachePolicy(CachePolicy.DISABLED)
                }
            }.build()
    }
}

@Composable
internal fun privateModel(url: String): ImageRequest? {
    val context = LocalContext.current
    return remember(context, url) {
        if (remoteImage(url) == null) null else ImageRequest.Builder(context).data(url)
            .diskCachePolicy(CachePolicy.DISABLED).memoryCachePolicy(CachePolicy.DISABLED).build()
    }
}
