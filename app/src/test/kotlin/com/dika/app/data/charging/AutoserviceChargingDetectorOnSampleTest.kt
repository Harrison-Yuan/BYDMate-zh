package com.dika.app.data.charging

import com.dika.app.data.autoservice.AutoserviceClient
import com.dika.app.data.nativestack.ParsReader
import com.dika.app.data.remote.diParsData
import com.dika.app.data.repository.BatteryHealthRepository
import com.dika.app.data.repository.ChargeRepository
import com.dika.app.data.repository.SettingsRepository
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class AutoserviceChargingDetectorOnSampleTest {
    @Test fun `onSample caches the latest DiParsData`() {
        val detector = AutoserviceChargingDetector(
            client = mockk(relaxed = true),
            chargeRepo = mockk(relaxed = true),
            batteryHealthRepo = mockk(relaxed = true),
            stateStore = mockk(relaxed = true),
            classifier = mockk(relaxed = true),
            settings = mockk(relaxed = true),
            costCalculator = mockk(relaxed = true),
            parsReader = mockk<ParsReader>(relaxed = true),
            journal = mockk(relaxed = true),
        )

        val sample = diParsData(soc = 85)
        detector.onSample(sample)
        // private field — assert via reflection
        val field = AutoserviceChargingDetector::class.java.getDeclaredField("lastSample")
        field.isAccessible = true
        assertEquals(sample, field.get(detector))
    }
}
