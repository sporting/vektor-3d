package com.example.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.Surface
import android.view.WindowManager
import com.example.domain.OrientationSample
import com.example.domain.RangefinderMath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/**
 * Hardware 9-DOF / 6-DOF Sensor Fusion Engine:
 * - Primary: TYPE_ROTATION_VECTOR (full fused quaternion -> 3x3 rotation matrix)
 * - Drift-free relative yaw: TYPE_GAME_ROTATION_VECTOR (gyro+accel without magnetic interference)
 * - Fallback: TYPE_GRAVITY + TYPE_MAGNETIC_FIELD -> TYPE_ACCELEROMETER + TYPE_MAGNETIC_FIELD
 * - Adaptive exponential smoothing + rolling jitter stability estimator + burst sample ring buffer.
 */
class SensorFusionEngine(private val context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private val _orientation = MutableStateFlow(OrientationSample())
    val orientation: StateFlow<OrientationSample> = _orientation.asStateFlow()

    @Volatile
    private var pitchZeroOffsetDeg: Double = 0.0

    private var isRunning = false
    private var usingRotationVector = false
    private var hasGameRotationVector = false

    private val gravity = FloatArray(3)
    private val geomagnetic = FloatArray(3)
    private var hasGravity = false
    private var hasMagnetic = false

    private val rawMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private val gameRawMatrix = FloatArray(9)
    private val gameRemappedMatrix = FloatArray(9)

    private var filteredMatrix: FloatArray? = null
    private var latestGameYawDeg: Double? = null

    private val pitchHistoryLock = Any()
    private val recentPitches = ArrayDeque<Double>(24)
    private val recentSamples = ArrayDeque<OrientationSample>(32)

    fun setPitchZeroOffset(offsetDeg: Double) {
        pitchZeroOffsetDeg = offsetDeg
    }

    fun start() {
        if (isRunning) return
        isRunning = true

        val rotationVector = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val gameRotationVector = sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)

        if (rotationVector != null) {
            usingRotationVector = true
            sensorManager.registerListener(this, rotationVector, SensorManager.SENSOR_DELAY_GAME)
            if (gameRotationVector != null) {
                hasGameRotationVector = true
                sensorManager.registerListener(this, gameRotationVector, SensorManager.SENSOR_DELAY_GAME)
            }
        } else if (gameRotationVector != null) {
            usingRotationVector = true
            hasGameRotationVector = true
            sensorManager.registerListener(this, gameRotationVector, SensorManager.SENSOR_DELAY_GAME)
        } else {
            usingRotationVector = false
            val grav = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
                ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            val mag = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
            if (grav != null) {
                sensorManager.registerListener(this, grav, SensorManager.SENSOR_DELAY_GAME)
            }
            if (mag != null) {
                sensorManager.registerListener(this, mag, SensorManager.SENSOR_DELAY_GAME)
            }
            if (grav == null) {
                _orientation.value = _orientation.value.copy(hasHardwareSensor = false)
            }
        }
    }

    fun stop() {
        if (!isRunning) return
        isRunning = false
        sensorManager.unregisterListener(this)
    }

    /**
     * Returns the most recent stabilized samples for trimmed-mean burst averaging.
     */
    fun getRecentSamples(maxCount: Int = 15): List<OrientationSample> {
        synchronized(pitchHistoryLock) {
            if (recentSamples.isEmpty()) return listOf(_orientation.value)
            val start = (recentSamples.size - maxCount).coerceAtLeast(0)
            return recentSamples.toList().subList(start, recentSamples.size)
        }
    }

    /**
     * Allows manual pitch/yaw simulation when running on a device without IMU sensors.
     */
    fun setSimulatedPitchRoll(pitchDeg: Double, rollDeg: Double = 0.0, yawDeg: Double = 0.0) {
        val p = Math.toRadians(pitchDeg)
        val y = Math.toRadians(yawDeg)
        val cosP = kotlin.math.cos(p)
        val sinP = kotlin.math.sin(p)
        val cosY = kotlin.math.cos(y)
        val sinY = kotlin.math.sin(y)
        // Build clean rotation matrix R where -Z maps to (sinY*cosP, cosY*cosP, sinP)
        val matrix = floatArrayOf(
            cosY.toFloat(), (-sinY * sinP).toFloat(), (-sinY * cosP).toFloat(),
            (-sinY).toFloat(), (-cosY * sinP).toFloat(), (-cosY * cosP).toFloat(),
            0f, cosP.toFloat(), (-sinP).toFloat()
        )
        val extracted = RangefinderMath.extractOrientationFromRotationMatrix(matrix, pitchZeroOffsetDeg)
        val sample = OrientationSample(
            pitchDeg = extracted.pitchDeg,
            rollDeg = rollDeg,
            azimuthDeg = extracted.azimuthDeg,
            relativeYawDeg = yawDeg,
            opticalAxisWorld = extracted.opticalAxisWorld,
            rotationMatrix = matrix,
            stabilityJitterDeg = 0.05,
            stabilityLevel = RangefinderMath.classifyStability(0.05),
            hasHardwareSensor = false,
            timestampNanos = System.nanoTime()
        )
        synchronized(pitchHistoryLock) {
            recentSamples.addLast(sample)
            if (recentSamples.size > 30) recentSamples.removeFirst()
        }
        _orientation.value = sample
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_GAME_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(gameRawMatrix, event.values)
                remapForDisplay(gameRawMatrix, gameRemappedMatrix)
                val extracted = RangefinderMath.extractOrientationFromRotationMatrix(
                    gameRemappedMatrix,
                    pitchZeroOffsetDeg
                )
                latestGameYawDeg = extracted.azimuthDeg
                // If GAME_ROTATION_VECTOR is the primary sensor (no magnetometer), publish directly
                if (sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) == null) {
                    processRemappedMatrix(gameRemappedMatrix, event.timestamp)
                }
            }
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rawMatrix, event.values)
                remapForDisplay(rawMatrix, remappedMatrix)
                processRemappedMatrix(remappedMatrix, event.timestamp)
            }
            Sensor.TYPE_GRAVITY, Sensor.TYPE_ACCELEROMETER -> {
                val alpha = 0.25f
                for (i in 0..2) {
                    gravity[i] = if (hasGravity) gravity[i] + alpha * (event.values[i] - gravity[i]) else event.values[i]
                }
                hasGravity = true
                if (hasMagnetic && SensorManager.getRotationMatrix(rawMatrix, null, gravity, geomagnetic)) {
                    remapForDisplay(rawMatrix, remappedMatrix)
                    processRemappedMatrix(remappedMatrix, event.timestamp)
                }
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                val alpha = 0.25f
                for (i in 0..2) {
                    geomagnetic[i] = if (hasMagnetic) geomagnetic[i] + alpha * (event.values[i] - geomagnetic[i]) else event.values[i]
                }
                hasMagnetic = true
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun processRemappedMatrix(matrix: FloatArray, timestampNanos: Long) {
        val current = filteredMatrix
        val smoothed: FloatArray
        if (current == null) {
            smoothed = matrix.copyOf()
        } else {
            // Adaptive Kalman-inspired alpha: strong damping when steady, fast tracking when panning
            var maxDiff = 0f
            for (i in 0..8) {
                val d = abs(matrix[i] - current[i])
                if (d > maxDiff) maxDiff = d
            }
            val alpha = when {
                maxDiff > 0.08f -> 0.55f
                maxDiff > 0.025f -> 0.30f
                else -> 0.14f
            }
            smoothed = FloatArray(9) { i ->
                current[i] + alpha * (matrix[i] - current[i])
            }
        }
        filteredMatrix = smoothed

        val extracted = RangefinderMath.extractOrientationFromRotationMatrix(
            smoothed,
            pitchZeroOffsetDeg
        )
        val relYaw = latestGameYawDeg ?: extracted.azimuthDeg

        val jitterDeg: Double
        val sample: OrientationSample
        synchronized(pitchHistoryLock) {
            recentPitches.addLast(extracted.pitchDeg)
            if (recentPitches.size > 20) recentPitches.removeFirst()
            jitterDeg = RangefinderMath.computeAngularJitterDeg(recentPitches.toList())
            val stability = RangefinderMath.classifyStability(jitterDeg)

            sample = OrientationSample(
                pitchDeg = extracted.pitchDeg,
                rollDeg = extracted.rollDeg,
                azimuthDeg = extracted.azimuthDeg,
                relativeYawDeg = relYaw,
                opticalAxisWorld = extracted.opticalAxisWorld,
                rotationMatrix = smoothed.copyOf(),
                stabilityJitterDeg = jitterDeg,
                stabilityLevel = stability,
                hasHardwareSensor = true,
                timestampNanos = timestampNanos
            )
            recentSamples.addLast(sample)
            if (recentSamples.size > 30) recentSamples.removeFirst()
        }

        _orientation.value = sample
    }

    private fun remapForDisplay(inMatrix: FloatArray, outMatrix: FloatArray) {
        val rotation = getDisplayRotation()
        when (rotation) {
            Surface.ROTATION_90 -> SensorManager.remapCoordinateSystem(
                inMatrix, SensorManager.AXIS_Y, SensorManager.AXIS_MINUS_X, outMatrix
            )
            Surface.ROTATION_180 -> SensorManager.remapCoordinateSystem(
                inMatrix, SensorManager.AXIS_MINUS_X, SensorManager.AXIS_MINUS_Y, outMatrix
            )
            Surface.ROTATION_270 -> SensorManager.remapCoordinateSystem(
                inMatrix, SensorManager.AXIS_MINUS_Y, SensorManager.AXIS_X, outMatrix
            )
            else -> System.arraycopy(inMatrix, 0, outMatrix, 0, 9)
        }
    }

    @Suppress("DEPRECATION")
    private fun getDisplayRotation(): Int {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.display?.rotation ?: Surface.ROTATION_0
            } else {
                val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                wm?.defaultDisplay?.rotation ?: Surface.ROTATION_0
            }
        } catch (_: Exception) {
            Surface.ROTATION_0
        }
    }
}
