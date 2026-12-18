package com.darkwisp.app.performance

import android.os.Bundle
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.darkwisp.app.nostr.NostrEvent
import kotlinx.coroutines.flow.first

/** Navigation-owned state, also restored after Android reclaims the process.
 * Do not persist raw account, relay names or private content in preferences. */
@Composable
internal fun ReadingPosition(
    state: LazyListState, account: String, filters: List<String?>,
    items: List<NostrEvent>, headers: Int
) {
    val positions = rememberSaveable { Bundle() }
    val key = remember(account, filters) { positionKey(account, filters) }
    val latest by rememberUpdatedState(items)
    val start by rememberUpdatedState(headers)
    LaunchedEffect(state, key) {
        val target = positions.getString(key)
        if (target != null) {
            val id = target.substringBefore(':')
            val offset = target.substringAfter(':').toIntOrNull() ?: 0
            // Wait for incremental hydration, but never claim the scroll after a gesture.
            val index = kotlinx.coroutines.withTimeoutOrNull(2_000L) {
                snapshotFlow {
                    if (state.isScrollInProgress) -2 else latest.indexOfFirst { it.id == id }
                }.first { it != -1 }
            }
            if (index != null && index >= 0 && !state.isScrollInProgress &&
                latest.getOrNull(index)?.id == id) state.scrollToItem(index + start, offset)
        }
        snapshotFlow {
            if (state.isScrollInProgress) null else {
                val index = state.firstVisibleItemIndex
                val anchor = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                val id = latest.getOrNull(index - start)?.id
                when {
                    anchor == null -> null
                    index == 0 && state.firstVisibleItemScrollOffset == 0 -> ""
                    id != null && anchor.key == id -> id + ":" + state.firstVisibleItemScrollOffset
                    else -> null
                }
            }
        }.collect { value ->
            if (value == "") positions.remove(key)
            else if (value != null) {
                if (!positions.containsKey(key) && positions.size() >= 32)
                    positions.keySet().firstOrNull()?.let { positions.remove(it) }
                positions.putString(key, value)
            }
        }
    }
}
