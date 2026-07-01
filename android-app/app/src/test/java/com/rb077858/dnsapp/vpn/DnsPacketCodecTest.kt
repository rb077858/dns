package com.rb077858.dnsapp.vpn

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DnsPacketCodecTest {

    private fun buildQueryPacket(
        srcAddr: ByteArray = byteArrayOf(10, 111, 222, 5),
        dstAddr: ByteArray = byteArrayOf(10, 111, 222, 1),
        srcPort: Int = 54321,
        dstPort: Int = 53,
        payload: ByteArray,
    ): ByteArray {
        // Reuse buildIPv4UdpResponse to construct a well-formed query packet
        // too: it's just an IPv4/UDP packet, direction doesn't matter to the codec.
        return DnsPacketCodec.buildIPv4UdpResponse(srcAddr, dstAddr, srcPort, dstPort, payload)
    }

    @Test
    fun `parses a well-formed UDP DNS query`() {
        val payload = byteArrayOf(1, 2, 3, 4, 5)
        val packet = buildQueryPacket(payload = payload)

        val parsed = DnsPacketCodec.parseIPv4Udp(packet, packet.size)

        assertArrayEquals(byteArrayOf(10, 111, 222, 5), parsed?.sourceAddress)
        assertArrayEquals(byteArrayOf(10, 111, 222, 1), parsed?.destAddress)
        assertEquals(54321, parsed?.sourcePort)
        assertEquals(53, parsed?.destPort)
        assertArrayEquals(payload, parsed?.payload)
    }

    @Test
    fun `round trips a response back to the original querying address and port`() {
        val queryPayload = byteArrayOf(9, 9, 9)
        val query = buildQueryPacket(payload = queryPayload)
        val parsedQuery = DnsPacketCodec.parseIPv4Udp(query, query.size)!!

        val responsePayload = byteArrayOf(1, 1, 2, 2, 3, 3)
        val response = DnsPacketCodec.buildIPv4UdpResponse(
            sourceAddress = parsedQuery.destAddress,
            destAddress = parsedQuery.sourceAddress,
            sourcePort = parsedQuery.destPort,
            destPort = parsedQuery.sourcePort,
            payload = responsePayload,
        )

        val parsedResponse = DnsPacketCodec.parseIPv4Udp(response, response.size)
        assertArrayEquals(byteArrayOf(10, 111, 222, 1), parsedResponse?.sourceAddress)
        assertArrayEquals(byteArrayOf(10, 111, 222, 5), parsedResponse?.destAddress)
        assertEquals(53, parsedResponse?.sourcePort)
        assertEquals(54321, parsedResponse?.destPort)
        assertArrayEquals(responsePayload, parsedResponse?.payload)
    }

    @Test
    fun `rejects packets shorter than a minimal IPv4+UDP header`() {
        assertNull(DnsPacketCodec.parseIPv4Udp(ByteArray(10), 10))
    }

    @Test
    fun `rejects non-IPv4 packets`() {
        val packet = buildQueryPacket(payload = byteArrayOf(1))
        packet[0] = 0x65 // version 6 in the high nibble
        assertNull(DnsPacketCodec.parseIPv4Udp(packet, packet.size))
    }
}
