package com.rb077858.dnsapp.vpn

/**
 * Holds the NextDNS hostname the running VPN should currently forward
 * queries to. A single process-wide instance is enough since only one
 * VPN tunnel can be active at a time; the DNS proxy loop reads this
 * field on every query, so switching servers never requires tearing
 * down and re-establishing the TUN interface (no reconnect flicker).
 */
object UpstreamResolver {
    @Volatile
    var currentHostname: String = ""

    @Volatile
    var currentServerName: String = ""

    fun update(hostname: String, serverName: String) {
        currentHostname = hostname
        currentServerName = serverName
    }
}
