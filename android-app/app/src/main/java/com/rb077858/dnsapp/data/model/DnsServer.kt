package com.rb077858.dnsapp.data.model

// Mirrors the shape of a dnsServers/{id} document written by the admin
// web app. Firestore's toObject() maps fields by name using this
// no-arg-constructor-friendly data class.
data class DnsServer(
    val id: String = "",
    val name: String = "",
    val profileId: String = "",
    val hostname: String = "",
    val queriesUsed: Long = 0,
    val queryCap: Long = 300_000,
    val isActive: Boolean = false,
    val enabled: Boolean = true,
    val priority: Long = 0,
)
