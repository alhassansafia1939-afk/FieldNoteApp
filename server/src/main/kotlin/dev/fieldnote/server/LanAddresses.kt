package dev.fieldnote.server

import java.net.Inet4Address
import java.net.NetworkInterface

/** A local network address phones can reach, such as Wi-Fi or a phone hotspot. */
public data class LanAddress(
    val interfaceName: String,
    val displayName: String,
    val ip: String,
)

/** Finds the laptop's LAN addresses, ignoring loopback and virtual adapters. */
public object LanAddresses {
    private val virtualPrefixes = listOf(
        "docker", "veth", "br-", "virbr", "vmnet", "vboxnet", "utun", "awdl", "llw", "tun", "tap", "zt", "tailscale",
        "anpi", "ap1", "bridge", "gif", "stf", "ham",
    )
    private val virtualWords = listOf(
        "virtual",
        "vmware",
        "virtualbox",
        "hyper-v",
        "vpn",
        "docker",
        "loopback",
        "bluetooth"
    )

    /** Returns site-local IPv4 addresses of active physical interfaces, Wi-Fi and Ethernet first. */
    public fun detect(): List<LanAddress> {
        val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        return interfaces
            .filter { it.isUp && !it.isLoopback && !it.isVirtual && !isVirtualName(it.name, it.displayName.orEmpty()) }
            .flatMap { network ->
                network.inetAddresses.toList()
                    .filterIsInstance<Inet4Address>()
                    .filter { it.isSiteLocalAddress }
                    .map { LanAddress(network.name, network.displayName ?: network.name, it.hostAddress) }
            }
            .sortedBy { if (it.interfaceName.startsWith("en") || it.interfaceName.startsWith("wl")) 0 else 1 }
    }

    internal fun isVirtualName(name: String, displayName: String): Boolean {
        val lowerName = name.lowercase()
        val lowerDisplay = displayName.lowercase()
        return virtualPrefixes.any { lowerName.startsWith(it) } || virtualWords.any { lowerDisplay.contains(it) }
    }
}
