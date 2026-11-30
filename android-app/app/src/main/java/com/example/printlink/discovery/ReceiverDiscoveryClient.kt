
package com.example.printlink.discovery

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.util.UUID

class ReceiverDiscoveryClient(context: Context) {

    private val connectivityManager =
        context.applicationContext.getSystemService(
            Context.CONNECTIVITY_SERVICE
        ) as ConnectivityManager

    private data class WifiConnection(
        val network: Network,
        val localAddress: Inet4Address,
        val broadcastAddress: InetAddress
    )

    suspend fun discoverReceivers(): List<DiscoveredReceiver> =
        withContext(Dispatchers.IO) {

            val wifi = findWifiConnection()
                ?: throw IOException(
                    "Connect to a local Wi-Fi network first."
                )

            Log.i(
                "PrintLinkDiscovery",
                "Local IP: ${wifi.localAddress.hostAddress}"
            )

            Log.i(
                "PrintLinkDiscovery",
                "Broadcast IP: ${wifi.broadcastAddress.hostAddress}"
            )
            val receivers =
                linkedMapOf<String, DiscoveredReceiver>()

            val nonce = UUID.randomUUID().toString()

            val request =
                DiscoveryProtocol.createRequest(nonce)

            DatagramSocket(null).use { socket ->

                // Keep discovery on the local Wi-Fi network.
                wifi.network.bindSocket(socket)

                socket.broadcast = true

                socket.bind(
                    InetSocketAddress(wifi.localAddress, 0)
                )

                // Short receive intervals allow cancellation.
                socket.soTimeout = 250

                repeat(DiscoveryProtocol.MAX_ATTEMPTS) {

                    ensureActive()

                    val requestPacket = DatagramPacket(
                        request,
                        request.size,
                        wifi.broadcastAddress,
                        DiscoveryProtocol.DISCOVERY_PORT
                    )

                    socket.send(requestPacket)
                    Log.i(
                        "PrintLinkDiscovery",
                        "Sent discovery request to " +
                            "${requestPacket.address.hostAddress}:" +
                            "${requestPacket.port} " +
                            "from local port ${socket.localPort}"
                    )              

                    val deadline =
                        SystemClock.elapsedRealtime() +
                            DiscoveryProtocol.TIMEOUT_MS

                    while (
                        SystemClock.elapsedRealtime() < deadline
                    ) {

                        ensureActive()

                        val buffer = ByteArray(
                            DiscoveryProtocol.BUFFER_SIZE + 1
                        )

                        val responsePacket = DatagramPacket(
                            buffer,
                            buffer.size
                        )

                        try {
                            socket.receive(responsePacket)
                            Log.i(
                                "PrintLinkDiscovery",
                                "Received UDP packet from " +
                                    "${responsePacket.address.hostAddress}:" +
                                    "${responsePacket.port}"
                            )                            
                        } catch (_: SocketTimeoutException) {
                            continue
                        }

                        if (
                            responsePacket.length >
                            DiscoveryProtocol.BUFFER_SIZE
                        ) {
                            continue
                        }

                        if (
                            responsePacket.port !=
                            DiscoveryProtocol.DISCOVERY_PORT
                        ) {
                            continue
                        }

                        val sourceAddress =
                            responsePacket.address as? Inet4Address
                                ?: continue

                        if (
                            sourceAddress.isLoopbackAddress ||
                            sourceAddress.isAnyLocalAddress ||
                            sourceAddress.isMulticastAddress
                        ) {
                            continue
                        }

                        val sourceIp =
                            sourceAddress.hostAddress ?: continue

                        val response = String(
                            responsePacket.data,
                            responsePacket.offset,
                            responsePacket.length,
                            Charsets.UTF_8
                        )
                        Log.i(
                            "PrintLinkDiscovery",
                            "Raw response: $response"
                        )                        

                        val receiver =
                            DiscoveryProtocol.parseResponse(
                                response = response,
                                expectedNonce = nonce,
                                sourceIp = sourceIp
                            ) ?: continue

                        receivers[receiver.endpoint] = receiver
                    }
                }
            }

            receivers.values.sortedWith(
                compareBy<DiscoveredReceiver> { it.name }
                    .thenBy { it.ipAddress }
            )
        }

    @Suppress("DEPRECATION")
    private fun findWifiConnection(): WifiConnection? {

        for (network in connectivityManager.allNetworks) {

            val capabilities =
                connectivityManager
                    .getNetworkCapabilities(network)
                    ?: continue

            if (
                !capabilities.hasTransport(
                    NetworkCapabilities.TRANSPORT_WIFI
                )
            ) {
                continue
            }

            if (
                capabilities.hasTransport(
                    NetworkCapabilities.TRANSPORT_VPN
                )
            ) {
                continue
            }

            val properties =
                connectivityManager.getLinkProperties(network)
                    ?: continue

            for (linkAddress in properties.linkAddresses) {

                val localAddress =
                    linkAddress.address as? Inet4Address
                        ?: continue

                if (
                    localAddress.isLoopbackAddress ||
                    localAddress.isAnyLocalAddress ||
                    localAddress.isLinkLocalAddress
                ) {
                    continue
                }

                val prefixLength = linkAddress.prefixLength

                if (prefixLength !in 1..30) continue

                val broadcastAddress = calculateBroadcastAddress(
                    localAddress,
                    prefixLength
                )

                return WifiConnection(
                    network = network,
                    localAddress = localAddress,
                    broadcastAddress = broadcastAddress
                )
            }
        }

        return null
    }

    private fun calculateBroadcastAddress(
        address: Inet4Address,
        prefixLength: Int
    ): InetAddress {

        val bytes = address.address

        val ip = bytes.fold(0L) { result, byte ->
            (result shl 8) or (byte.toLong() and 0xFF)
        }

        val mask =
            (0xFFFFFFFFL shl (32 - prefixLength)) and
                0xFFFFFFFFL

        val broadcast =
            ip or (mask.inv() and 0xFFFFFFFFL)

        return InetAddress.getByAddress(
            byteArrayOf(
                (broadcast shr 24).toByte(),
                (broadcast shr 16).toByte(),
                (broadcast shr 8).toByte(),
                broadcast.toByte()
            )
        )
    }
}
