package com.example

import com.example.domain.CameraIntrinsics
import com.example.domain.ConfidenceLevel
import com.example.domain.DominantErrorSource
import com.example.domain.OrientationSample
import com.example.domain.PostureMode
import com.example.domain.RangefinderMath
import com.example.domain.ScaleCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class RangefinderMathTest {

    @Test
    fun postureHeightModel_calculatesExpectedLensHeight() {
        assertEquals(
            1.36,
            RangefinderMath.computeLensHeightFromPosture(170, PostureMode.STANDING_CHEST, 1.50),
            0.001
        )
        assertEquals(
            1.564,
            RangefinderMath.computeLensHeightFromPosture(170, PostureMode.STANDING_EYE, 1.50),
            0.001
        )
        assertEquals(
            1.054,
            RangefinderMath.computeLensHeightFromPosture(170, PostureMode.SEATED, 1.50),
            0.001
        )
        assertEquals(
            1.85,
            RangefinderMath.computeLensHeightFromPosture(170, PostureMode.CUSTOM_TRIPOD, 1.85),
            0.001
        )
    }

    @Test
    fun groundDistance_at45Degrees_matchesLensHeightExactly() {
        val result = RangefinderMath.computeGroundDistance(lensHeightMeters = 1.50, pitchDeg = -45.0)
        assertNotNull(result)
        assertEquals(1.50, result!!.first, 1e-4)
        assertEquals(1.50 * sqrt(2.0), result.second, 1e-4)
    }

    @Test
    fun groundDistance_aboveHorizon_returnsNull() {
        assertNull(RangefinderMath.computeGroundDistance(1.50, 0.0))
        assertNull(RangefinderMath.computeGroundDistance(1.50, 15.0))
    }

    @Test
    fun liveHeightTracking_handlesBelowLevelAndAboveLensTargets() {
        // Standing 4.0m from target with 1.50m lens height
        val belowLens = RangefinderMath.computeLiveHeightTracking(
            baseHorizontalDistanceMeters = 4.0,
            baseSlantDistanceMeters = sqrt(16.0 + 2.25),
            basePitchDeg = -20.556,
            baseYawDeg = 0.0,
            livePitchDeg = -14.036, // tan(-14.036°) ≈ -0.25 -> 1.50 - 1.0 = 0.50m
            liveYawDeg = 0.0,
            lensHeightMeters = 1.50,
            jitterDeg = 0.08,
            isHeightCalibrated = true,
            isZeroCalibrated = true,
            postureMode = PostureMode.CUSTOM_TRIPOD
        )
        assertEquals(0.50, belowLens.liveHeightMeters, 0.02)

        val aboveLens = RangefinderMath.computeLiveHeightTracking(
            baseHorizontalDistanceMeters = 4.0,
            baseSlantDistanceMeters = sqrt(16.0 + 2.25),
            basePitchDeg = -20.556,
            baseYawDeg = 0.0,
            livePitchDeg = 45.0, // 1.50 + 4.0 * tan(45°) = 5.50m
            liveYawDeg = 0.0,
            lensHeightMeters = 1.50,
            jitterDeg = 0.08,
            isHeightCalibrated = true,
            isZeroCalibrated = true,
            postureMode = PostureMode.CUSTOM_TRIPOD
        )
        assertEquals(5.50, aboveLens.liveHeightMeters, 0.01)
    }

    @Test
    fun shortestAngleDelta_handles360Wraparound() {
        assertEquals(10.0, RangefinderMath.shortestAngleDeltaDeg(355.0, 5.0), 1e-6)
        assertEquals(-10.0, RangefinderMath.shortestAngleDeltaDeg(5.0, 355.0), 1e-6)
        assertEquals(90.0, RangefinderMath.shortestAngleDeltaDeg(270.0, 0.0), 1e-6)
    }

    @Test
    fun twoPointGround_lawOfCosines_with90DegreeYaw() {
        // Point A at 3m (yaw 355°), Point B at 4m (yaw 85°) -> Δyaw = 90° -> hypotenuse = 5.0m
        val pitchA = -Math.toDegrees(kotlin.math.atan(1.5 / 3.0))
        val pitchB = -Math.toDegrees(kotlin.math.atan(1.5 / 4.0))
        val res = RangefinderMath.computeTwoPointGround(
            lensHeightMeters = 1.5,
            pitchADeg = pitchA,
            yawADeg = 355.0,
            pitchBDeg = pitchB,
            yawBDeg = 85.0,
            jitterDeg = 0.08,
            isHeightCalibrated = true,
            isZeroCalibrated = true,
            postureMode = PostureMode.CUSTOM_TRIPOD
        )
        assertNotNull(res)
        assertEquals(90.0, res!!.yawDeltaDeg, 1e-4)
        assertEquals(5.0, res.distance3DMeters, 0.01)
    }

    @Test
    fun twoPointFacade_computes3DDiagonalWidthAndHeight() {
        // Reference wall at D = 4.0m, yaw = 0°. Point A at yaw = 0°, pitch = 0° (x=0, z=1.5)
        // Point B at yaw = +45° (x = 4.0), pitch such that z = 4.5 (Δz = 3.0) -> 3D span = 5.0m
        val planeRangeB = 4.0 / cos(Math.toRadians(45.0))
        val pitchB = Math.toDegrees(kotlin.math.atan(3.0 / planeRangeB))
        val res = RangefinderMath.computeTwoPointFacade(
            lensHeightMeters = 1.5,
            refDistanceMeters = 4.0,
            refPitchDeg = -20.556,
            refYawDeg = 0.0,
            pitchADeg = 0.0,
            yawADeg = 0.0,
            pitchBDeg = pitchB,
            yawBDeg = 45.0,
            jitterDeg = 0.08,
            isHeightCalibrated = true,
            isZeroCalibrated = true,
            postureMode = PostureMode.CUSTOM_TRIPOD
        )
        assertEquals(4.0, res.horizontalWidthMeters, 0.01)
        assertEquals(3.0, res.verticalDeltaMeters, 0.01)
        assertEquals(5.0, res.distance3DMeters, 0.02)
    }

    @Test
    fun trimmedMean_eliminatesTouchTapImpulseSpike() {
        val readings = listOf(-25.0, -25.1, -24.9, -25.0, -25.0, -24.95, -25.05, -29.8, -21.2, -25.0)
        val trimmed = RangefinderMath.trimmedMean(readings, trimFraction = 0.2)
        assertEquals(-25.0, trimmed, 0.05)

        val circular = RangefinderMath.trimmedMeanAngleDeg(listOf(359.5, 0.2, 0.1, 359.8, 0.0, 12.0, 345.0), 0.2)
        assertTrue(circular > 359.0 || circular < 1.0)
    }

    @Test
    fun freezePinholeProjection_computesHeightFromSingleStabilizedFrame() {
        // Phone held perfectly level (pitch 0°, facing North: device -Z = world +Y, +Y = world +Z, +X = world +X)
        val levelMatrix = floatArrayOf(
            1f, 0f, 0f,
            0f, 0f, -1f,
            0f, 1f, 0f
        )
        val sample = OrientationSample(
            pitchDeg = 0.0,
            rollDeg = 0.0,
            azimuthDeg = 0.0,
            rotationMatrix = levelMatrix,
            stabilityJitterDeg = 0.05
        )
        // Vertical FOV = 90° -> tan(45°) = 1.0.
        // At normV = 0.75 (halfway down bottom half): cy = -0.5, cz = -1.0 -> slope -0.5 -> hits ground at D = 2 * H = 3.0m!
        // At normV = 0.25 (halfway up top half): cy = +0.5, cz = -1.0 -> height = H + 3.0 * 0.5 = 3.0m!
        val intrinsics = CameraIntrinsics(horizontalFovDeg = 60.0, verticalFovDeg = 90.0, zoomRatio = 1.0f)
        val res = RangefinderMath.computeFreezeMeasurement(
            uA = 0.5,
            vA = 0.75,
            uB = 0.5,
            vB = 0.25,
            isGroundSpanMode = false,
            lensHeightMeters = 1.50,
            intrinsics = intrinsics,
            sample = sample,
            pitchZeroOffsetDeg = 0.0,
            isHeightCalibrated = true,
            isZeroCalibrated = true,
            postureMode = PostureMode.CUSTOM_TRIPOD
        )
        assertNotNull(res)
        assertEquals(3.0, res!!.horizontalDistanceMeters, 0.02)
        assertEquals(3.0, res.objectHeightMeters, 0.02)
    }

    @Test
    fun knownDistanceCalibration_solvesTrueLensHeight() {
        // Known distance = 2.0m, pitch = -36.87° (tan ≈ 0.75) -> H = 1.50m
        val solved = RangefinderMath.solveLensHeightFromKnownDistance(2.0, -36.87)
        assertNotNull(solved)
        assertEquals(1.50, solved!!, 0.01)
    }

    @Test
    fun scaleAwareAccuracy_differentiatesCloseObjectVsFarBuilding() {
        val closeUncalibrated = RangefinderMath.estimateDistanceAccuracy(
            distanceMeters = 1.8,
            lensHeightMeters = 1.36,
            pitchDeg = -37.0,
            jitterDeg = 0.08,
            isHeightCalibrated = false,
            isZeroCalibrated = false,
            postureMode = PostureMode.STANDING_CHEST
        )
        assertEquals(ScaleCategory.CLOSE_OBJECT, closeUncalibrated.scaleCategory)
        assertEquals(DominantErrorSource.LENS_HEIGHT, closeUncalibrated.dominantErrorSource)

        val closeCalibrated = RangefinderMath.estimateDistanceAccuracy(
            distanceMeters = 1.8,
            lensHeightMeters = 1.36,
            pitchDeg = -37.0,
            jitterDeg = 0.08,
            isHeightCalibrated = true,
            isZeroCalibrated = true,
            postureMode = PostureMode.CUSTOM_TRIPOD
        )
        assertTrue(closeCalibrated.absoluteErrorMeters < closeUncalibrated.absoluteErrorMeters)
        assertEquals(ConfidenceLevel.HIGH, closeCalibrated.confidenceLevel)

        val farCalibrated = RangefinderMath.estimateDistanceAccuracy(
            distanceMeters = 28.0,
            lensHeightMeters = 1.36,
            pitchDeg = -2.8,
            jitterDeg = 0.12,
            isHeightCalibrated = true,
            isZeroCalibrated = true,
            postureMode = PostureMode.STANDING_CHEST
        )
        assertEquals(ScaleCategory.FAR_BUILDING, farCalibrated.scaleCategory)
        assertEquals(DominantErrorSource.SHALLOW_ANGLE, farCalibrated.dominantErrorSource)
        assertEquals(ConfidenceLevel.ACCEPTABLE, farCalibrated.confidenceLevel)

        val farTooShallow = RangefinderMath.estimateDistanceAccuracy(
            distanceMeters = 45.0,
            lensHeightMeters = 1.36,
            pitchDeg = -1.7,
            jitterDeg = 0.25,
            isHeightCalibrated = false,
            isZeroCalibrated = false,
            postureMode = PostureMode.STANDING_CHEST
        )
        assertEquals(ScaleCategory.FAR_BUILDING, farTooShallow.scaleCategory)
        assertEquals(DominantErrorSource.SHALLOW_ANGLE, farTooShallow.dominantErrorSource)
        assertEquals(ConfidenceLevel.LOW_CAUTION, farTooShallow.confidenceLevel)
    }

    @Test
    fun rotationMatrixExtraction_isImmuneToRollAndAppliesZeroOffset() {
        // Phone tilted down 30° around X, then rolled 20° around Z: -Z axis still points at pitch -30°!
        val pitchRad = Math.toRadians(-30.0)
        val rollRad = Math.toRadians(20.0)
        // Base portrait facing North tilted by pitchRad:
        // World optical axis (-Z) = (0, cos(-30°), sin(-30°))
        val cP = cos(pitchRad)
        val sP = sin(pitchRad)
        val cR = cos(rollRad)
        val sR = sin(rollRad)
        // Apply roll around device Z (rotates columns 0 and 1, leaves column 2 invariant!)
        val matrix = floatArrayOf(
            cR.toFloat(), (-sR).toFloat(), 0f,
            (-sP * sR).toFloat(), (-sP * cR).toFloat(), (-cP).toFloat(),
            (cP * sR).toFloat(), (cP * cR).toFloat(), (-sP).toFloat()
        )
        val extracted = RangefinderMath.extractOrientationFromRotationMatrix(matrix, pitchZeroOffsetDeg = 0.0)
        assertEquals(-30.0, extracted.pitchDeg, 0.05)

        val withOffset = RangefinderMath.extractOrientationFromRotationMatrix(matrix, pitchZeroOffsetDeg = -1.5)
        assertEquals(-28.5, withOffset.pitchDeg, 0.05)
    }

    @Test
    fun projectWorldAnglesToScreen_tracksBaseAndLateralAnchorsAccurately() {
        val intrinsics = CameraIntrinsics(horizontalFovDeg = 50.0, verticalFovDeg = 64.0, zoomRatio = 1.0f)

        // Same angle -> exact center of screen (0.5, 0.5)
        val center = RangefinderMath.projectWorldAnglesToScreen(
            anchorPitchDeg = -25.0,
            anchorYawDeg = 10.0,
            livePitchDeg = -25.0,
            liveYawDeg = 10.0,
            liveRollDeg = 0.0,
            intrinsics = intrinsics
        )
        assertTrue(center.isOnScreen)
        assertEquals(0.5, center.u, 0.005)
        assertEquals(0.5, center.v, 0.005)

        // Tilt camera UP from -25° to -5° -> locked base shifts down toward bottom of screen (v > 0.5)
        val baseDown = RangefinderMath.projectWorldAnglesToScreen(
            anchorPitchDeg = -25.0,
            anchorYawDeg = 0.0,
            livePitchDeg = -5.0,
            liveYawDeg = 0.0,
            liveRollDeg = 0.0,
            intrinsics = intrinsics
        )
        assertTrue(baseDown.isOnScreen)
        assertEquals(0.5, baseDown.u, 0.01)
        assertTrue("Locked base should project below center", baseDown.v > 0.75)

        // Pan camera RIGHT by +15° -> locked Point A shifts LEFT (u < 0.5)
        val pointALeft = RangefinderMath.projectWorldAnglesToScreen(
            anchorPitchDeg = -10.0,
            anchorYawDeg = 0.0,
            livePitchDeg = -10.0,
            liveYawDeg = 15.0,
            liveRollDeg = 0.0,
            intrinsics = intrinsics
        )
        assertTrue(pointALeft.isOnScreen)
        assertTrue("Locked point A should project left of center", pointALeft.u < 0.28)

        // Far off-screen anchor (> 60° away) -> cleanly clamped to border with isOnScreen = false
        val offScreen = RangefinderMath.projectWorldAnglesToScreen(
            anchorPitchDeg = -45.0,
            anchorYawDeg = 0.0,
            livePitchDeg = 30.0,
            liveYawDeg = 0.0,
            liveRollDeg = 0.0,
            intrinsics = intrinsics
        )
        assertTrue(!offScreen.isOnScreen)
        assertTrue(offScreen.v >= 0.90)
    }
}
