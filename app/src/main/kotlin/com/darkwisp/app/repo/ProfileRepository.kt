package com.darkwisp.app.repo

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.darkwisp.app.nostr.NostrEvent
import com.darkwisp.app.nostr.ProfileData
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class ProfileRepository internal constructor(prefs: SharedPreferences, val avatarDir: File) : AutoCloseable {
    private companion object {
        /** Bump when ProfileData gains fields that need a cache re-parse. */
        const val SCHEMA_VERSION = 1

        /**
         * Cached ProfileData is parsed JSON, so profiles stored before a new
         * field existed (e.g. clinkOffer) deserialize without it — and the
         * timestamp guard in [PersistedMetadataCache.update] blocks re-parsing an
         * unchanged kind-0. On schema bump, drop the stored timestamps (keeping the
         * profiles) so the next received event re-parses with the new fields.
         * Runs before the cache is constructed so the migration is visible on load.
         */
        private fun migratedPrefs(context: Context): SharedPreferences {
            val prefs = context.getSharedPreferences("wisp_profiles", Context.MODE_PRIVATE)
            if (prefs.getInt("schema_version", 0) >= SCHEMA_VERSION) return prefs
            val editor = prefs.edit()
            prefs.all.keys.filter { it.startsWith("p_ts_") }.forEach { editor.remove(it) }
            editor.putInt("schema_version", SCHEMA_VERSION).apply()
            return prefs
        }
    }

    constructor(context: Context) : this(
        migratedPrefs(context),
        File(context.filesDir, "avatars")
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val cache = PersistedMetadataCache<ProfileData>(
        prefs, "p_",
        encode = { json.encodeToString(it) },
        decode = { json.decodeFromString<ProfileData>(it) },
        onFailure = { Log.w("ProfileRepository", "Metadata write failed", it) }
    )

    fun updateFromEvent(event: NostrEvent): ProfileData? {
        if (event.kind != 0) return null
        val profile = ProfileData.fromEvent(event) ?: return null
        val previous = cache.get(event.pubkey)
        if (!cache.update(event.pubkey, profile, event.created_at)) return null
        val picture = profile.picture
        if (picture != null && previous != null && com.darkwisp.app.images.sameAvatarUpdated(
                previous.picture, previous.updatedAt, picture, profile.updatedAt)) {
            com.darkwisp.app.images.PublicImages.changedAvatar(picture)
        }
        return profile
    }

    fun get(pubkey: String): ProfileData? = cache.get(pubkey)

    fun has(pubkey: String): Boolean = get(pubkey) != null

    fun search(query: String, limit: Int = 10): List<ProfileData> {
        if (query.isBlank() || limit <= 0) return emptyList()
        return rankProfileSearchResults(cache.values(), query)
            .filter { profileSearchScore(it, query) > 0 }
            .take(limit)
    }

    suspend fun flush() = cache.flush()

    override fun close() = cache.close()

    suspend fun shutdown() = cache.shutdown()
}
