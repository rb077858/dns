package com.rb077858.dnsapp

import android.app.Application
import androidx.work.ExistingPeriodicWorkPolicy
import com.rb077858.dnsapp.vpn.DnsVpnService
import com.rb077858.dnsapp.work.ActiveServerCheckWorker

class DnsApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DnsVpnService.createNotificationChannel(this)
        // Backstop check in case the VPN service (and its own in-process
        // ticker) isn't currently running. WorkManager enforces a 15-minute
        // floor on periodic work, so this is a safety net, not the primary
        // switching mechanism.
        ActiveServerCheckWorker.schedule(this, ExistingPeriodicWorkPolicy.KEEP)
    }
}
