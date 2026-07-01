package com.rb077858.dnsapp.vpn

import java.net.InetAddress
import java.net.Socket
import javax.net.SocketFactory

/**
 * Wraps socket creation so every socket OkHttp opens for the upstream DoH
 * call is handed to VpnService.protect(), which routes it outside the
 * VPN tunnel. Without this, the DoH request would itself get captured by
 * the TUN interface and loop back into the proxy forever.
 */
class ProtectingSocketFactory(private val protect: (Socket) -> Boolean) : SocketFactory() {

    override fun createSocket(): Socket = Socket().also { protect(it) }

    override fun createSocket(host: String, port: Int): Socket =
        Socket().also { protect(it); it.connect(java.net.InetSocketAddress(host, port)) }

    override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
        Socket().also {
            protect(it)
            it.bind(java.net.InetSocketAddress(localHost, localPort))
            it.connect(java.net.InetSocketAddress(host, port))
        }

    override fun createSocket(host: InetAddress, port: Int): Socket =
        Socket().also { protect(it); it.connect(java.net.InetSocketAddress(host, port)) }

    override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
        Socket().also {
            protect(it)
            it.bind(java.net.InetSocketAddress(localAddress, localPort))
            it.connect(java.net.InetSocketAddress(address, port))
        }
}
