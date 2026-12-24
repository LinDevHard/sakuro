package com.rinwave.sakuro.core.network

import android.content.Context
import android.net.wifi.WifiManager

/** Holds a Wi-Fi multicast lock, which costs battery, only for the length of a search. */
class WifiMulticastGuard(context: Context) : MulticastGuard {

    private val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    override fun hold(): AutoCloseable {
        val lock = wifi?.createMulticastLock("sakuro-discovery") ?: return AutoCloseable {}
        lock.setReferenceCounted(false)
        lock.acquire()
        return AutoCloseable { lock.release() }
    }
}
