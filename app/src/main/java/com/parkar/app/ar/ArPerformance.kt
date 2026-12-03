package com.parkar.app.ar

import com.google.ar.core.CameraConfig
import com.google.ar.core.CameraConfigFilter
import com.google.ar.core.Config
import com.google.ar.core.Session
import java.util.EnumSet

/**
 * Settings that keep AR smooth on mid-range phones.
 *
 * SceneView picks the HIGHEST camera resolution by default: nice pictures, but every frame is
 * heavier to process, and our AI copies camera images 5 times a second. We pick a 30 fps back
 * camera config with the smallest CPU image (usually 640x480), which is plenty for tracking and AI.
 */
object ArPerformance {

    fun efficientCameraConfig(session: Session): CameraConfig {
        val filter = CameraConfigFilter(session)
            .setTargetFps(EnumSet.of(CameraConfig.TargetFps.TARGET_FPS_30))
            .setFacingDirection(CameraConfig.FacingDirection.BACK)
        val configs = runCatching { session.getSupportedCameraConfigs(filter) }.getOrDefault(emptyList())
            .ifEmpty {
                // No 30 fps back camera listed: accept any config (no filter options set).
                runCatching { session.getSupportedCameraConfigs(CameraConfigFilter(session)) }.getOrDefault(emptyList())
            }
        return configs.minByOrNull { it.imageSize.width * it.imageSize.height } ?: session.cameraConfig
    }

    /** Lighting estimation (HDR) costs a lot of GPU and our models are unlit: switch it off. */
    fun applyLightweightConfig(config: Config) {
        config.lightEstimationMode = Config.LightEstimationMode.DISABLED
    }
}
