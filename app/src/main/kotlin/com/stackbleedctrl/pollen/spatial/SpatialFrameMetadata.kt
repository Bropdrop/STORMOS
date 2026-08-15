package com.stackbleedctrl.pollen.spatial

data class SpatialFrameMetadata(
    val observedAtMs: Long,
    val widthPx: Int,
    val heightPx: Int,
    val rotationDegrees: Int
)

enum class SpatialFrameMetadataValidity { VALID, INVALID_TIMESTAMP, INVALID_DIMENSIONS, INVALID_ROTATION }

/**
 * Metadata-only boundary. No bitmap, byte array, URI, file path, or encoded image
 * is accepted by this model, preventing accidental image persistence at this seam.
 */
object SpatialFrameMetadataPolicy {
    fun validate(frame: SpatialFrameMetadata): SpatialFrameMetadataValidity = when {
        frame.observedAtMs <= 0L -> SpatialFrameMetadataValidity.INVALID_TIMESTAMP
        frame.widthPx <= 0 || frame.heightPx <= 0 -> SpatialFrameMetadataValidity.INVALID_DIMENSIONS
        frame.rotationDegrees !in setOf(0, 90, 180, 270) -> SpatialFrameMetadataValidity.INVALID_ROTATION
        else -> SpatialFrameMetadataValidity.VALID
    }
}
