package com.rb077858.dnsapp.work

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkerParameters
import androidx.work.WorkManager
import androidx.work.Constraints
import com.rb077858.dnsapp.data.ActiveServerSelector
import com.rb077858.dnsapp.data.FirestoreRepository
import com.rb077858.dnsapp.vpn.UpstreamResolver
import java.util.concurrent.TimeUnit

private const val TAG = "ActiveServerCheckWorker"
private const val WORK_NAME = "active-server-check"

/**
 * Backstop for the VPN service's own in-process ticker: WorkManager's
 * periodic work has a hard 15-minute floor, so this exists to make sure
 * the upstream server pointer stays fresh even if the process was killed
 * and the VPN's coroutine ticker isn't running.
 */
class ActiveServerCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val repository = FirestoreRepository()

    override suspend fun doWork(): Result {
        return try {
            val servers = repository.fetchDnsServers()
            val selected = ActiveServerSelector.select(servers)
            if (selected != null) {
                UpstreamResolver.update(selected.hostname, selected.name)
            }
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Periodic active-server check failed", e)
            Result.retry()
        }
    }

    companion object {
        fun schedule(context: Context, policy: ExistingPeriodicWorkPolicy) {
            val request = PeriodicWorkRequestBuilder<ActiveServerCheckWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, policy, request)
        }
    }
}
