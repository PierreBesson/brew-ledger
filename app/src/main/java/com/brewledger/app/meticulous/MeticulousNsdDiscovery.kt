package com.brewledger.app.meticulous

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Discovers Meticulous Espresso machines on the local Wi-Fi network via mDNS/NSD.
 * Meticulous announces `<hostname>._meticulous._tcp.local.` per `meticulous-backend/src/zeroconf.rs`.
 */
class MeticulousNsdDiscovery(context: Context) {
    private val appContext = context.applicationContext

    fun discoverMachines(): Flow<List<DiscoveredMachine>> = callbackFlow {
        val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
        if (nsdManager == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val found = ConcurrentHashMap<String, DiscoveredMachine>()
        var discoveryActive = false

        val discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {
                discoveryActive = false
            }

            override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {
                discoveryActive = false
            }

            override fun onDiscoveryStarted(serviceType: String?) {
                discoveryActive = true
            }

            override fun onDiscoveryStopped(serviceType: String?) {
                discoveryActive = false
            }

            @Suppress("DEPRECATION")
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                val resolveListener = object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) = Unit

                    override fun onServiceResolved(resolved: NsdServiceInfo) {
                        val hostAddress = resolved.host?.hostAddress ?: return
                        val port = resolved.port.takeIf { it > 0 } ?: 80
                        val portSuffix = if (port == 80) "" else ":$port"
                        val baseUrl = "http://$hostAddress$portSuffix"
                        val name = resolved.serviceName?.takeIf { it.isNotBlank() } ?: hostAddress
                        found[baseUrl] = DiscoveredMachine(
                            name = name,
                            host = hostAddress,
                            port = port,
                            baseUrl = baseUrl
                        )
                        trySend(found.values.sortedBy { it.name.lowercase() })
                    }
                }
                try {
                    nsdManager.resolveService(serviceInfo, resolveListener)
                } catch (_: Exception) {
                    // Ignore transient NSD resolve collisions; next broadcast retries.
                }
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                val lostName = serviceInfo.serviceName ?: return
                val iterator = found.entries.iterator()
                var changed = false
                while (iterator.hasNext()) {
                    if (iterator.next().value.name == lostName) {
                        iterator.remove()
                        changed = true
                    }
                }
                if (changed) {
                    trySend(found.values.sortedBy { it.name.lowercase() })
                }
            }
        }

        try {
            nsdManager.discoverServices(
                METICULOUS_SERVICE_TYPE,
                NsdManager.PROTOCOL_DNS_SD,
                discoveryListener
            )
        } catch (_: Exception) {
            trySend(emptyList())
        }

        awaitClose {
            if (discoveryActive) {
                try {
                    nsdManager.stopServiceDiscovery(discoveryListener)
                } catch (_: Exception) {
                    // Already stopped.
                }
            }
        }
    }

    companion object {
        const val METICULOUS_SERVICE_TYPE = "_meticulous._tcp."
    }
}
