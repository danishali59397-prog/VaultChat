package com.example.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight zero-tracking connectivity observer backed by [ConnectivityManager.NetworkCallback].
 * Tracks only local device internet capability so offline encrypted messages can queue and auto-retry.
 */
class NetworkMonitor(context: Context) {

  private val connectivityManager =
    context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

  private val _isOnline = MutableStateFlow(checkCurrentlyOnline())
  val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

  private var registered = false

  private val networkCallback = object : ConnectivityManager.NetworkCallback() {
    override fun onAvailable(network: Network) {
      _isOnline.value = checkCurrentlyOnline()
    }

    override fun onLost(network: Network) {
      _isOnline.value = checkCurrentlyOnline()
    }

    override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
      _isOnline.value = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    override fun onUnavailable() {
      _isOnline.value = false
    }
  }

  init {
    register()
  }

  private fun register() {
    val cm = connectivityManager ?: return
    runCatching {
      cm.registerDefaultNetworkCallback(networkCallback)
      registered = true
    }
  }

  fun isCurrentlyOnline(): Boolean {
    val online = checkCurrentlyOnline()
    _isOnline.value = online
    return online
  }

  private fun checkCurrentlyOnline(): Boolean {
    val cm = connectivityManager ?: return false
    return runCatching {
      val network = cm.activeNetwork ?: return@runCatching false
      val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(false)
  }

  fun unregister() {
    if (!registered) return
    registered = false
    runCatching {
      connectivityManager?.unregisterNetworkCallback(networkCallback)
    }
  }
}
