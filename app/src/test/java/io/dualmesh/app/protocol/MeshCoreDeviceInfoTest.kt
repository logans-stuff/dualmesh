package io.dualmesh.app.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MeshCoreDeviceInfoTest {
    /** Layout matches a real RESP_DEVICE_INFO frame from a T1000-E (protocol 14, 82 bytes). */
    private fun deviceInfo(model: String, firmware: String, version: Int = 14): ByteArray {
        val frame = ByteArray(82)
        frame[0] = 13; frame[1] = version.toByte(); frame[2] = 175.toByte(); frame[3] = 40
        "03-Dec-2026".encodeToByteArray().copyInto(frame, 8)
        model.encodeToByteArray().copyInto(frame, 20)
        firmware.encodeToByteArray().copyInto(frame, 60)
        return frame
    }

    @Test fun `device info yields manufacturer model and firmware`() {
        val info = MeshCoreProtocol.parseDeviceInfo(deviceInfo("Seeed Tracker T1000-E", "v1.19.0-a292187"))!!
        assertEquals("Seeed Tracker T1000-E", info.model)
        assertEquals("v1.19.0-a292187", info.firmware)
    }

    @Test fun `old or truncated device info has no model`() {
        assertNull(MeshCoreProtocol.parseDeviceInfo(deviceInfo("X", "v1", version = 2)))
        assertNull(MeshCoreProtocol.parseDeviceInfo(deviceInfo("X", "v1").copyOf(40)))
        assertNull(MeshCoreProtocol.parseDeviceInfo(byteArrayOf(5, 1, 2)))
        assertNull(MeshCoreProtocol.parseDeviceInfo(deviceInfo("", "v1"))?.model)
    }

    @Test fun `battery request and response`() {
        assertArrayEquals(byteArrayOf(20), MeshCoreProtocol.batteryRequest())
        // 4012 mV little-endian, then used/total storage kB
        assertEquals(4012, MeshCoreProtocol.parseBatteryMillivolts(byteArrayOf(12, 0xAC.toByte(), 0x0F, 1, 0, 0, 0, 2, 0, 0, 0)))
        assertEquals(3700, MeshCoreProtocol.parseBatteryMillivolts(byteArrayOf(12, 0x74, 0x0E)))
        assertNull(MeshCoreProtocol.parseBatteryMillivolts(byteArrayOf(12, 1)))
        assertNull(MeshCoreProtocol.parseBatteryMillivolts(byteArrayOf(13, 0x74, 0x0E)))
    }
}
