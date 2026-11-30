
package com.example.printlink.discovery

object DiscoveryProtocol {

    const val DISCOVERY_PORT = 5051
    const val TRANSFER_PORT = 5050

    const val REQUEST_MAGIC = "PLK_DISCOVER_V1"
    const val RESPONSE_MAGIC = "PLK_RECEIVER_V1"

    const val TIMEOUT_MS = 3000
    const val MAX_ATTEMPTS = 2
    const val BUFFER_SIZE = 1024

    fun createRequest(nonce: String): ByteArray {
        return "$REQUEST_MAGIC|$nonce"
            .toByteArray(Charsets.UTF_8)
    }

    fun parseResponse(
        response: String,
        expectedNonce: String,
        sourceIp: String
    ): DiscoveredReceiver? {

        val parts = response.split("|")

        if (parts.size != 4) return null

        if (parts[0] != RESPONSE_MAGIC) return null

        if (parts[1] != expectedNonce) return null

        val receiverName = parts[2].trim()

        if (receiverName.isBlank()) return null

        if (receiverName.length > 100) return null

        if (receiverName.any { it.isISOControl() }) return null

        val port = parts[3].toIntOrNull() ?: return null

        if (port != TRANSFER_PORT) return null

        return DiscoveredReceiver(
            name = receiverName,
            ipAddress = sourceIp,
            port = port
        )
    }
}
