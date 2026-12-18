package com.darkwisp.app.repo

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * The domain Breez issues Spark lightning addresses under.
 *
 * Breez moved its lightning addresses from `@breez.tips` to `@breez.cash`.
 * The SDK caches the address it was handed at registration time and keeps
 * returning it from `getLightningAddress()` without asking the server again,
 * so a wallet registered under the old domain would go on showing, QR-coding
 * and publishing `@breez.tips`. Every address the SDK hands the app therefore
 * goes through [normalize]. SDK-free so the UI and tests don't depend on the
 * bindings.
 */
object BreezLightningAddress {
    private val json = Json

    /** Domain addresses were issued under before the move. */
    const val LEGACY_DOMAIN = "breez.tips"

    /** Domain addresses are issued under now. */
    const val CURRENT_DOMAIN = "breez.cash"

    /** Shown after the username field while registering an address. */
    const val SUFFIX = "@$CURRENT_DOMAIN"

    /**
     * Rewrites an address on the legacy domain to the current one.
     *
     * The username keeps its case and everything else is returned untouched:
     * an address on any other domain, or a string without a `@`. The last `@`
     * is the separator, as in the SDK, so a stray earlier `@` is not mistaken
     * for the domain boundary.
     */
    fun normalize(address: String): String {
        val at = legacyDomainAt(address)
        if (at < 0) return address
        return address.substring(0, at) + SUFFIX
    }

    /** True for an address on the legacy domain, i.e. one [normalize] rewrites. */
    fun isLegacy(address: String): Boolean = legacyDomainAt(address) >= 0

    /**
     * The address to move a Nostr profile to, or null when there is nothing
     * to ask about.
     *
     * Zaps are sent to whatever `lud16` the profile publishes, so a profile
     * left on the legacy form of [walletAddress] keeps failing for senders.
     * Only that exact address qualifies: a profile naming another username,
     * one already on the current domain, or no address at all is left alone.
     */
    fun profileMigration(walletAddress: String?, profileAddress: String?): String? {
        if (walletAddress.isNullOrBlank() || profileAddress.isNullOrBlank()) return null
        if (!isLegacy(profileAddress)) return null
        return walletAddress.takeIf { normalize(profileAddress).equals(it, ignoreCase = true) }
    }

    /**
     * A kind 0's [content] with its `lud16` set to [address].
     *
     * Every other field is carried over exactly as written, including ones
     * this app has no model for, so publishing the result never drops them.
     * Content that is not a JSON object is treated as an empty profile.
     */
    fun profileContentWithAddress(content: String, address: String): String = buildJsonObject {
        runCatching { json.parseToJsonElement(content).jsonObject }
            .getOrDefault(JsonObject(emptyMap()))
            .forEach { (key, value) -> put(key, value) }
        put("lud16", JsonPrimitive(address))
    }.toString()

    /** Index of the `@` in front of the legacy domain, or -1. */
    private fun legacyDomainAt(address: String): Int {
        val at = address.lastIndexOf('@')
        if (at <= 0) return -1
        return if (address.substring(at + 1).equals(LEGACY_DOMAIN, ignoreCase = true)) at else -1
    }
}
