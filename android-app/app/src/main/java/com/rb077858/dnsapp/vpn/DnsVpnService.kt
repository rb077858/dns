package com.rb077858.dnsapp.vpn

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import com.rb077858.dnsapp.data.ActiveServerSelector
import com.rb077858.dnsapp.data.FirestoreRepository
import com.rb077858.dnsapp.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TAG = "DnsVpnService"
private const val TUN_ADDRESS = "10.111.222.1"
private const val NOTIFICATION_CHANNEL_ID = "dns_vpn_status"
private const val NOTIFICATION_ID = 1
private const val TICK_INTERVAL_MS = 3 * 60 * 1000L // in-process fast path; WorkManager is the 15-min backstop

class DnsVpnService : VpnService() {

    private var tunInterface: ParcelFileDescriptor? = null
    private var proxy: DnsProxy? = null
    private var proxyThread: Thread? = null
    private var serviceScope: CoroutineScope? = null

    private val repository = FirestoreRepository()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopVpn()
            return START_NOT_STICKY
        }

        startForeground(NOTIFICATION_ID, buildNotification("מתחבר..."))
        startVpn()
        startTicker()
        return START_STICKY
    }

    private fun startVpn() {
        if (tunInterface != null) return

        val builder = Builder()
            .addAddress(TUN_ADDRESS, 32)
            .addDnsServer(TUN_ADDRESS)
            // Only the TUN's own address is routed into the tunnel, so system
            // DNS lookups are captured while all other app traffic keeps
            // using the normal network path untouched.
            .addRoute(TUN_ADDRESS, 32)
            .setSession("Personal DNS Switcher")
            .setMtu(1500)

        val established = builder.establish()
        if (established == null) {
            Log.e(TAG, "VpnService.Builder.establish() returned null")
            stopSelf()
            return
        }
        tunInterface = established

        val dnsProxy = DnsProxy(established) { socket -> protect(socket) }
        proxy = dnsProxy
        proxyThread = Thread({ dnsProxy.run() }, "dns-proxy-loop").apply { start() }
    }

    private fun startTicker() {
        if (serviceScope != null) return
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        serviceScope = scope
        scope.launch {
            while (true) {
                refreshActiveServer()
                delay(TICK_INTERVAL_MS)
            }
        }
    }

    private suspend fun refreshActiveServer() {
        try {
            val servers = repository.fetchDnsServers()
            val selected = ActiveServerSelector.select(servers)
            if (selected != null && selected.hostname != UpstreamResolver.currentHostname) {
                Log.i(TAG, "Switching upstream to ${selected.name} (${selected.hostname})")
                UpstreamResolver.update(selected.hostname, selected.name)
                updateNotification(selected.name)
            } else if (selected == null) {
                updateNotification("אין שרת זמין")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to refresh active server", e)
        }
    }

    private fun stopVpn() {
        serviceScope?.cancel()
        serviceScope = null
        proxy?.stop()
        proxy = null
        proxyThread = null
        tunInterface?.close()
        tunInterface = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() {
        // The user disabled the VPN from system settings.
        stopVpn()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }

    private fun buildNotification(status: String) =
        NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle("DNS Switcher פעיל")
            .setContentText(status)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE,
                )
            )
            .build()

    private fun updateNotification(status: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification("שרת פעיל: $status"))
    }

    companion object {
        const val ACTION_STOP = "com.rb077858.dnsapp.STOP_VPN"

        fun createNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "DNS VPN Status",
                NotificationManager.IMPORTANCE_LOW,
            )
            manager.createNotificationChannel(channel)
        }
    }
}
