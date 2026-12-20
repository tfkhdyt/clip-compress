package dev.hidayat.clipcompress.domain

import dev.hidayat.clipcompress.model.BatchSettings
import dev.hidayat.clipcompress.model.ResolutionPreset
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsValidationTest {

    @Test
    fun defaultSettingsAreValid() {
        assertNull(validateSettings(BatchSettings()))
    }

    @Test
    fun customResolutionRequiresPositiveEvenDimensions() {
        val base = BatchSettings(resolutionPreset = ResolutionPreset.CUSTOM)
        assertNull(validateSettings(base.copy(customWidth = "1080", customHeight = "1920")))
        assertNotNull(validateSettings(base.copy(customWidth = "1081", customHeight = "1920")))
        assertNotNull(validateSettings(base.copy(customWidth = "", customHeight = "1920")))
        assertNotNull(validateSettings(base.copy(customWidth = "9000", customHeight = "1920")))
    }

    @Test
    fun invalidBitrateLimitFailsValidation() {
        assertNotNull(validateSettings(BatchSettings(bitrateLimitMbps = "0")))
        assertNotNull(validateSettings(BatchSettings(bitrateLimitMbps = "abc")))
        assertNull(validateSettings(BatchSettings(bitrateLimitMbps = "12.5")))
    }

    @Test
    fun qualityAndParallelBoundsAreChecked() {
        assertNotNull(validateSettings(BatchSettings(qualityValue = 52)))
        assertNotNull(validateSettings(BatchSettings(parallelJobs = 3)))
    }
}
