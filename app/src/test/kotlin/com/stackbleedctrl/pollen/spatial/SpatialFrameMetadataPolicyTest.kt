package com.stackbleedctrl.pollen.spatial

import org.junit.Assert.assertEquals
import org.junit.Test

class SpatialFrameMetadataPolicyTest {
    @Test fun `valid frame metadata is accepted`() {
        assertEquals(SpatialFrameMetadataValidity.VALID, SpatialFrameMetadataPolicy.validate(SpatialFrameMetadata(1L, 640, 480, 90)))
    }

    @Test fun `invalid dimensions are rejected`() {
        assertEquals(SpatialFrameMetadataValidity.INVALID_DIMENSIONS, SpatialFrameMetadataPolicy.validate(SpatialFrameMetadata(1L, 0, 480, 0)))
    }

    @Test fun `arbitrary rotation is rejected`() {
        assertEquals(SpatialFrameMetadataValidity.INVALID_ROTATION, SpatialFrameMetadataPolicy.validate(SpatialFrameMetadata(1L, 640, 480, 45)))
    }
}
