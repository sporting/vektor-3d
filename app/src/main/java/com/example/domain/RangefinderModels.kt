package com.example.domain

import kotlin.math.sqrt

enum class MeasurementMode {
    SINGLE_POINT,
    TWO_POINT_3D,
    INCLINOMETER
}

enum class TwoPointSubMode {
    GROUND_PLANE,
    VERTICAL_FACADE
}

enum class PostureMode(val heightRatio: Double) {
    STANDING_CHEST(0.80),
    STANDING_EYE(0.92),
    SEATED(0.62),
    CUSTOM_TRIPOD(1.0)
}

enum class ShutterTriggerMode(val delaySeconds: Int) {
    AUTO_STABLE(0),
    DELAY_2S(2),
    DELAY_3S(3),
    DELAY_5S(5),
    INSTANT(0);

    fun next(): ShutterTriggerMode = when (this) {
        AUTO_STABLE -> DELAY_2S
        DELAY_2S -> DELAY_3S
        DELAY_3S -> DELAY_5S
        DELAY_5S -> INSTANT
        INSTANT -> AUTO_STABLE
    }
}

enum class UnitSystem {
    METRIC,
    IMPERIAL
}

enum class AppLanguage(val tag: String, val nativeLabel: String) {
    ZH_TW("zh-TW", "繁體中文"),
    EN("en", "English"),
    ZH_CN("zh-CN", "简体中文"),
    JA("ja", "日本語"),
    KO("ko", "한국어"),
    SYSTEM("system", "System")
}

enum class StabilityLevel {
    STABLE,
    MODERATE,
    SHAKY
}

enum class ScaleCategory {
    CLOSE_OBJECT,
    MEDIUM_SPACE,
    FAR_BUILDING
}

enum class ConfidenceLevel {
    HIGH,
    ACCEPTABLE,
    LOW_CAUTION
}

enum class DominantErrorSource {
    LENS_HEIGHT,
    SHALLOW_ANGLE,
    HAND_JITTER,
    BALANCED
}

data class Vec3(
    val x: Double,
    val y: Double,
    val z: Double
) {
    operator fun plus(other: Vec3): Vec3 = Vec3(x + other.x, y + other.y, z + other.z)
    operator fun minus(other: Vec3): Vec3 = Vec3(x - other.x, y - other.y, z - other.z)
    operator fun times(scalar: Double): Vec3 = Vec3(x * scalar, y * scalar, z * scalar)

    fun dot(other: Vec3): Double = x * other.x + y * other.y + z * other.z

    fun norm(): Double = sqrt(x * x + y * y + z * z)

    fun normalized(): Vec3 {
        val n = norm()
        return if (n > 1e-9) Vec3(x / n, y / n, z / n) else Vec3(0.0, 1.0, 0.0)
    }
}

data class AccuracyEstimate(
    val absoluteErrorMeters: Double,
    val relativeErrorPercent: Double,
    val scaleCategory: ScaleCategory,
    val confidenceLevel: ConfidenceLevel,
    val dominantErrorSource: DominantErrorSource
)

data class OrientationSample(
    val pitchDeg: Double = -25.0,
    val rollDeg: Double = 0.0,
    val azimuthDeg: Double = 0.0,
    val relativeYawDeg: Double = 0.0,
    val opticalAxisWorld: Vec3 = Vec3(0.0, 0.9063, -0.4226),
    val rotationMatrix: FloatArray = floatArrayOf(
        1f, 0f, 0f,
        0f, 0.4226f, -0.9063f,
        0f, 0.9063f, 0.4226f
    ),
    val stabilityJitterDeg: Double = 0.08,
    val stabilityLevel: StabilityLevel = StabilityLevel.STABLE,
    val hasHardwareSensor: Boolean = true,
    val timestampNanos: Long = 0L
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is OrientationSample) return false
        return pitchDeg == other.pitchDeg &&
            rollDeg == other.rollDeg &&
            azimuthDeg == other.azimuthDeg &&
            relativeYawDeg == other.relativeYawDeg &&
            opticalAxisWorld == other.opticalAxisWorld &&
            rotationMatrix.contentEquals(other.rotationMatrix) &&
            stabilityJitterDeg == other.stabilityJitterDeg &&
            stabilityLevel == other.stabilityLevel &&
            hasHardwareSensor == other.hasHardwareSensor &&
            timestampNanos == other.timestampNanos
    }

    override fun hashCode(): Int {
        var result = pitchDeg.hashCode()
        result = 31 * result + rollDeg.hashCode()
        result = 31 * result + azimuthDeg.hashCode()
        result = 31 * result + relativeYawDeg.hashCode()
        result = 31 * result + opticalAxisWorld.hashCode()
        result = 31 * result + rotationMatrix.contentHashCode()
        result = 31 * result + stabilityJitterDeg.hashCode()
        result = 31 * result + stabilityLevel.hashCode()
        result = 31 * result + hasHardwareSensor.hashCode()
        result = 31 * result + timestampNanos.hashCode()
        return result
    }
}

data class CameraIntrinsics(
    val horizontalFovDeg: Double = 49.0,
    val verticalFovDeg: Double = 63.0,
    val zoomRatio: Float = 1.0f,
    val focalLengthMm: Float? = null,
    val isHardwareCalibrated: Boolean = false
)

data class LiveGroundReading(
    val horizontalDistanceMeters: Double,
    val slantDistanceMeters: Double,
    val accuracy: AccuracyEstimate
)

data class LiveHeightTracking(
    val baseHorizontalDistanceMeters: Double,
    val baseSlantDistanceMeters: Double,
    val basePitchDeg: Double,
    val baseYawDeg: Double,
    val liveHeightMeters: Double,
    val liveLateralOffsetMeters: Double,
    val live3DSpanMeters: Double,
    val baseAccuracy: AccuracyEstimate,
    val heightAccuracy: AccuracyEstimate
)

data class ProjectedScreenPoint(
    val u: Double,
    val v: Double,
    val isOnScreen: Boolean,
    val isInFront: Boolean
)

data class SinglePointResult(
    val horizontalDistanceMeters: Double,
    val slantDistanceMeters: Double,
    val objectHeightMeters: Double,
    val lateralOffsetMeters: Double,
    val span3DMeters: Double,
    val totalVerticalAngleDeg: Double,
    val basePitchDeg: Double,
    val baseYawDeg: Double = 0.0,
    val topPitchDeg: Double,
    val topYawDeg: Double = 0.0,
    val distanceAccuracy: AccuracyEstimate,
    val heightAccuracy: AccuracyEstimate
)

data class TwoPoint3DResult(
    val subMode: TwoPointSubMode,
    val distance3DMeters: Double,
    val horizontalWidthMeters: Double,
    val verticalDeltaMeters: Double,
    val yawDeltaDeg: Double,
    val pointADistanceMeters: Double,
    val pointBDistanceMeters: Double,
    val pitchADeg: Double = 0.0,
    val yawADeg: Double = 0.0,
    val pitchBDeg: Double = 0.0,
    val yawBDeg: Double = 0.0,
    val accuracy: AccuracyEstimate
)

data class FreezeMeasureResult(
    val isGroundSpanMode: Boolean,
    val horizontalDistanceMeters: Double,
    val slantDistanceMeters: Double,
    val objectHeightMeters: Double,
    val lateralWidthMeters: Double,
    val span3DMeters: Double,
    val accuracy: AccuracyEstimate
)

data class UserPreferences(
    val userHeightCm: Int = 170,
    val postureMode: PostureMode = PostureMode.STANDING_CHEST,
    val customLensHeightMeters: Double = 1.50,
    val pitchZeroOffsetDeg: Double = 0.0,
    val isZeroCalibrated: Boolean = false,
    val isHeightCalibrated: Boolean = false,
    val shutterTriggerMode: ShutterTriggerMode = ShutterTriggerMode.AUTO_STABLE,
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val appLanguage: AppLanguage = AppLanguage.ZH_TW,
    val hasSeenPostureGuide: Boolean = false
) {
    val effectiveLensHeightMeters: Double
        get() = RangefinderMath.computeLensHeightFromPosture(
            userHeightCm = userHeightCm,
            postureMode = postureMode,
            customLensHeightMeters = customLensHeightMeters
        )
}
