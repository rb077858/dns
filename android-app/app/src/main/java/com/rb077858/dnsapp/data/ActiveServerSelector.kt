package com.rb077858.dnsapp.data

import com.rb077858.dnsapp.data.model.DnsServer

/**
 * Picks which NextDNS profile the VPN should forward queries to.
 *
 * Primary signal is the admin's explicit `isActive` flag (set from the
 * admin web app). If that server has run out of its query cap and the
 * admin hasn't flipped the flag yet, fall back to the lowest-priority
 * enabled server that still has headroom, so ad-blocking keeps working
 * without needing a Cloud Function or automatic usage polling.
 */
object ActiveServerSelector {

    fun select(servers: List<DnsServer>): DnsServer? {
        val candidates = servers.filter { it.enabled }.sortedBy { it.priority }
        if (candidates.isEmpty()) return null

        val explicit = candidates.firstOrNull { it.isActive }
        if (explicit != null && explicit.queriesUsed < explicit.queryCap) {
            return explicit
        }

        val fallback = candidates.firstOrNull { it.queriesUsed < it.queryCap }
        if (fallback != null) return fallback

        // Every server is over cap: keep using the admin's chosen server
        // (or the first candidate) rather than dropping DNS entirely.
        return explicit ?: candidates.first()
    }
}
