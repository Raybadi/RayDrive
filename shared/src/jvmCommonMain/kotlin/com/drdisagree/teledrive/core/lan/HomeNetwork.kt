package com.drdisagree.teledrive.core.lan

import java.net.NetworkInterface
import java.net.Inet4Address
import java.net.InetAddress

/** This device's own address in the network it shares with others at home; null without one. */
object HomeNetwork {

    fun address(): InetAddress? = runCatching { NetworkInterface.getNetworkInterfaces().toList() }.getOrDefault(emptyList())
        .filter { runCatching { it.isUp && !it.isLoopback && !it.isVirtual && !it.isPointToPoint }.getOrDefault(false) }
        .filterNot { link -> NOT_HOME.any { link.name.startsWith(it, ignoreCase = true) } }
        .flatMap { link -> link.inetAddresses.toList().filter { it is Inet4Address && it.isSiteLocalAddress }.map { link.name to it } }
        .minByOrNull { (name, _) -> if (WIRELESS.any { name.startsWith(it, ignoreCase = true) }) 0 else 1 }
        ?.second

    private val WIRELESS = listOf("wlan", "wl", "swlan", "ap", "en")

    /** Mobile data, VPNs and the networks of containers and virtual machines. */
    private val NOT_HOME = listOf("rmnet", "ccmni", "tun", "tap", "ppp", "wg", "docker", "br-", "veth", "virbr", "vbox", "vmnet", "utun")
}
