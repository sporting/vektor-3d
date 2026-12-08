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
    private var compassNeeded = false
    private var activePrimarySensorType: Int = -1
    private var cachedDisplayRotation: Int = Surface.ROTATION_0
    private var lastEmitNanos: Long = 0L
    private var lastEmittedPitchDeg: Double = Double.NaN
    private var lastEmittedYawDeg: Double = Double.NaN
    private var lastEmittedRollDeg: Double = Double.NaN

    private val gravity = FloatArray(3)
    private val geomagnetic = FloatArray(3)
    private var hasGravity = false
    private var hasMagnetic = false

    private val rawMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private var filteredMatrix: FloatArray? = null

    private val pitchHistoryLock = Any()
    private val recentPitches = ArrayDeque<Double>(16)
    private val recentSamples = ArrayDeque<OrientationSample>(24)

    fun setPitchZeroOffset(offsetDeg: Double) {
        pitchZeroOffsetDeg = offsetDeg
    }

    /**
     * Switches between low-power 6-DOF GAME_ROTATION_VECTOR (zero magnetometer power & drift-free
     * relative yaw for rangefinding) and 9-DOF ROTATION_VECTOR (compass azimuth for Inclinometer).
     */
    fun setCompassNeeded(needed: Boolean) {
        if (compassNeeded == needed) return
        compassNeeded = needed
        if (isRunning) {
            stop()
            start()
        }
    }

    fun start() {
        if (isRunning) return
        isRunning = true
        cachedDisplayRotation = queryDisplayRotation()
        lastEmitNanos = 0L

        val gameRotationVector = sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        val rotationVector = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

        // ~30Hz hardware sampling (33.3ms) — 3x–6x fewer wakeups than SENSOR_DELAY_GAME
        val targetPeriodUs = 33_333

        val chosenFusion = if (compassNeeded) {
            rotationVector ?: gameRotationVector
        } else {
            gameRotationVector ?: rotationVector
        }

        if (chosenFusion != null) {
            activePrimarySensorType = chosenFusion.type
            sensorManager.registerListener(this, chosenFusion, targetPeriodUs)
        } else {
            activePrimarySensorType = -1
            val grav = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
                ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            val mag = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
            if (grav != null) {
                sensorManager.registerListener(this, grav, targetPeriodUs)
            }
            if (mag != null) {
                sensorManager.registerListener(this, mag, targetPeriodUs)
            }
            if (grav == null) {
                _orientation.value = _orientation.value.copy(hasHardwareSensor = false)
            }
        }
    }

    fun stop() {
        if (!isRunning) return
        isRunning = false
        activePrimarySensorType = -1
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
            if (recentSamples.size > 24) recentSamples.removeFirst()
        }
        _orientation.value = sample
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_GAME_ROTATION_VECTOR, Sensor.TYPE_ROTATION_VECTOR -> {
                if (event.sensor.type != activePrimarySensorType) return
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
            filteredMatrix = smoothed
        } else {
            // Adaptive Kalman-inspired alpha: strong damping when steady, fast tracking when panning
            var maxDiff = 0f
            for (i in 0..8) {
                val d = abs(matrix[i] - current[i])
                if (d > maxDiff) maxDiff = d
            }
            val alpha = when {
                maxDiff > 0.08f -> 0.58f
                maxDiff > 0.025f -> 0.34f
                else -> 0.16f
            }
            for (i in 0..8) {
                current[i] = current[i] + alpha * (matrix[i] - current[i])
            }
            smoothed = current
        }

        val extracted = RangefinderMath.extractOrientationFromRotationMatrix(
            smoothed,
            pitchZeroOffsetDeg
        )

        val sample: OrientationSample
        synchronized(pitchHistoryLock) {
            recentPitches.addLast(extracted.pitchDeg)
            if (recentPitches.size > 14) recentPitches.removeFirst()
            val jitterDeg = RangefinderMath.computeAngularJitterDeg(recentPitches.toList())
            val stability = RangefinderMath.classifyStability(jitterDeg)

            sample = OrientationSample(
                pitchDeg = extracted.pitchDeg,
                rollDeg = extracted.rollDeg,
                azimuthDeg = extracted.azimuthDeg,
                relativeYawDeg = extracted.azimuthDeg,
                opticalAxisWorld = extracted.opticalAxisWorld,
                rotationMatrix = smoothed.copyOf(),
                stabilityJitterDeg = jitterDeg,
                stabilityLevel = stability,
                hasHardwareSensor = true,
                timestampNanos = timestampNanos
            )
            recentSamples.addLast(sample)
            if (recentSamples.size > 24) recentSamples.removeFirst()
        }

        // Adaptive UI StateFlow throttling: ~24Hz when moving, ~12Hz when steady -> slashes Compose recompositions
        val elapsedMs = (timestampNanos - lastEmitNanos) / 1_000_000L
        val movedEnough = lastEmittedPitchDeg.isNaN() ||
            abs(sample.pitchDeg - lastEmittedPitchDeg) >= 0.06 ||
            abs(sample.rollDeg - lastEmittedRollDeg) >= 0.08 ||
            abs(RangefinderMath.shortestAngleDeltaDeg(lastEmittedYawDeg, sample.relativeYawDeg)) >= 0.08
        val minIntervalMs = if (movedEnough) 40L else 85L

        if (lastEmitNanos == 0L || elapsedMs >= minIntervalMs) {
            lastEmitNanos = timestampNanos
            lastEmittedPitchDeg = sample.pitchDeg
            lastEmittedYawDeg = sample.relativeYawDeg
            lastEmittedRollDeg = sample.rollDeg
            _orientation.value = sample
        }
    }

    private fun remapForDisplay(inMatrix: FloatArray, outMatrix: FloatArray) {
        when (cachedDisplayRotation) {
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
    private fun queryDisplayRotation(): Int {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                wm?.defaultDisplay?.rotation ?: Surface.ROTATION_0
            } else {
                val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                wm?.defaultDisplay?.rotation ?: Surface.ROTATION_0
            }
        } catch (_: Exception) {
            Surface.ROTATION_0
        }
    }
}
