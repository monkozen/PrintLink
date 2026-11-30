package com.example.printlink.discovery

data class DiscoveredReceiver(
    val name: String,
    val ipAddress: String,
    val port: Int
) {
    val endpoint: String
        get() = "$ipAddress:$port"
}