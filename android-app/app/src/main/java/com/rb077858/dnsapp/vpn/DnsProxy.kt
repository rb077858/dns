package com.rb077858.dnsapp.vpn

import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.Socket
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

private const val TAG = "DnsProxy"
private val DNS_MESSAGE_MEDIA_TYPE = "application/dns-message".toMediaType()

/**
 * Reads raw packets off the VPN's TUN file descriptor, forwards any
 * UDP/53 payload to the current upstream NextDNS profile over DNS-over-
 * HTTPS, and writes the response back as a synthetic UDP/IP packet.
 * Non-DNS traffic never reaches here: only the TUN's own address is
 * routed into the tunnel (see DnsVpnService), so this loop only ever
 * sees DNS queries.
 */
class DnsProxy(
    private val vpnInterface: ParcelFileDescriptor,
    protectSocket: (Socket) -> Boolean,
) {
    private val running = AtomicBoolean(false)
    private val executor: ExecutorService = Executors.newCachedThreadPool()
    private val outputLock = Any()

    private val httpClient = OkHttpClient.Builder()
        .socketFactory(ProtectingSocketFactory(protectSocket))
        .build()

    /** Blocks the calling thread until [stop] is called; run this off the main thread. */
    fun run() {
        running.set(true)
        val input = FileInputStream(vpnInterface.fileDescriptor)
        val output = FileOutputStream(vpnInterface.fileDescriptor)
        val buffer = ByteArray(32_767)

        while (running.get()) {
            val length = try {
                input.read(buffer)
            } catch (e: IOException) {
                if (running.get()) Log.w(TAG, "TUN read failed", e)
                break
            }
            if (length <= 0) continue

            val packet = buffer.copyOf(length)
            val parsed = DnsPacketCodec.parseIPv4Udp(packet, length) ?: continue
            if (parsed.destPort != 53) continue

            executor.execute { handleQuery(parsed, output) }
        }
    }

    fun stop() {
        running.set(false)
        executor.shutdown()
    }

    private fun handleQuery(parsed: DnsPacketCodec.ParsedUdpPacket, output: FileOutputStream) {
        val hostname = UpstreamResolver.currentHostname
        if (hostname.isBlank()) return

        try {
            val responsePayload = forwardToDoh(hostname, parsed.payload) ?: return
            val responsePacket = DnsPacketCodec.buildIPv4UdpResponse(
                sourceAddress = parsed.destAddress,
                destAddress = parsed.sourceAddress,
                sourcePort = parsed.destPort,
                destPort = parsed.sourcePort,
                payload = responsePayload,
            )
            synchronized(outputLock) { output.write(responsePacket) }
        } catch (e: Exception) {
            Log.w(TAG, "DNS forward failed for $hostname", e)
        }
    }

    private fun forwardToDoh(hostname: String, dnsQuery: ByteArray): ByteArray? {
        val request = Request.Builder()
            .url("https://$hostname/dns-query")
            .post(dnsQuery.toRequestBody(DNS_MESSAGE_MEDIA_TYPE))
            .header("Accept", "application/dns-message")
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            return response.body?.bytes()
        }
    }
}
