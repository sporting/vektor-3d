package com.example.sensor

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import com.example.domain.CameraIntrinsics
import kotlin.math.atan

/**
 * Reads physical rear camera focal length and sensor dimensions via Camera2 API
 * to compute accurate horizontal & vertical FOV for Freeze & Drag pinhole 3D ray projection.
 */
object CameraIntrinsicsProvider {

    fun loadRearCameraIntrinsics(context: Context, zoomRatio: Float = 1.0f): CameraIntrinsics {
        return try {
            val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
                ?: return CameraIntrinsics(zoomRatio = zoomRatio)

            for (cameraId in manager.cameraIdList) {
                val chars = manager.getCameraCharacteristics(cameraId)
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                if (facing != CameraCharacteristics.LENS_FACING_BACK) continue

                val focalLengths = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                val sensorSize = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
                if (focalLengths != null && focalLengths.isNotEmpty() && sensorSize != null) {
                    val f = focalLengths[0].toDouble()
                    val w = sensorSize.width.toDouble()
                    val h = sensorSize.height.toDouble()
                    if (f > 0.5 && w > 0.5 && h > 0.5) {
                        // In portrait orientation, sensor's longer side maps vertically, shorter side horizontally
                        val verticalSensorMm = maxOf(w, h)
                        val horizontalSensorMm = minOf(w, h)
                        val vFovDeg = Math.toDegrees(2.0 * atan(verticalSensorMm / (2.0 * f)))
                            .coerceIn(25.0, 110.0)
                        val hFovDeg = Math.toDegrees(2.0 * atan(horizontalSensorMm / (2.0 * f)))
                            .coerceIn(20.0, 100.0)
                        return CameraIntrinsics(
                            horizontalFovDeg = hFovDeg,
                            verticalFovDeg = vFovDeg,
                            zoomRatio = zoomRatio,
                            focalLengthMm = f.toFloat(),
                            isHardwareCalibrated = true
                        )
                    }
                }
            }
            CameraIntrinsics(zoomRatio = zoomRatio)
        } catch (_: Exception) {
            CameraIntrinsics(zoomRatio = zoomRatio)
        }
    }
}
