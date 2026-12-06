package com.schoolx.schoolxmessenger.core.service

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// [2026-12-03] Fixed "No internet connection" while the phone was online: losing ONE network (Wi-Fi ↔ mobile data
// switch, the emulator's virtual network) used to mark the whole phone offline, and every screen then refused to
// load. Now the state is worked out again from the network the phone is actually using, on every change, and
// checkNow() asks Android directly before a screen gives up.
object NetworkMonitor {

    private val _isConnected = MutableStateFlow(true)
    val isConnectedFlow: StateFlow<Boolean> = _isConnected.asStateFlow()
    @Volatile private var cm: ConnectivityManager? = null

    val isConnected: Boolean
        get() = _isConnected.value

    /** online right now? (asks Android, and updates the remembered state) */
    fun checkNow(): Boolean {
        val c = cm ?: return true   // not set up: let the request try
        val online = c.allNetworks.any { n -> c.getNetworkCapabilities(n)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true }
            || c.getNetworkCapabilities(c.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        _isConnected.value = online
        return online
    }

    fun init(context: Context) {
        val c = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        cm = c
        checkNow()

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        c.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                _isConnected.value = true
            }

            override fun onLost(network: Network) {
                // another network (Wi-Fi or mobile data) may still be up: look again instead of assuming offline
                checkNow()
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) _isConnected.value = true
            }
        })
    }
}
