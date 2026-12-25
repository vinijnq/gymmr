package com.gymmr.app.training

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** Whether the phone can reach the internet, now and every time that changes. */
object Connection {
    fun watch(context: Context): Flow<Boolean> = callbackFlow {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val listener = object : ConnectivityManager.NetworkCallback() {
            // Being on the gym's Wi-Fi is not the same as the Wi-Fi leading anywhere.
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                trySend(capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
            }

            override fun onLost(network: Network) {
                trySend(false)
            }
        }
        // Nothing is called when there is no network to begin with.
        trySend(manager.activeNetwork != null)
        manager.registerDefaultNetworkCallback(listener)
        awaitClose { manager.unregisterNetworkCallback(listener) }
    }.distinctUntilChanged()
}
