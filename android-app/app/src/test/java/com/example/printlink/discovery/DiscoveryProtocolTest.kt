
package com.example.printlink.discovery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DiscoveryProtocolTest {

    private val nonce = "test-nonce"
    private val ip = "192.168.137.1"

    @Test
    fun validResponseIsAccepted() {
        val receiver = DiscoveryProtocol.parseResponse(
            "PLK_RECEIVER_V1|$nonce|ACICSTANCE Corner|5050",
            nonce,
            ip
        )

        assertNotNull(receiver)
        assertEquals("ACICSTANCE Corner", receiver!!.name)
        assertEquals(ip, receiver.ipAddress)
        assertEquals(5050, receiver.port)
    }

    @Test
    fun incorrectNonceIsRejected() {
        assertNull(
            DiscoveryProtocol.parseResponse(
                "PLK_RECEIVER_V1|wrong-nonce|ACICSTANCE Corner|5050",
                nonce,
                ip
            )
        )
    }

    @Test
    fun unsupportedProtocolIsRejected() {
        assertNull(
            DiscoveryProtocol.parseResponse(
                "PLK_RECEIVER_V2|$nonce|ACICSTANCE Corner|5050",
                nonce,
                ip
            )
        )
    }

    @Test
    fun missingFieldsAreRejected() {
        assertNull(
            DiscoveryProtocol.parseResponse(
                "PLK_RECEIVER_V1|$nonce",
                nonce,
                ip
            )
        )
    }

    @Test
    fun incorrectPortIsRejected() {
        assertNull(
            DiscoveryProtocol.parseResponse(
                "PLK_RECEIVER_V1|$nonce|ACICSTANCE Corner|8080",
                nonce,
                ip
            )
        )
    }

    @Test
    fun emptyReceiverNameIsRejected() {
        assertNull(
            DiscoveryProtocol.parseResponse(
                "PLK_RECEIVER_V1|$nonce| |5050",
                nonce,
                ip
            )
        )
    }

    @Test
    fun nonNumericPortIsRejected() {
        assertNull(
            DiscoveryProtocol.parseResponse(
                "PLK_RECEIVER_V1|$nonce|ACICSTANCE Corner|abc",
                nonce,
                ip
            )
        )
    }

    @Test
    fun excessivelyLongNameIsRejected() {
        val name = "A".repeat(101)

        assertNull(
            DiscoveryProtocol.parseResponse(
                "PLK_RECEIVER_V1|$nonce|$name|5050",
                nonce,
                ip
            )
        )
    }

    @Test
    fun unexpectedMessageIsRejected() {
        assertNull(
            DiscoveryProtocol.parseResponse(
                "Random UDP message",
                nonce,
                ip
            )
        )
    }

    @Test
    fun discoveryRequestFormatIsCorrect() {
        val request = DiscoveryProtocol.createRequest(nonce)

        assertEquals(
            "PLK_DISCOVER_V1|$nonce",
            request.toString(Charsets.UTF_8)
        )
    }
}
