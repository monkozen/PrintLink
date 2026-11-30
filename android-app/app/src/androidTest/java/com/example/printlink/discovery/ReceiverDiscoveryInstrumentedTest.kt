
package com.example.printlink.discovery

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReceiverDiscoveryInstrumentedTest {

    @Test
    fun discoverReceiver() = runBlocking {

        val context = InstrumentationRegistry
            .getInstrumentation()
            .targetContext

        val client = ReceiverDiscoveryClient(context)

        val receivers = client.discoverReceivers()

        Log.i(
            "PrintLinkDiscovery",
            "Found ${receivers.size} receiver(s)"
        )

        receivers.forEach { receiver ->
            Log.i(
                "PrintLinkDiscovery",
                "${receiver.name} - ${receiver.endpoint}"
            )
        }

        val receiver = receivers.find {
            it.name == "ACICSTANCE Corner"
        }

        assertNotNull(
            "ACICSTANCE Corner receiver was not found",
            receiver
        )

        assertEquals(5050, receiver!!.port)

        assertTrue(receiver.ipAddress.isNotBlank())

        // Verify duplicate responses were removed.
        assertEquals(
            receivers.size,
            receivers.map { it.endpoint }.distinct().size
        )
    }
}
