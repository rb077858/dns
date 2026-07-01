package com.rb077858.dnsapp.vpn

/**
 * Minimal hand-rolled IPv4/UDP (de)serialization, just enough to pull a
 * DNS query payload out of a raw packet read from the VPN's TUN
 * interface and to wrap a DNS response back into a reply packet. No
 * external dependency is needed since IPv4/UDP headers are small,
 * fixed-layout structures.
 */
object DnsPacketCodec {

    data class ParsedUdpPacket(
        val sourceAddress: ByteArray,
        val destAddress: ByteArray,
        val sourcePort: Int,
        val destPort: Int,
        val payload: ByteArray,
    )

    /** Returns null for anything that isn't a well-formed IPv4/UDP packet. */
    fun parseIPv4Udp(packet: ByteArray, length: Int): ParsedUdpPacket? {
        if (length < 28) return null // IPv4 header (>=20) + UDP header (8)

        val versionAndIhl = packet[0].toInt() and 0xFF
        val version = versionAndIhl shr 4
        if (version != 4) return null

        val ihl = (versionAndIhl and 0x0F) * 4
        if (ihl < 20 || length < ihl + 8) return null

        val protocol = packet[9].toInt() and 0xFF
        if (protocol != 17) return null // UDP only

        val sourceAddress = packet.copyOfRange(12, 16)
        val destAddress = packet.copyOfRange(16, 20)

        val udpStart = ihl
        val sourcePort = readUShort(packet, udpStart)
        val destPort = readUShort(packet, udpStart + 2)
        val udpLength = readUShort(packet, udpStart + 4)

        val payloadStart = udpStart + 8
        val payloadLength = udpLength - 8
        if (payloadLength <= 0 || payloadStart + payloadLength > length) return null

        val payload = packet.copyOfRange(payloadStart, payloadStart + payloadLength)
        return ParsedUdpPacket(sourceAddress, destAddress, sourcePort, destPort, payload)
    }

    /**
     * Builds a reply packet with source/dest swapped relative to the
     * original query. UDP checksum is set to 0 (disabled), which is
     * valid for IPv4; only the mandatory IPv4 header checksum is computed.
     */
    fun buildIPv4UdpResponse(
        sourceAddress: ByteArray,
        destAddress: ByteArray,
        sourcePort: Int,
        destPort: Int,
        payload: ByteArray,
    ): ByteArray {
        val udpLength = 8 + payload.size
        val totalLength = 20 + udpLength
        val packet = ByteArray(totalLength)

        packet[0] = 0x45 // version 4, IHL 5 (no options)
        packet[1] = 0
        writeUShort(packet, 2, totalLength)
        writeUShort(packet, 4, 0) // identification
        writeUShort(packet, 6, 0x4000) // flags: don't fragment
        packet[8] = 64 // TTL
        packet[9] = 17 // protocol: UDP
        writeUShort(packet, 10, 0) // header checksum placeholder
        System.arraycopy(sourceAddress, 0, packet, 12, 4)
        System.arraycopy(destAddress, 0, packet, 16, 4)

        val ipChecksum = internetChecksum(packet, 0, 20)
        writeUShort(packet, 10, ipChecksum)

        val udpStart = 20
        writeUShort(packet, udpStart, sourcePort)
        writeUShort(packet, udpStart + 2, destPort)
        writeUShort(packet, udpStart + 4, udpLength)
        writeUShort(packet, udpStart + 6, 0) // UDP checksum disabled
        System.arraycopy(payload, 0, packet, udpStart + 8, payload.size)

        return packet
    }

    private fun readUShort(data: ByteArray, offset: Int): Int {
        return ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
    }

    private fun writeUShort(data: ByteArray, offset: Int, value: Int) {
        data[offset] = ((value shr 8) and 0xFF).toByte()
        data[offset + 1] = (value and 0xFF).toByte()
    }

    private fun internetChecksum(data: ByteArray, offset: Int, length: Int): Int {
        var sum = 0
        var i = offset
        val end = offset + length
        while (i < end - 1) {
            sum += readUShort(data, i)
            i += 2
        }
        if (i < end) {
            sum += (data[i].toInt() and 0xFF) shl 8
        }
        while (sum shr 16 != 0) {
            sum = (sum and 0xFFFF) + (sum shr 16)
        }
        return sum.inv() and 0xFFFF
    }
}
