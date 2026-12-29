package com.aryanrg.rgguard.wireguard

import android.content.Context
import com.aryanrg.rgguard.logs.CryptoStore
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

data class WireGuardPeer(
    val publicKey: String,
    val endpoint: String?,
    val allowedIps: List<String>,
    val persistentKeepalive: Int?
)

data class WireGuardConfig(
    val name: String,
    val addresses: List<String>,
    val dnsServers: List<String>,
    val mtu: Int?,
    val peers: List<WireGuardPeer>,
    val hasPrivateKey: Boolean,
    val hasPresharedKey: Boolean
) {
    val endpoint: String? get() = peers.firstOrNull()?.endpoint
}

/**
 * WireGuard .conf import, validation and status.
 *
 * The config (which contains the private key) is stored AES-256-GCM
 * encrypted via Android Keystore, never in plain text, never logged.
 *
 * Honest limit: Android has ONE VPN slot, already used by the RG Guard
 * firewall. RG Guard therefore imports/validates/stores the config and
 * reports endpoint reachability, but does not pretend to run the tunnel
 * at the same time as the firewall.
 */
object WireGuardConfigParser {

    fun parse(name: String, text: String): WireGuardConfig {
        var section = ""
        var privateKey: String? = null
        var addresses = listOf<String>()
        var dns = listOf<String>()
        var mtu: Int? = null
        val peers = mutableListOf<WireGuardPeer>()
        var peerKey: String? = null
        var peerEndpoint: String? = null
        var peerAllowed = listOf<String>()
        var peerKeepalive: Int? = null
        var peerPsk = false
        var hasPsk = false

        fun flushPeer() {
            peerKey?.let {
                peers += WireGuardPeer(it, peerEndpoint, peerAllowed, peerKeepalive)
            }
            peerKey = null; peerEndpoint = null; peerAllowed = emptyList()
            peerKeepalive = null; peerPsk = false
        }

        for (raw in text.lineSequence()) {
            val line = raw.substringBefore('#').substringBefore(';').trim()
            if (line.isEmpty()) continue
            if (line.startsWith("[") && line.endsWith("]")) {
                if (section.equals("Peer", true)) flushPeer()
                section = line.trim('[', ']').trim()
                continue
            }
            val eq = line.indexOf('=')
            if (eq < 0) continue
            val key = line.substring(0, eq).trim().lowercase()
            val value = line.substring(eq + 1).trim()
            when (section.lowercase()) {
                "interface" -> when (key) {
                    "privatekey" -> privateKey = value
                    "address" -> addresses = splitList(value)
                    "dns" -> dns = splitList(value)
                    "mtu" -> mtu = value.toIntOrNull()
                }
                "peer" -> when (key) {
                    "publickey" -> peerKey = value
                    "presharedkey" -> { peerPsk = true; hasPsk = true }
                    "endpoint" -> peerEndpoint = value
                    "allowedips" -> peerAllowed = splitList(value)
                    "persistentkeepalive" -> peerKeepalive = value.toIntOrNull()
                }
            }
        }
        if (section.equals("Peer", true)) flushPeer()

        require(!privateKey.isNullOrBlank()) { "No [Interface] PrivateKey found — not a WireGuard config" }
        require(isWireGuardKey(privateKey!!)) { "PrivateKey is not a valid WireGuard key (44-char base64, 32 bytes)" }
        require(addresses.isNotEmpty()) { "No [Interface] Address found" }
        require(peers.isNotEmpty()) { "No [Peer] section found" }
        peers.forEach { peer ->
            require(isWireGuardKey(peer.publicKey)) { "Peer PublicKey is not a valid WireGuard key" }
            require(peer.allowedIps.isNotEmpty()) { "Peer has no AllowedIPs" }
        }
        return WireGuardConfig(name, addresses, dns, mtu, peers, true, hasPsk)
    }

    private fun splitList(value: String): List<String> =
        value.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    /** WireGuard keys are 32 bytes, base64-encoded (44 chars with padding). */
    fun isWireGuardKey(key: String): Boolean {
        if (key.length != 44) return false
        return try {
            java.util.Base64.getDecoder().decode(key).size == 32
        } catch (e: Exception) {
            false
        }
    }
}

class WireGuardStore(context: Context) {
    private val file = File(context.filesDir, "wireguard_config.enc")
    private val meta = context.getSharedPreferences("wireguard", Context.MODE_PRIVATE)

    fun save(name: String, text: String): WireGuardConfig {
        val config = WireGuardConfigParser.parse(name, text)
        file.writeBytes(CryptoStore.encrypt(text.toByteArray(Charsets.UTF_8)))
        meta.edit()
            .putString("name", config.name)
            .putString("endpoint", config.endpoint)
            .putString("addresses", config.addresses.joinToString(", "))
            .putString("dns", config.dnsServers.joinToString(", "))
            .putString("allowed", config.peers.flatMap { it.allowedIps }.joinToString(", "))
            .putInt("peers", config.peers.size)
            .putBoolean("psk", config.hasPresharedKey)
            .putLong("imported_at", System.currentTimeMillis())
            .apply()
        return config
    }

    fun summary(): String? {
        val name = meta.getString("name", null) ?: return null
        if (!file.exists()) return null
        return buildString {
            appendLine("Config: $name")
            appendLine("Endpoint: ${meta.getString("endpoint", "—")}")
            appendLine("Address: ${meta.getString("addresses", "—")}")
            appendLine("DNS: ${(meta.getString("dns", "—") ?: "—").ifBlank { "—" }}")
            appendLine("AllowedIPs: ${meta.getString("allowed", "—")}")
            appendLine("Peers: ${meta.getInt("peers", 0)} · PresharedKey: ${if (meta.getBoolean("psk", false)) "yes" else "no"}")
            append("Private key: stored encrypted (Android Keystore), never shown")
        }
    }

    fun endpoint(): String? = meta.getString("endpoint", null)

    fun clear() {
        file.delete()
        meta.edit().clear().apply()
    }

    /**
     * Endpoint status: resolve host + send one UDP probe. WireGuard servers
     * silently drop unauthenticated packets, so "no reply" is normal; this
     * only proves DNS resolution and that the UDP path is not blocked
     * locally. Reported honestly as such.
     */
    fun probeEndpoint(): String {
        val endpoint = endpoint() ?: return "No config imported."
        val host = endpoint.substringBeforeLast(':').trim('[', ']')
        val port = endpoint.substringAfterLast(':').toIntOrNull()
            ?: return "Endpoint has no valid port: $endpoint"
        return try {
            val address = InetAddress.getByName(host)
            DatagramSocket().use { socket ->
                socket.soTimeout = 1500
                val probe = ByteArray(32)
                socket.send(DatagramPacket(probe, probe.size, address, port))
            }
            "Endpoint $host:$port resolves (${address.hostAddress}) and UDP probe sent. " +
                "WireGuard servers ignore unauthenticated packets, so no reply is expected."
        } catch (e: Exception) {
            "Endpoint check failed: ${e.message}"
        }
    }
}
