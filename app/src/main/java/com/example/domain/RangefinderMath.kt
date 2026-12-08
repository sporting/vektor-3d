package com.example.domain

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Pure-Kotlin 3D optical geometry, SO(3) ray-plane intersection, Camera2 pinhole projection,
 * trimmed-mean anti-shake filtering, and RSS scale-aware error propagation engine.
 */
object RangefinderMath {

    private const val MIN_DEPRESSION_ANGLE_DEG = 1.2
    private const val MAX_DEPRESSION_ANGLE_DEG = 86.0
    private const val MAX_FACADE_YAW_DEG = 72.0

    fun computeLensHeightFromPosture(
        userHeightCm: Int,
        postureMode: PostureMode,
        customLensHeightMeters: Double
    ): Double {
        return when (postureMode) {
            PostureMode.CUSTOM_TRIPOD -> customLensHeightMeters.coerceIn(0.15, 5.0)
            else -> ((userHeightCm.coerceIn(90, 230) / 100.0) * postureMode.heightRatio)
                .coerceIn(0.40, 2.30)
        }
    }

    /**
     * Extracts roll-immune camera optical axis unit vector (ENU world frame), elevation/pitch,
     * horizon roll, and horizontal azimuth directly from a 3x3 row-major rotation matrix R.
     */
    fun extractOrientationFromRotationMatrix(
        rotationMatrix: FloatArray,
        pitchZeroOffsetDeg: Double = 0.0
    ): ExtractedAngles {
        require(rotationMatrix.size >= 9) { "Rotation matrix must have at least 9 elements" }
        // Rear camera optical axis is Device -Z = (0, 0, -1).
        // World vector d = R * (0, 0, -1) = (-R[2], -R[5], -R[8]).
        val rawOptical = Vec3(
            x = -rotationMatrix[2].toDouble(),
            y = -rotationMatrix[5].toDouble(),
            z = -rotationMatrix[8].toDouble()
        ).normalized()

        val rawPitchDeg = Math.toDegrees(asin(rawOptical.z.coerceIn(-1.0, 1.0)))
        val correctedPitchDeg = (rawPitchDeg - pitchZeroOffsetDeg).coerceIn(-89.5, 89.5)

        // Azimuth clockwise from North (+Y in ENU, +X is East).
        val azimuthRad = atan2(rawOptical.x, rawOptical.y)
        val azimuthDeg = ((Math.toDegrees(azimuthRad) % 360.0) + 360.0) % 360.0

        // Horizon roll: Device +X in world has Z = R[6], Device +Y in world has Z = R[7].
        // Clockwise tilt lowers +X (R[6] < 0), yielding positive rollDeg.
        val rollDeg = Math.toDegrees(
            atan2(-rotationMatrix[6].toDouble(), rotationMatrix[7].toDouble())
        )

        // Rebuild pitch-corrected world optical axis preserving horizontal azimuth
        val pitchRad = Math.toRadians(correctedPitchDeg)
        val horizNorm = hypot(rawOptical.x, rawOptical.y)
        val correctedOptical = if (horizNorm > 1e-6) {
            val cosP = cos(pitchRad)
            Vec3(
                x = (rawOptical.x / horizNorm) * cosP,
                y = (rawOptical.y / horizNorm) * cosP,
                z = sin(pitchRad)
            ).normalized()
        } else {
            Vec3(0.0, 0.0, if (correctedPitchDeg >= 0) 1.0 else -1.0)
        }

        return ExtractedAngles(
            pitchDeg = correctedPitchDeg,
            rollDeg = rollDeg,
            azimuthDeg = azimuthDeg,
            opticalAxisWorld = correctedOptical
        )
    }

    data class ExtractedAngles(
        val pitchDeg: Double,
        val rollDeg: Double,
        val azimuthDeg: Double,
        val opticalAxisWorld: Vec3
    )

    /**
     * Shortest signed angular difference (toDeg - fromDeg) wrapped into [-180, 180].
     */
    fun shortestAngleDeltaDeg(fromDeg: Double, toDeg: Double): Double {
        var diff = (toDeg - fromDeg) % 360.0
        if (diff > 180.0) diff -= 360.0
        if (diff < -180.0) diff += 360.0
        return diff
    }

    /**
     * Trimmed mean discarding top/bottom [trimFraction] outliers to eliminate touch/motor impulses.
     */
    fun trimmedMean(values: List<Double>, trimFraction: Double = 0.2): Double {
        if (values.isEmpty()) return 0.0
        if (values.size <= 2) return values.average()
        val sorted = values.sorted()
        val trimCount = (sorted.size * trimFraction).toInt().coerceAtMost((sorted.size - 1) / 2)
        val kept = sorted.subList(trimCount, sorted.size - trimCount)
        return kept.average()
    }

    /**
     * Circular trimmed mean handling 0°/360° wraparound seamlessly.
     */
    fun trimmedMeanAngleDeg(anglesDeg: List<Double>, trimFraction: Double = 0.2): Double {
        if (anglesDeg.isEmpty()) return 0.0
        var sumSin = 0.0
        var sumCos = 0.0
        for (a in anglesDeg) {
            val r = Math.toRadians(a)
            sumSin += sin(r)
            sumCos += cos(r)
        }
        val refDeg = Math.toDegrees(atan2(sumSin, sumCos))
        val unwrappedDeltas = anglesDeg.map { shortestAngleDeltaDeg(refDeg, it) }
        val avgDelta = trimmedMean(unwrappedDeltas, trimFraction)
        return (((refDeg + avgDelta) % 360.0) + 360.0) % 360.0
    }

    /**
     * Computes a quiet burst trimmed-mean OrientationSample from recent IMU frames.
     */
    fun trimmedMeanOrientation(samples: List<OrientationSample>): OrientationSample {
        if (samples.isEmpty()) return OrientationSample()
        if (samples.size == 1) return samples.first()

        val avgPitch = trimmedMean(samples.map { it.pitchDeg })
        val avgRoll = trimmedMean(samples.map { it.rollDeg })
        val avgAzimuth = trimmedMeanAngleDeg(samples.map { it.azimuthDeg })
        val avgRelYaw = trimmedMeanAngleDeg(samples.map { it.relativeYawDeg })

        val avgMatrix = FloatArray(9) { idx ->
            trimmedMean(samples.map { it.rotationMatrix[idx].toDouble() }).toFloat()
        }
        val pitchRad = Math.toRadians(avgPitch)
        val azRad = Math.toRadians(avgAzimuth)
        val avgAxis = Vec3(
            x = sin(azRad) * cos(pitchRad),
            y = cos(azRad) * cos(pitchRad),
            z = sin(pitchRad)
        ).normalized()

        val latest = samples.last()
        return latest.copy(
            pitchDeg = avgPitch,
            rollDeg = avgRoll,
            azimuthDeg = avgAzimuth,
            relativeYawDeg = avgRelYaw,
            opticalAxisWorld = avgAxis,
            rotationMatrix = avgMatrix
        )
    }

    /**
     * Standard deviation of pitch/yaw jitter across recent samples in degrees.
     */
    fun computeAngularJitterDeg(pitchSamples: List<Double>): Double {
        if (pitchSamples.size < 3) return 0.0
        val mean = pitchSamples.average()
        val variance = pitchSamples.sumOf { (it - mean) * (it - mean) } / pitchSamples.size
        return sqrt(variance)
    }

    fun classifyStability(jitterDeg: Double): StabilityLevel = when {
        jitterDeg <= 0.14 -> StabilityLevel.STABLE
        jitterDeg <= 0.42 -> StabilityLevel.MODERATE
        else -> StabilityLevel.SHAKY
    }

    /**
     * Ray-ground plane (z = 0) intersection from camera origin O = (0, 0, lensHeightMeters).
     * Returns Pair(horizontalDistanceMeters, slantDistanceMeters) or null if aiming above horizon.
     */
    fun computeGroundDistance(
        lensHeightMeters: Double,
        pitchDeg: Double
    ): Pair<Double, Double>? {
        val depressionDeg = -pitchDeg
        if (depressionDeg < MIN_DEPRESSION_ANGLE_DEG || depressionDeg > MAX_DEPRESSION_ANGLE_DEG) {
            return null
        }
        val depRad = Math.toRadians(depressionDeg)
        val horizontal = lensHeightMeters / tan(depRad)
        val slant = lensHeightMeters / sin(depRad)
        if (!horizontal.isFinite() || horizontal <= 0.0 || horizontal > 500.0) return null
        return horizontal to slant
    }

    /**
     * Computes live ground ranging reading + RSS scale-aware accuracy estimate.
     */
    fun computeLiveGroundReading(
        lensHeightMeters: Double,
        pitchDeg: Double,
        jitterDeg: Double,
        isHeightCalibrated: Boolean,
        isZeroCalibrated: Boolean,
        postureMode: PostureMode
    ): LiveGroundReading? {
        val (horizontal, slant) = computeGroundDistance(lensHeightMeters, pitchDeg) ?: return null
        val accuracy = estimateDistanceAccuracy(
            distanceMeters = horizontal,
            lensHeightMeters = lensHeightMeters,
            pitchDeg = pitchDeg,
            jitterDeg = jitterDeg,
            isHeightCalibrated = isHeightCalibrated,
            isZeroCalibrated = isZeroCalibrated,
            postureMode = postureMode
        )
        return LiveGroundReading(
            horizontalDistanceMeters = horizontal,
            slantDistanceMeters = slant,
            accuracy = accuracy
        )
    }

    /**
     * After locking target base (distance D_H & yaw), tracks live 60fps reticle height,
     * lateral offset ΔX, and 3D span on the vertical target plane as the user sweeps the phone.
     */
    fun computeLiveHeightTracking(
        baseHorizontalDistanceMeters: Double,
        baseSlantDistanceMeters: Double,
        basePitchDeg: Double,
        baseYawDeg: Double,
        livePitchDeg: Double,
        liveYawDeg: Double,
        lensHeightMeters: Double,
        jitterDeg: Double,
        isHeightCalibrated: Boolean,
        isZeroCalibrated: Boolean,
        postureMode: PostureMode
    ): LiveHeightTracking {
        val deltaYawDeg = shortestAngleDeltaDeg(baseYawDeg, liveYawDeg)
            .coerceIn(-MAX_FACADE_YAW_DEG, MAX_FACADE_YAW_DEG)
        val deltaYawRad = Math.toRadians(deltaYawDeg)
        val clampedPitchRad = Math.toRadians(livePitchDeg.coerceIn(-84.0, 84.0))

        val planeRange = baseHorizontalDistanceMeters / max(0.25, cos(deltaYawRad))
        val liveHeight = (lensHeightMeters + planeRange * tan(clampedPitchRad)).coerceAtLeast(0.0)
        val lateralOffset = baseHorizontalDistanceMeters * tan(deltaYawRad)
        val span3D = hypot(lateralOffset, liveHeight)

        val baseAcc = estimateDistanceAccuracy(
            distanceMeters = baseHorizontalDistanceMeters,
            lensHeightMeters = lensHeightMeters,
            pitchDeg = basePitchDeg,
            jitterDeg = jitterDeg,
            isHeightCalibrated = isHeightCalibrated,
            isZeroCalibrated = isZeroCalibrated,
            postureMode = postureMode
        )
        val heightAcc = estimateHeightAccuracy(
            objectHeightMeters = liveHeight,
            baseDistanceMeters = baseHorizontalDistanceMeters,
            lensHeightMeters = lensHeightMeters,
            basePitchDeg = basePitchDeg,
            topPitchDeg = livePitchDeg,
            jitterDeg = jitterDeg,
            isHeightCalibrated = isHeightCalibrated,
            isZeroCalibrated = isZeroCalibrated,
            postureMode = postureMode
        )

        return LiveHeightTracking(
            baseHorizontalDistanceMeters = baseHorizontalDistanceMeters,
            baseSlantDistanceMeters = baseSlantDistanceMeters,
            basePitchDeg = basePitchDeg,
            baseYawDeg = baseYawDeg,
            liveHeightMeters = liveHeight,
            liveLateralOffsetMeters = lateralOffset,
            live3DSpanMeters = span3D,
            baseAccuracy = baseAcc,
            heightAccuracy = heightAcc
        )
    }

    /**
     * Completes a single-point Distance + Object Height measurement.
     */
    fun computeSinglePointResult(
        baseHorizontalDistanceMeters: Double,
        baseSlantDistanceMeters: Double,
        basePitchDeg: Double,
        baseYawDeg: Double,
        topPitchDeg: Double,
        topYawDeg: Double,
        lensHeightMeters: Double,
        jitterDeg: Double,
        isHeightCalibrated: Boolean,
        isZeroCalibrated: Boolean,
        postureMode: PostureMode
    ): SinglePointResult {
        val tracking = computeLiveHeightTracking(
            baseHorizontalDistanceMeters = baseHorizontalDistanceMeters,
            baseSlantDistanceMeters = baseSlantDistanceMeters,
            basePitchDeg = basePitchDeg,
            baseYawDeg = baseYawDeg,
            livePitchDeg = topPitchDeg,
            liveYawDeg = topYawDeg,
            lensHeightMeters = lensHeightMeters,
            jitterDeg = jitterDeg,
            isHeightCalibrated = isHeightCalibrated,
            isZeroCalibrated = isZeroCalibrated,
            postureMode = postureMode
        )
        return SinglePointResult(
            horizontalDistanceMeters = baseHorizontalDistanceMeters,
            slantDistanceMeters = baseSlantDistanceMeters,
            objectHeightMeters = tracking.liveHeightMeters,
            lateralOffsetMeters = tracking.liveLateralOffsetMeters,
            span3DMeters = tracking.live3DSpanMeters,
            totalVerticalAngleDeg = abs(topPitchDeg - basePitchDeg),
            basePitchDeg = basePitchDeg,
            baseYawDeg = baseYawDeg,
            topPitchDeg = topPitchDeg,
            topYawDeg = topYawDeg,
            distanceAccuracy = tracking.baseAccuracy,
            heightAccuracy = tracking.heightAccuracy
        )
    }

    /**
     * Ground-plane 2-point 3D distance using Law of Cosines with drift-resistant relative yaw.
     */
    fun computeTwoPointGround(
        lensHeightMeters: Double,
        pitchADeg: Double,
        yawADeg: Double,
        pitchBDeg: Double,
        yawBDeg: Double,
        jitterDeg: Double,
        isHeightCalibrated: Boolean,
        isZeroCalibrated: Boolean,
        postureMode: PostureMode
    ): TwoPoint3DResult? {
        val distA = computeGroundDistance(lensHeightMeters, pitchADeg)?.first ?: return null
        val distB = computeGroundDistance(lensHeightMeters, pitchBDeg)?.first ?: return null
        val yawDeltaDeg = abs(shortestAngleDeltaDeg(yawADeg, yawBDeg))
        val yawRad = Math.toRadians(yawDeltaDeg)

        val distSq = max(0.0, distA * distA + distB * distB - 2.0 * distA * distB * cos(yawRad))
        val span = sqrt(distSq)

        val accA = estimateDistanceAccuracy(
            distA, lensHeightMeters, pitchADeg, jitterDeg, isHeightCalibrated, isZeroCalibrated, postureMode
        )
        val accB = estimateDistanceAccuracy(
            distB, lensHeightMeters, pitchBDeg, jitterDeg, isHeightCalibrated, isZeroCalibrated, postureMode
        )
        val combinedErr = hypot(accA.absoluteErrorMeters * 0.75, accB.absoluteErrorMeters * 0.75)
        val relPct = if (span > 0.05) (combinedErr / span) * 100.0 else 0.0
        val worstPitch = max(pitchADeg, pitchBDeg) // closer to 0° is shallower
        val scale = classifyScale(max(distA, distB))
        val confidence = classifyConfidence(scale, combinedErr, relPct)
        val dominant = if (abs(worstPitch) < 6.0) DominantErrorSource.SHALLOW_ANGLE else accA.dominantErrorSource

        return TwoPoint3DResult(
            subMode = TwoPointSubMode.GROUND_PLANE,
            distance3DMeters = span,
            horizontalWidthMeters = span,
            verticalDeltaMeters = 0.0,
            yawDeltaDeg = yawDeltaDeg,
            pointADistanceMeters = distA,
            pointBDistanceMeters = distB,
            pitchADeg = pitchADeg,
            yawADeg = yawADeg,
            pitchBDeg = pitchBDeg,
            yawBDeg = yawBDeg,
            accuracy = AccuracyEstimate(combinedErr, relPct, scale, confidence, dominant)
        )
    }

    /**
     * Vertical-facade 2-point 3D span (width ΔX, height ΔZ, 3D diagonal) projected onto
     * the vertical plane anchored by a locked reference ground point (refDistMeters, refYawDeg).
     */
    fun computeTwoPointFacade(
        lensHeightMeters: Double,
        refDistanceMeters: Double,
        refPitchDeg: Double,
        refYawDeg: Double,
        pitchADeg: Double,
        yawADeg: Double,
        pitchBDeg: Double,
        yawBDeg: Double,
        jitterDeg: Double,
        isHeightCalibrated: Boolean,
        isZeroCalibrated: Boolean,
        postureMode: PostureMode
    ): TwoPoint3DResult {
        val dyA = shortestAngleDeltaDeg(refYawDeg, yawADeg).coerceIn(-MAX_FACADE_YAW_DEG, MAX_FACADE_YAW_DEG)
        val dyB = shortestAngleDeltaDeg(refYawDeg, yawBDeg).coerceIn(-MAX_FACADE_YAW_DEG, MAX_FACADE_YAW_DEG)
        val radA = Math.toRadians(dyA)
        val radB = Math.toRadians(dyB)

        val xA = refDistanceMeters * tan(radA)
        val zA = lensHeightMeters + (refDistanceMeters / max(0.25, cos(radA))) * tan(Math.toRadians(pitchADeg.coerceIn(-84.0, 84.0)))

        val xB = refDistanceMeters * tan(radB)
        val zB = lensHeightMeters + (refDistanceMeters / max(0.25, cos(radB))) * tan(Math.toRadians(pitchBDeg.coerceIn(-84.0, 84.0)))

        val width = abs(xB - xA)
        val verticalDelta = abs(zB - zA)
        val span3D = hypot(width, verticalDelta)
        val yawDelta = abs(shortestAngleDeltaDeg(yawADeg, yawBDeg))

        val baseAcc = estimateDistanceAccuracy(
            refDistanceMeters, lensHeightMeters, refPitchDeg, jitterDeg, isHeightCalibrated, isZeroCalibrated, postureMode
        )
        val relBase = baseAcc.relativeErrorPercent / 100.0
        val angularSpanErr = refDistanceMeters * Math.toRadians(0.4 + jitterDeg)
        val combinedErr = hypot(span3D * relBase, angularSpanErr)
        val relPct = if (span3D > 0.05) (combinedErr / span3D) * 100.0 else 0.0
        val scale = classifyScale(refDistanceMeters)

        return TwoPoint3DResult(
            subMode = TwoPointSubMode.VERTICAL_FACADE,
            distance3DMeters = span3D,
            horizontalWidthMeters = width,
            verticalDeltaMeters = verticalDelta,
            yawDeltaDeg = yawDelta,
            pointADistanceMeters = refDistanceMeters,
            pointBDistanceMeters = refDistanceMeters,
            pitchADeg = pitchADeg,
            yawADeg = yawADeg,
            pitchBDeg = pitchBDeg,
            yawBDeg = yawBDeg,
            accuracy = AccuracyEstimate(
                absoluteErrorMeters = combinedErr,
                relativeErrorPercent = relPct,
                scaleCategory = scale,
                confidenceLevel = classifyConfidence(scale, combinedErr, relPct),
                dominantErrorSource = baseAcc.dominantErrorSource
            )
        )
    }

    /**
     * Projects a previously locked 3D world ray (anchorPitchDeg, anchorYawDeg) onto normalized
     * live camera viewport coordinates (u, v in [0, 1]) using exact roll-compensated Camera2
     * pinhole intrinsics. When the anchor scrolls outside the field of view, returns a clamped
     * border direction with isOnScreen = false so the laser line smoothly tracks off-screen anchors.
     */
    fun projectWorldAnglesToScreen(
        anchorPitchDeg: Double,
        anchorYawDeg: Double,
        livePitchDeg: Double,
        liveYawDeg: Double,
        liveRollDeg: Double,
        intrinsics: CameraIntrinsics
    ): ProjectedScreenPoint {
        val ap = Math.toRadians(anchorPitchDeg)
        val ay = Math.toRadians(anchorYawDeg)
        val anchorVec = Vec3(
            x = cos(ap) * sin(ay),
            y = cos(ap) * cos(ay),
            z = sin(ap)
        )

        val lp = Math.toRadians(livePitchDeg)
        val ly = Math.toRadians(liveYawDeg)
        val lr = Math.toRadians(liveRollDeg)

        val forward = Vec3(
            x = cos(lp) * sin(ly),
            y = cos(lp) * cos(ly),
            z = sin(lp)
        )
        val right0 = Vec3(
            x = cos(ly),
            y = -sin(ly),
            z = 0.0
        )
        val up0 = Vec3(
            x = -sin(lp) * sin(ly),
            y = -sin(lp) * cos(ly),
            z = cos(lp)
        )

        val cosR = cos(lr)
        val sinR = sin(lr)
        val right = Vec3(
            x = right0.x * cosR - up0.x * sinR,
            y = right0.y * cosR - up0.y * sinR,
            z = right0.z * cosR - up0.z * sinR
        )
        val up = Vec3(
            x = right0.x * sinR + up0.x * cosR,
            y = right0.y * sinR + up0.y * cosR,
            z = right0.z * sinR + up0.z * cosR
        )

        val camZ = anchorVec.dot(forward)
        val camX = anchorVec.dot(right)
        val camY = anchorVec.dot(up)

        val zoom = intrinsics.zoomRatio.toDouble().coerceAtLeast(1.0)
        val tanHalfH = tan(Math.toRadians(intrinsics.horizontalFovDeg / 2.0)) / zoom
        val tanHalfV = tan(Math.toRadians(intrinsics.verticalFovDeg / 2.0)) / zoom

        if (camZ > 0.08) {
            val ndcX = (camX / camZ) / tanHalfH
            val ndcY = (camY / camZ) / tanHalfV
            val u = 0.5 + 0.5 * ndcX
            val v = 0.5 - 0.5 * ndcY
            val onScreen = u in 0.0..1.0 && v in 0.0..1.0
            if (onScreen) {
                return ProjectedScreenPoint(u = u, v = v, isOnScreen = true, isInFront = true)
            }
            // Project ray from screen center (0.5, 0.5) cleanly to viewport border
            val dx = u - 0.5
            val dy = v - 0.5
            val maxAxis = max(abs(dx), abs(dy)).coerceAtLeast(1e-6)
            val scale = 0.46 / maxAxis
            return ProjectedScreenPoint(
                u = (0.5 + dx * scale).coerceIn(0.04, 0.96),
                v = (0.5 + dy * scale).coerceIn(0.04, 0.96),
                isOnScreen = false,
                isInFront = true
            )
        } else {
            // Anchor is perpendicular or behind camera: clamp along screen direction
            val dx = camX
            val dy = -camY
            val maxAxis = max(abs(dx), abs(dy)).coerceAtLeast(1e-6)
            val scale = 0.46 / maxAxis
            return ProjectedScreenPoint(
                u = (0.5 + dx * scale).coerceIn(0.04, 0.96),
                v = (0.5 + dy * scale).coerceIn(0.04, 0.96),
                isOnScreen = false,
                isInFront = false
            )
        }
    }

    /**
     * Projects a normalized image pixel (u, v in [0, 1]) into a world ENU unit 3D ray using
     * Camera2 pinhole intrinsics (FOV & zoom) and the frozen pose rotation matrix R.
     */
    fun computePixelRayWorld(
        normU: Double,
        normV: Double,
        intrinsics: CameraIntrinsics,
        rotationMatrix: FloatArray,
        pitchZeroOffsetDeg: Double = 0.0
    ): Vec3 {
        val zoom = intrinsics.zoomRatio.toDouble().coerceAtLeast(1.0)
        val tanHalfH = tan(Math.toRadians(intrinsics.horizontalFovDeg / 2.0)) / zoom
        val tanHalfV = tan(Math.toRadians(intrinsics.verticalFovDeg / 2.0)) / zoom

        // Camera frame: +X right, +Y up, -Z forward
        val cx = (2.0 * normU - 1.0) * tanHalfH
        val cy = (1.0 - 2.0 * normV) * tanHalfV
        val cz = -1.0

        // Apply pitch zero-offset correction around camera +X (right) axis
        val offsetRad = Math.toRadians(-pitchZeroOffsetDeg)
        val cosO = cos(offsetRad)
        val sinO = sin(offsetRad)
        val cyAdj = cy * cosO - cz * sinO
        val czAdj = cy * sinO + cz * cosO

        val r = rotationMatrix
        val wx = r[0] * cx + r[1] * cyAdj + r[2] * czAdj
        val wy = r[3] * cx + r[4] * cyAdj + r[5] * czAdj
        val wz = r[6] * cx + r[7] * cyAdj + r[8] * czAdj

        return Vec3(wx, wy, wz).normalized()
    }

    /**
     * Computes exact 3D Freeze & Drag measurement from two pixel anchors (A and B) on a single
     * stabilized frame — completely eliminating arm movement and gyroscope yaw drift!
     *
     * - When [isGroundSpanMode] = false (Height / Vertical Facade): Point A intersects ground z=0
     *   to establish target base distance D_H; Point B intersects the vertical plane through A.
     * - When [isGroundSpanMode] = true (Ground 2-Point): Both Point A and Point B intersect ground z=0.
     */
    fun computeFreezeMeasurement(
        uA: Double,
        vA: Double,
        uB: Double,
        vB: Double,
        isGroundSpanMode: Boolean,
        lensHeightMeters: Double,
        intrinsics: CameraIntrinsics,
        sample: OrientationSample,
        pitchZeroOffsetDeg: Double,
        isHeightCalibrated: Boolean,
        isZeroCalibrated: Boolean,
        postureMode: PostureMode
    ): FreezeMeasureResult? {
        val rayA = computePixelRayWorld(uA, vA, intrinsics, sample.rotationMatrix, pitchZeroOffsetDeg)
        val rayB = computePixelRayWorld(uB, vB, intrinsics, sample.rotationMatrix, pitchZeroOffsetDeg)

        // Point A must hit the ground plane (rayA.z < -sin(1.2°))
        if (rayA.z >= -sin(Math.toRadians(MIN_DEPRESSION_ANGLE_DEG))) return null
        val tA = -lensHeightMeters / rayA.z
        val pA = Vec3(tA * rayA.x, tA * rayA.y, 0.0)
        val distA = hypot(pA.x, pA.y)
        if (!distA.isFinite() || distA <= 0.05 || distA > 500.0) return null
        val slantA = sqrt(distA * distA + lensHeightMeters * lensHeightMeters)
        val pitchADeg = Math.toDegrees(asin(rayA.z.coerceIn(-1.0, 1.0)))

        // Single-shot pinhole accuracy enjoys lower angular noise (no inter-point movement!)
        val effectiveJitter = sample.stabilityJitterDeg * 0.5

        if (isGroundSpanMode) {
            if (rayB.z >= -sin(Math.toRadians(MIN_DEPRESSION_ANGLE_DEG))) return null
            val tB = -lensHeightMeters / rayB.z
            val pB = Vec3(tB * rayB.x, tB * rayB.y, 0.0)
            val distB = hypot(pB.x, pB.y)
            if (!distB.isFinite() || distB <= 0.05 || distB > 500.0) return null
            val span = (pB - pA).norm()
            val pitchBDeg = Math.toDegrees(asin(rayB.z.coerceIn(-1.0, 1.0)))
            val accA = estimateDistanceAccuracy(
                distA, lensHeightMeters, pitchADeg, effectiveJitter, isHeightCalibrated, isZeroCalibrated, postureMode
            )
            val relPct = accA.relativeErrorPercent
            val absErr = span * (relPct / 100.0) + 0.015
            val scale = classifyScale(max(distA, distB))
            return FreezeMeasureResult(
                isGroundSpanMode = true,
                horizontalDistanceMeters = distA,
                slantDistanceMeters = slantA,
                objectHeightMeters = 0.0,
                lateralWidthMeters = span,
                span3DMeters = span,
                accuracy = AccuracyEstimate(
                    absoluteErrorMeters = absErr,
                    relativeErrorPercent = if (span > 0.05) (absErr / span) * 100.0 else 0.0,
                    scaleCategory = scale,
                    confidenceLevel = classifyConfidence(scale, absErr, if (span > 0.05) (absErr / span) * 100.0 else 0.0),
                    dominantErrorSource = if (abs(max(pitchADeg, pitchBDeg)) < 6.0) DominantErrorSource.SHALLOW_ANGLE else accA.dominantErrorSource
                )
            )
        } else {
            // Intersect rayB with vertical plane through pA perpendicular to horizontal direction of pA
            val normalX = pA.x / distA
            val normalY = pA.y / distA
            val denom = normalX * rayB.x + normalY * rayB.y
            if (denom <= 0.15) return null
            val tB = distA / denom
            val qB = Vec3(tB * rayB.x, tB * rayB.y, lensHeightMeters + tB * rayB.z)
            val height = qB.z.coerceAtLeast(0.0)
            val lateralWidth = hypot(qB.x - pA.x, qB.y - pA.y)
            val span3D = hypot(lateralWidth, height)
            val pitchBDeg = Math.toDegrees(asin(rayB.z.coerceIn(-1.0, 1.0)))

            val acc = estimateHeightAccuracy(
                objectHeightMeters = max(height, span3D),
                baseDistanceMeters = distA,
                lensHeightMeters = lensHeightMeters,
                basePitchDeg = pitchADeg,
                topPitchDeg = pitchBDeg,
                jitterDeg = effectiveJitter,
                isHeightCalibrated = isHeightCalibrated,
                isZeroCalibrated = isZeroCalibrated,
                postureMode = postureMode
            )
            return FreezeMeasureResult(
                isGroundSpanMode = false,
                horizontalDistanceMeters = distA,
                slantDistanceMeters = slantA,
                objectHeightMeters = height,
                lateralWidthMeters = lateralWidth,
                span3DMeters = span3D,
                accuracy = acc
            )
        }
    }

    /**
     * RSS Dual-Source Error Propagation for Ground Distance:
     * ΔD = sqrt( (D * ΔH / H)^2 + (H / sin²(|θ|) * Δθ_rad)^2 )
     */
    fun estimateDistanceAccuracy(
        distanceMeters: Double,
        lensHeightMeters: Double,
        pitchDeg: Double,
        jitterDeg: Double,
        isHeightCalibrated: Boolean,
        isZeroCalibrated: Boolean,
        postureMode: PostureMode
    ): AccuracyEstimate {
        val sigmaHeightM = when {
            postureMode == PostureMode.CUSTOM_TRIPOD || isHeightCalibrated -> 0.012
            postureMode == PostureMode.STANDING_EYE -> 0.032
            else -> 0.042
        }
        val baseAngleBiasDeg = if (isZeroCalibrated) 0.16 else 0.35
        val sigmaAngleDeg = hypot(baseAngleBiasDeg, jitterDeg.coerceAtLeast(0.04))
        val sigmaAngleRad = Math.toRadians(sigmaAngleDeg)

        val depRad = Math.toRadians(abs(pitchDeg).coerceIn(MIN_DEPRESSION_ANGLE_DEG, MAX_DEPRESSION_ANGLE_DEG))
        val sinDep = sin(depRad).coerceAtLeast(0.02)

        val errFromHeight = distanceMeters * (sigmaHeightM / lensHeightMeters.coerceAtLeast(0.2))
        val errFromAngle = (lensHeightMeters / (sinDep * sinDep)) * sigmaAngleRad

        val totalErr = hypot(errFromHeight, errFromAngle)
        val relPct = if (distanceMeters > 0.05) (totalErr / distanceMeters) * 100.0 else 0.0
        val scale = classifyScale(distanceMeters)
        val confidence = classifyConfidence(scale, totalErr, relPct)

        val dominant = when {
            jitterDeg > 0.35 -> DominantErrorSource.HAND_JITTER
            errFromAngle > errFromHeight * 1.35 && abs(pitchDeg) < 7.0 -> DominantErrorSource.SHALLOW_ANGLE
            errFromHeight > errFromAngle * 1.25 && !isHeightCalibrated && postureMode != PostureMode.CUSTOM_TRIPOD ->
                DominantErrorSource.LENS_HEIGHT
            else -> DominantErrorSource.BALANCED
        }

        return AccuracyEstimate(
            absoluteErrorMeters = totalErr,
            relativeErrorPercent = relPct,
            scaleCategory = scale,
            confidenceLevel = confidence,
            dominantErrorSource = dominant
        )
    }

    /**
     * RSS Error Propagation for Object Height H_obj = H_lens + D * tan(θ_2).
     */
    fun estimateHeightAccuracy(
        objectHeightMeters: Double,
        baseDistanceMeters: Double,
        lensHeightMeters: Double,
        basePitchDeg: Double,
        topPitchDeg: Double,
        jitterDeg: Double,
        isHeightCalibrated: Boolean,
        isZeroCalibrated: Boolean,
        postureMode: PostureMode
    ): AccuracyEstimate {
        val distAcc = estimateDistanceAccuracy(
            distanceMeters = baseDistanceMeters,
            lensHeightMeters = lensHeightMeters,
            pitchDeg = basePitchDeg,
            jitterDeg = jitterDeg,
            isHeightCalibrated = isHeightCalibrated,
            isZeroCalibrated = isZeroCalibrated,
            postureMode = postureMode
        )
        val sigmaHeightM = when {
            postureMode == PostureMode.CUSTOM_TRIPOD || isHeightCalibrated -> 0.012
            postureMode == PostureMode.STANDING_EYE -> 0.032
            else -> 0.042
        }
        val baseAngleBiasDeg = if (isZeroCalibrated) 0.16 else 0.35
        val sigmaAngleRad = Math.toRadians(hypot(baseAngleBiasDeg, jitterDeg.coerceAtLeast(0.04)))

        val topRad = Math.toRadians(topPitchDeg.coerceIn(-80.0, 80.0))
        val cosTop = cos(topRad).coerceAtLeast(0.15)

        val termLens = sigmaHeightM
        val termDist = distAcc.absoluteErrorMeters * abs(tan(topRad))
        val termTopAngle = (baseDistanceMeters / (cosTop * cosTop)) * sigmaAngleRad

        val totalErr = sqrt(termLens * termLens + termDist * termDist + termTopAngle * termTopAngle)
        val refSize = max(objectHeightMeters, 0.20)
        val relPct = (totalErr / refSize) * 100.0
        val scale = classifyScale(max(baseDistanceMeters, objectHeightMeters))
        val confidence = classifyConfidence(scale, totalErr, relPct)

        return AccuracyEstimate(
            absoluteErrorMeters = totalErr,
            relativeErrorPercent = relPct,
            scaleCategory = scale,
            confidenceLevel = confidence,
            dominantErrorSource = distAcc.dominantErrorSource
        )
    }

    fun classifyScale(characteristicMeters: Double): ScaleCategory = when {
        characteristicMeters < 3.0 -> ScaleCategory.CLOSE_OBJECT
        characteristicMeters <= 12.0 -> ScaleCategory.MEDIUM_SPACE
        else -> ScaleCategory.FAR_BUILDING
    }

    fun classifyConfidence(
        scale: ScaleCategory,
        absErrorMeters: Double,
        relErrorPercent: Double
    ): ConfidenceLevel = when (scale) {
        ScaleCategory.CLOSE_OBJECT -> when {
            absErrorMeters <= 0.05 || relErrorPercent <= 3.5 -> ConfidenceLevel.HIGH
            relErrorPercent <= 8.0 -> ConfidenceLevel.ACCEPTABLE
            else -> ConfidenceLevel.LOW_CAUTION
        }
        ScaleCategory.MEDIUM_SPACE -> when {
            relErrorPercent <= 4.5 -> ConfidenceLevel.HIGH
            relErrorPercent <= 9.5 -> ConfidenceLevel.ACCEPTABLE
            else -> ConfidenceLevel.LOW_CAUTION
        }
        ScaleCategory.FAR_BUILDING -> when {
            relErrorPercent <= 6.5 -> ConfidenceLevel.HIGH
            relErrorPercent <= 12.5 -> ConfidenceLevel.ACCEPTABLE
            else -> ConfidenceLevel.LOW_CAUTION
        }
    }

    /**
     * Solves exact effective lens height from a known ground distance calibration shot.
     */
    fun solveLensHeightFromKnownDistance(
        knownDistanceMeters: Double,
        measuredPitchDeg: Double
    ): Double? {
        if (knownDistanceMeters < 0.5 || knownDistanceMeters > 50.0) return null
        val depDeg = -measuredPitchDeg
        if (depDeg < 2.5 || depDeg > 82.0) return null
        val h = knownDistanceMeters * tan(Math.toRadians(depDeg))
        return if (h in 0.20..4.50) h else null
    }

    /**
     * Converts pitch angle in degrees to engineering slope percentage (rise / run * 100%).
     */
    fun pitchToSlopePercent(pitchDeg: Double): Double {
        val clamped = abs(pitchDeg).coerceAtMost(84.0)
        return tan(Math.toRadians(clamped)) * 100.0
    }

    fun metersToFeet(meters: Double): Double = meters * 3.280839895

    fun formatDistance(meters: Double, unitSystem: UnitSystem): Pair<String, String> {
        return when (unitSystem) {
            UnitSystem.METRIC -> {
                if (abs(meters) < 1.0) {
                    String.format(java.util.Locale.US, "%.1f", meters * 100.0) to "cm"
                } else {
                    String.format(java.util.Locale.US, "%.2f", meters) to "m"
                }
            }
            UnitSystem.IMPERIAL -> {
                val ft = metersToFeet(meters)
                if (abs(ft) < 3.0) {
                    String.format(java.util.Locale.US, "%.1f", ft * 12.0) to "in"
                } else {
                    String.format(java.util.Locale.US, "%.2f", ft) to "ft"
                }
            }
        }
    }

    fun formatErrorMargin(errorMeters: Double, unitSystem: UnitSystem): String {
        return when (unitSystem) {
            UnitSystem.METRIC -> {
                if (errorMeters < 0.50) {
                    String.format(java.util.Locale.US, "±%.1f cm", errorMeters * 100.0)
                } else {
                    String.format(java.util.Locale.US, "±%.2f m", errorMeters)
                }
            }
            UnitSystem.IMPERIAL -> {
                val ft = metersToFeet(errorMeters)
                if (ft < 1.5) {
                    String.format(java.util.Locale.US, "±%.1f in", ft * 12.0)
                } else {
                    String.format(java.util.Locale.US, "±%.2f ft", ft)
                }
            }
        }
    }
}
