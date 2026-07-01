package com.rb077858.dnsapp.data

import com.google.firebase.firestore.FirebaseFirestore
import com.rb077858.dnsapp.data.model.DnsServer
import kotlinx.coroutines.tasks.await

class FirestoreRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {
    /**
     * A signed-in user is allowed to use the VPN only if the admin created
     * an enabled allowedUsers/{email} doc for them. Firestore security
     * rules independently enforce this for every dnsServers/config read,
     * so this check is for UI gating, not the sole line of defense.
     */
    suspend fun isAllowedUser(email: String): Boolean {
        return try {
            val doc = db.collection("allowedUsers").document(email.lowercase()).get().await()
            doc.exists() && (doc.getBoolean("enabled") ?: false)
        } catch (e: Exception) {
            false
        }
    }

    suspend fun fetchDnsServers(): List<DnsServer> {
        val snapshot = db.collection("dnsServers").get().await()
        return snapshot.documents.mapNotNull { doc ->
            doc.toObject(DnsServer::class.java)?.copy(id = doc.id)
        }
    }
}
