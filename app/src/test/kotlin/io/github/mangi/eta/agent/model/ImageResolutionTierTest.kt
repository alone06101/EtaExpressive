package io.github.mangi.eta.agent.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageResolutionTierTest {
    @Test
    fun eightKNormalizesAndRoundTrips() {
        assertEquals("extreme", ImageResolutionTier.normalize("8K"))
        assertEquals("extreme", ImageResolutionTier.normalize("8k"))
        assertEquals("8k", ImageResolutionTier.legacy("extreme"))
        assertTrue("extreme" in ImageResolutionTier.values)
    }

    @Test
    fun eightKHasPixelMapping() {
        assertEquals("8192x8192", ImageTargetSize.resolve("1:1", "extreme"))
        assertEquals("8192x4608", ImageTargetSize.resolve("16:9", "extreme"))
    }
}
