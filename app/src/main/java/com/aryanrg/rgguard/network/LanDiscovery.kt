package com.aryanrg.rgguard.network

import java.io.File
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

data class LanDevice(
    val ip: String,
    val mac: String?,
    val hostname: String?,
    val openPorts: List<Int>,
    val isThisDevice: Boolean
)

data class LanScanResult(
    val localIp: String?,
    val subnet: String?,
    val devices: List<LanDevice>,
    val note: String
)

/**
 * Local network device discovery without root: reads the ARP table
 * (devices the phone has already talked to) and TCP-probes the /24
 * subnet on common ports. Only your own LAN is scanned, only when you
 * tap Scan. Some devices hide from probes — absence is not proof.
 */
object LanDiscovery {

    private val probePorts = listOf(80, 443, 53, 22, 445, 8080, 8008, 554)

    fun localIpv4(): String? {
        return try {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                ?.hostAddress
        } catch (e: Exception) {
            null
        }
    }

    private fun arpTable(): Map<String, String> {
        val result = mutableMapOf<String, String>()
        try {
            File("/proc/net/arp").readLines().drop(1).forEach { line ->
                val cols = line.split(Regex("\\s+"))
                if (cols.size >= 4 && cols[3] != "00:00:00:00:00:00") {
                    result[cols[0]] = cols[3]
                }
            }
        } catch (e: Exception) {
            // ARP table not readable on some Android versions.
        }
        return result
    }

    fun scan(): LanScanResult {
        val local = localIpv4()
            ?: return LanScanResult(null, null, emptyList(),
                "No Wi-Fi/LAN connection found. Connect to Wi-Fi and scan again.")
        val prefix = local.substringBeforeLast('.')
        val arp = arpTable()
        val pool = Executors.newFixedThreadPool(48)
        val found = java.util.Collections.synchronizedList(mutableListOf<LanDevice>())
        try {
            val futures = (1..254).map { host ->
                pool.submit {
                    val ip = "$prefix.$host"
                    val open = mutableListOf<Int>()
                    for (port in probePorts) {
                        try {
                            Socket().use { socket ->
                                socket.connect(InetSocketAddress(ip, port), 250)
                                open += port
                            }
                        } catch (e: Exception) {
                            // closed/filtered
                        }
                    }
                    val reachable = open.isNotEmpty() || ip in arp || ip == local ||
                        try { InetAddress.getByName(ip).isReachable(300) } catch (e: Exception) { false }
                    if (reachable) {
                        val hostname = try {
                            InetAddress.getByName(ip).canonicalHostName
                                .takeIf { it != ip }
                        } catch (e: Exception) { null }
                        found += LanDevice(ip, arp[ip], hostname, open.sorted(), ip == local)
                    }
                }
            }
            futures.forEach { it.get(60, TimeUnit.SECONDS) }
        } finally {
            pool.shutdownNow()
        }
        val devices = found.sortedBy { it.ip.substringAfterLast('.').toIntOrNull() ?: 0 }
        return LanScanResult(
            localIp = local,
            subnet = "$prefix.0/24",
            devices = devices,
            note = "Scanned $prefix.0/24 from this phone. Devices that block probes may not appear. " +
                "Unknown device? Check your router's client list and change the Wi-Fi password if needed."
        )
    }
}
