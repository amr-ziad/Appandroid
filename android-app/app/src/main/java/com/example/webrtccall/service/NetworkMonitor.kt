package com.example.webrtccall.service

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Log

/**
 * Detects Wi-Fi <-> Cellular network switches during an active WebRTC call
 * so the ViewModel can trigger a seamless ICE Restart.
 */
class NetworkMonitor(
    context: Context,
    private val onNetworkSwitched: () -> Unit
) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private var activeNetworkId: Long? = null
    private var registered = false

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val handle = network.networkHandle
            val previous = activeNetworkId
            activeNetworkId = handle
            if (previous != null && previous != handle) {
                Log.d(TAG, "Network switched ($previous -> $handle), triggering ICE restart")
                onNetworkSwitched()
            }
        }
    }

    fun start() {
        if (registered) return
        runCatching {
            activeNetworkId = connectivityManager.activeNetwork?.networkHandle
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                connectivityManager.registerDefaultNetworkCallback(callback)
            } else {
                val request = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build()
                connectivityManager.registerNetworkCallback(request, callback)
            }
            registered = true
        }.onFailure {
            Log.w(TAG, "Failed to register network callback", it)
        }
    }

    fun stop() {
        if (!registered) return
        runCatching {
            connectivityManager.unregisterNetworkCallback(callback)
        }
        registered = false
        activeNetworkId = null
    }

    companion object {
        private const val TAG = "NetworkMonitor"
    }
}
