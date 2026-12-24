package com.example.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight zero-tracking connectivity observer backed by [ConnectivityManager.NetworkCallback].
 * Tracks only local device internet capability and network switches so P2P & relay auto-recover.
 */
class NetworkMonitor(context: Context) {

  private val connectivityManager =
    context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

  private val _isOnline = MutableStateFlow(checkCurrentlyOnline())
  val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

  private val _networkChangedEvents = MutableSharedFlow<Long>(extraBufferCapacity = 16)
  val networkChangedEvents: SharedFlow<Long> = _networkChangedEvents.asSharedFlow()

  @Volatile
  private var lastTransportMask: Int = readTransportMask()

  @Volatile
  private var lastNetworkHandle: Long = readActiveNetworkHandle()

  private var registered = false

  private val networkCallback = object : ConnectivityManager.NetworkCallback() {
    override fun onAvailable(network: Network) {
      val online = checkCurrentlyOnline()
      _isOnline.value = online
      val handle = network.networkHandle
      val mask = readTransportMask()
      if (online && (handle != lastNetworkHandle || mask != lastTransportMask)) {
        lastNetworkHandle = handle
        lastTransportMask = mask
        _networkChangedEvents.tryEmit(System.currentTimeMillis())
      }
    }

    override fun onLost(network: Network) {
      val online = checkCurrentlyOnline()
      _isOnline.value = online
      if (!online) {
        lastNetworkHandle = 0L
        lastTransportMask = 0
      } else {
        lastNetworkHandle = readActiveNetworkHandle()
        lastTransportMask = readTransportMask()
        _networkChangedEvents.tryEmit(System.currentTimeMillis())
      }
    }

    override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
      val online = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
      _isOnline.value = online
      val mask = maskFromCaps(networkCapabilities)
      val handle = network.networkHandle
      if (online && (mask != lastTransportMask || handle != lastNetworkHandle)) {
        lastTransportMask = mask
        lastNetworkHandle = handle
        _networkChangedEvents.tryEmit(System.currentTimeMillis())
      }
    }

    override fun onUnavailable() {
      _isOnline.value = false
      lastNetworkHandle = 0L
      lastTransportMask = 0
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

  private fun readActiveNetworkHandle(): Long {
    val cm = connectivityManager ?: return 0L
    return runCatching { cm.activeNetwork?.networkHandle ?: 0L }.getOrDefault(0L)
  }

  private fun readTransportMask(): Int {
    val cm = connectivityManager ?: return 0
    return runCatching {
      val network = cm.activeNetwork ?: return@runCatching 0
      val caps = cm.getNetworkCapabilities(network) ?: return@runCatching 0
      maskFromCaps(caps)
    }.getOrDefault(0)
  }

  private fun maskFromCaps(caps: NetworkCapabilities): Int {
    var mask = 0
    if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) mask = mask or 1
    if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) mask = mask or 2
    if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) mask = mask or 4
    if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) mask = mask or 8
    return mask
  }

  fun unregister() {
    if (!registered) return
    registered = false
    runCatching {
      connectivityManager?.unregisterNetworkCallback(networkCallback)
    }
  }
}
