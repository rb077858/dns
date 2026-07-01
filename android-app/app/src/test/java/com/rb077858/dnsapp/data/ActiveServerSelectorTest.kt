package com.rb077858.dnsapp.data

import com.rb077858.dnsapp.data.model.DnsServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActiveServerSelectorTest {

    private fun server(
        id: String,
        isActive: Boolean = false,
        enabled: Boolean = true,
        priority: Long = 0,
        used: Long = 0,
        cap: Long = 300_000,
    ) = DnsServer(
        id = id,
        name = id,
        profileId = id,
        hostname = "$id.dns.nextdns.io",
        queriesUsed = used,
        queryCap = cap,
        isActive = isActive,
        enabled = enabled,
        priority = priority,
    )

    @Test
    fun `picks the explicit active server when it has headroom`() {
        val servers = listOf(
            server("a", isActive = true, used = 100),
            server("b", priority = 1),
        )
        assertEquals("a", ActiveServerSelector.select(servers)?.id)
    }

    @Test
    fun `falls back to lowest-priority server under cap when active server is exhausted`() {
        val servers = listOf(
            server("a", isActive = true, used = 300_000),
            server("b", priority = 1, used = 100),
            server("c", priority = 2, used = 0),
        )
        assertEquals("b", ActiveServerSelector.select(servers)?.id)
    }

    @Test
    fun `ignores disabled servers when falling back`() {
        val servers = listOf(
            server("a", isActive = true, used = 300_000),
            server("b", priority = 1, used = 0, enabled = false),
            server("c", priority = 2, used = 0),
        )
        assertEquals("c", ActiveServerSelector.select(servers)?.id)
    }

    @Test
    fun `keeps the active server if every server is over cap`() {
        val servers = listOf(
            server("a", isActive = true, used = 300_000),
            server("b", priority = 1, used = 300_000),
        )
        assertEquals("a", ActiveServerSelector.select(servers)?.id)
    }

    @Test
    fun `returns null when there are no enabled servers`() {
        val servers = listOf(server("a", enabled = false))
        assertNull(ActiveServerSelector.select(servers))
    }

    @Test
    fun `no explicit active server falls back to first candidate under cap`() {
        val servers = listOf(
            server("a", priority = 0, used = 300_000),
            server("b", priority = 1, used = 0),
        )
        assertEquals("b", ActiveServerSelector.select(servers)?.id)
    }
}
