package com.aryanrg.rgguard.threat

data class IpReport(
    val ip: String,
    val category: String,
    val riskScore: Int, // 0 safe .. 100 dangerous, local evidence only
    val reasons: List<String>
)

/**
 * Local IP reputation: classification from on-device knowledge only.
 * No cloud lookup, no telemetry. "Public / unknown" means RG Guard has
 * no local evidence about the address — it is NOT called safe or bad.
 */
object IpReputation {

    private val knownDns = mapOf(
        "1.1.1.1" to "Cloudflare DNS", "1.0.0.1" to "Cloudflare DNS",
        "8.8.8.8" to "Google DNS", "8.8.4.4" to "Google DNS",
        "9.9.9.9" to "Quad9 DNS", "149.112.112.112" to "Quad9 DNS",
        "94.140.14.14" to "AdGuard DNS", "94.140.15.15" to "AdGuard DNS",
        "208.67.222.222" to "OpenDNS", "208.67.220.220" to "OpenDNS"
    )

    fun check(input: String): IpReport {
        val ip = input.trim()
        val parts = ip.split('.')
        if (parts.size != 4 || parts.any { it.toIntOrNull() == null || it.toInt() !in 0..255 }) {
            return IpReport(ip, "Invalid IPv4 address", 0,
                listOf("Enter a valid IPv4 address like 192.168.1.1 (IPv6 reputation is not supported locally yet)"))
        }
        val (a, b, c, d) = parts.map { it.toInt() }
        knownDns[ip]?.let {
            return IpReport(ip, "Known public DNS resolver", 5,
                listOf("$it — a well-known DNS service. Normal to see in network logs."))
        }
        return when {
            a == 127 -> IpReport(ip, "Loopback (this device)", 0,
                listOf("Traffic to itself; never leaves the phone."))
            a == 10 || (a == 172 && b in 16..31) || (a == 192 && b == 168) ->
                IpReport(ip, "Private LAN address", 10,
                    listOf("Inside your home/office network (RFC1918). Check the LAN tab to see which device this is."))
            a == 169 && b == 254 -> IpReport(ip, "Link-local", 20,
                listOf("Auto-assigned when DHCP fails; can indicate network problems or spoofing on LAN."))
            a == 100 && b in 64..127 -> IpReport(ip, "Carrier-grade NAT", 15,
                listOf("Your mobile operator's shared NAT range (RFC6598); many users share these."))
            a in 224..239 -> IpReport(ip, "Multicast", 15,
                listOf("One-to-many streaming/discovery traffic, normal on LAN."))
            a >= 240 || ip == "255.255.255.255" -> IpReport(ip, "Reserved / broadcast", 30,
                listOf("Reserved range; should not appear as a normal internet destination."))
            a == 0 -> IpReport(ip, "Reserved (software)", 30,
                listOf("0.0.0.0/8 is reserved and not a valid internet destination."))
            else -> IpReport(ip, "Public internet address — unknown locally", 40,
                listOf(
                    "RG Guard has no local evidence about this address (no cloud lookup by design).",
                    "Check the Network tab: which app contacted it, and was the domain blocked?",
                    "A public IP alone is not proof of malware."
                ))
        }.also { _ -> require(c in 0..255 && d in 0..255) }
    }
}
