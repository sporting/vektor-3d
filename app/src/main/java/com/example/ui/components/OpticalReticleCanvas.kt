package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.LiveGroundReading
import com.example.domain.LiveHeightTracking
import com.example.domain.OrientationSample
import com.example.domain.ProjectedScreenPoint
import com.example.domain.RangefinderMath
import com.example.domain.StabilityLevel
import com.example.domain.TwoPoint3DResult
import com.example.domain.UnitSystem
import com.example.ui.theme.CarbonVoid
import com.example.ui.theme.EngravedHairline
import com.example.ui.theme.EtchedMuted
import com.example.ui.theme.GlassCarbon
import com.example.ui.theme.InstrumentAmber
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OpticalLime
import com.example.ui.theme.OpticalPaper
import com.example.ui.theme.PrecisionCrimson
import com.example.ui.theme.SignalOrange
import com.example.ui.theme.TelemetryMicroStyle
import com.example.ui.theme.TitaniumSlate
import com.example.viewmodel.CaptureCountdownState
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Describes a world-anchored 3D laser line projected onto the live camera viewfinder.
 * When [endAnchor] is null, the line dynamically tracks from [startAnchor] to the live center reticle.
 */
data class HudLaserLineOverlay(
    val startAnchor: ProjectedScreenPoint,
    val startLabel: String = "A",
    val endAnchor: ProjectedScreenPoint? = null,
    val endLabel: String? = null,
    val showRightAngleGuides: Boolean = false,
    val midpointLabel: String? = null
)

/**
 * 2026 Neo-Tactile Open-Aperture Optical Reticle + World-Anchored Live Laser Measurement Lines +
 * Right-Edge Mechanical Vernier Pitch Ruler + Dynamic Roll Horizon Wings + Anti-Shake Countdown Ring.
 */
@Composable
fun OpticalReticleOverlay(
    orientation: OrientationSample,
    countdownState: CaptureCountdownState,
    liveGroundReading: LiveGroundReading?,
    liveHeightTracking: LiveHeightTracking?,
    liveTwoPointPreview: TwoPoint3DResult?,
    laserLineOverlay: HudLaserLineOverlay?,
    unitSystem: UnitSystem,
    isBaseLocked: Boolean,
    modifier: Modifier = Modifier
) {
    val ringColor by animateColorAsState(
        targetValue = when {
            countdownState is CaptureCountdownState.CountingDown && countdownState.isSamplingWindow -> OpticalLime
            countdownState is CaptureCountdownState.CountingDown -> SignalOrange
            countdownState is CaptureCountdownState.WaitingSteady -> OpticalLime
            orientation.stabilityLevel == StabilityLevel.STABLE -> OpticalLime
            orientation.stabilityLevel == StabilityLevel.MODERATE -> InstrumentAmber
            else -> PrecisionCrimson
        },
        label = "reticleRingColor"
    )

    val apertureScale by animateFloatAsState(
        targetValue = when {
            countdownState is CaptureCountdownState.CountingDown && countdownState.isSamplingWindow -> 0.82f
            orientation.stabilityLevel == StabilityLevel.STABLE -> 0.92f
            else -> 1.06f
        },
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 320f),
        label = "apertureScale"
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val heightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        val startPx = laserLineOverlay?.let {
            Offset((it.startAnchor.u * widthPx).toFloat(), (it.startAnchor.v * heightPx).toFloat())
        }
        val endPx = laserLineOverlay?.let {
            if (it.endAnchor != null) {
                Offset((it.endAnchor.u * widthPx).toFloat(), (it.endAnchor.v * heightPx).toFloat())
            } else {
                Offset(widthPx / 2f, heightPx / 2f)
            }
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f

            // 0. World-Anchored Live Laser Measurement Line (Single-Point & 2-Point 3D!)
            if (laserLineOverlay != null && startPx != null && endPx != null) {
                val segLen = hypot(endPx.x - startPx.x, endPx.y - startPx.y)
                if (segLen > 8f) {
                    // Optional right-angle vertical/horizontal dashed helper guides
                    if (laserLineOverlay.showRightAngleGuides &&
                        abs(endPx.x - startPx.x) > 18.dp.toPx() &&
                        abs(endPx.y - startPx.y) > 18.dp.toPx()
                    ) {
                        val corner = Offset(startPx.x, endPx.y)
                        val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                        drawLine(
                            color = OpticalPaper.copy(alpha = 0.38f),
                            start = startPx,
                            end = corner,
                            strokeWidth = 1.3.dp.toPx(),
                            pathEffect = dash
                        )
                        drawLine(
                            color = OpticalPaper.copy(alpha = 0.38f),
                            start = corner,
                            end = endPx,
                            strokeWidth = 1.3.dp.toPx(),
                            pathEffect = dash
                        )
                    }

                    // Soft glow under primary optical laser line
                    drawLine(
                        color = OpticalLime.copy(alpha = 0.24f),
                        start = startPx,
                        end = endPx,
                        strokeWidth = 6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    // Primary laser line (dashed when anchor is off-screen, solid when on-screen)
                    val isAnyOffScreen = !laserLineOverlay.startAnchor.isOnScreen ||
                        (laserLineOverlay.endAnchor != null && !laserLineOverlay.endAnchor.isOnScreen)
                    drawLine(
                        color = OpticalLime,
                        start = startPx,
                        end = endPx,
                        strokeWidth = 2.2.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = if (isAnyOffScreen) {
                            PathEffect.dashPathEffect(floatArrayOf(14f, 8f))
                        } else {
                            null
                        }
                    )
                }

                // Start Anchor Pin (Signal Orange)
                drawHudAnchorPin(
                    center = startPx,
                    color = SignalOrange,
                    isOnScreen = laserLineOverlay.startAnchor.isOnScreen
                )

                // End Anchor Pin (Optical Lime, when both points are locked/completed)
                if (laserLineOverlay.endAnchor != null) {
                    drawHudAnchorPin(
                        center = endPx,
                        color = OpticalLime,
                        isOnScreen = laserLineOverlay.endAnchor.isOnScreen
                    )
                }
            }

            // 1. Subtle Corner Optical Framing L-Brackets (Leica M viewfinder aesthetic)
            val frameInsetX = w * 0.08f
            val frameInsetY = h * 0.22f
            val bracketLen = 22.dp.toPx()
            val bracketColor = OpticalPaper.copy(alpha = 0.30f)
            val strokeThin = 1.2.dp.toPx()

            // Top-Left
            drawLine(bracketColor, Offset(frameInsetX, frameInsetY), Offset(frameInsetX + bracketLen, frameInsetY), strokeThin)
            drawLine(bracketColor, Offset(frameInsetX, frameInsetY), Offset(frameInsetX, frameInsetY + bracketLen), strokeThin)
            // Top-Right
            drawLine(bracketColor, Offset(w - frameInsetX, frameInsetY), Offset(w - frameInsetX - bracketLen, frameInsetY), strokeThin)
            drawLine(bracketColor, Offset(w - frameInsetX, frameInsetY), Offset(w - frameInsetX, frameInsetY + bracketLen), strokeThin)
            // Bottom-Left
            drawLine(bracketColor, Offset(frameInsetX, h - frameInsetY), Offset(frameInsetX + bracketLen, h - frameInsetY), strokeThin)
            drawLine(bracketColor, Offset(frameInsetX, h - frameInsetY), Offset(frameInsetX, h - frameInsetY - bracketLen), strokeThin)
            // Bottom-Right
            drawLine(bracketColor, Offset(w - frameInsetX, h - frameInsetY), Offset(w - frameInsetX - bracketLen, h - frameInsetY), strokeThin)
            drawLine(bracketColor, Offset(w - frameInsetX, h - frameInsetY), Offset(w - frameInsetX, h - frameInsetY - bracketLen), strokeThin)

            // 2. Open-Aperture Center Reticle (never blocks target edge pixel!)
            val baseRadius = 30.dp.toPx() * apertureScale
            val innerGap = 8.dp.toPx()
            val hairOuter = baseRadius + 16.dp.toPx()

            val hairColor = OpticalPaper.copy(alpha = 0.88f)
            drawLine(hairColor, Offset(cx - hairOuter, cy), Offset(cx - innerGap, cy), 1.3.dp.toPx(), StrokeCap.Round)
            drawLine(hairColor, Offset(cx + innerGap, cy), Offset(cx + hairOuter, cy), 1.3.dp.toPx(), StrokeCap.Round)
            drawLine(hairColor, Offset(cx, cy - hairOuter), Offset(cx, cy - innerGap), 1.3.dp.toPx(), StrokeCap.Round)
            drawLine(hairColor, Offset(cx, cy + innerGap), Offset(cx, cy + hairOuter), 1.3.dp.toPx(), StrokeCap.Round)

            // Precision center laser dot (Signal Orange normally, Lime when tracking from locked anchor)
            val isLiveTracking = isBaseLocked || liveTwoPointPreview != null
            drawCircle(
                color = if (isLiveTracking) OpticalLime else SignalOrange,
                radius = 2.6.dp.toPx(),
                center = Offset(cx, cy)
            )

            // Outer stability / base aperture ring
            drawCircle(
                color = ringColor.copy(alpha = 0.25f),
                radius = baseRadius,
                center = Offset(cx, cy),
                style = Stroke(width = 1.2.dp.toPx())
            )

            // Dynamic Roll-compensated Artificial Horizon Wings
            val rollRadClamped = (-orientation.rollDeg).toFloat().coerceIn(-45f, 45f)
            val wingInner = baseRadius + 24.dp.toPx()
            val wingOuter = baseRadius + 46.dp.toPx()
            val horizonColor = if (abs(orientation.rollDeg) <= 1.5) OpticalLime else OpticalPaper.copy(alpha = 0.55f)
            rotate(degrees = rollRadClamped, pivot = Offset(cx, cy)) {
                drawLine(horizonColor, Offset(cx - wingOuter, cy), Offset(cx - wingInner, cy), 1.8.dp.toPx(), StrokeCap.Round)
                drawLine(horizonColor, Offset(cx + wingInner, cy), Offset(cx + wingOuter, cy), 1.8.dp.toPx(), StrokeCap.Round)
                drawLine(horizonColor, Offset(cx - wingInner, cy), Offset(cx - wingInner, cy + 5.dp.toPx()), 1.5.dp.toPx())
                drawLine(horizonColor, Offset(cx + wingInner, cy), Offset(cx + wingInner, cy + 5.dp.toPx()), 1.5.dp.toPx())
            }

            // 3. Anti-Shake Countdown / AUTO Steady Sweeping Progress Arc
            val arcRadius = baseRadius + 6.dp.toPx()
            val arcTopLeft = Offset(cx - arcRadius, cy - arcRadius)
            val arcSize = Size(arcRadius * 2f, arcRadius * 2f)
            when (countdownState) {
                is CaptureCountdownState.CountingDown -> {
                    val progress = if (countdownState.totalMillis > 0) {
                        1f - (countdownState.remainingMillis.toFloat() / countdownState.totalMillis.toFloat())
                    } else 1f
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = (progress.coerceIn(0.02f, 1f)) * 360f,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                is CaptureCountdownState.WaitingSteady -> {
                    drawArc(
                        color = OpticalLime,
                        startAngle = -90f,
                        sweepAngle = countdownState.steadyProgress.coerceIn(0.05f, 1f) * 360f,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                CaptureCountdownState.Idle -> {
                    val sweep = when (orientation.stabilityLevel) {
                        StabilityLevel.STABLE -> 58f
                        StabilityLevel.MODERATE -> 32f
                        StabilityLevel.SHAKY -> 14f
                    }
                    for (quad in 0 until 4) {
                        drawArc(
                            color = ringColor.copy(alpha = 0.85f),
                            startAngle = quad * 90f + 16f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
            }

            // 4. Right-Edge Mechanical Vernier Pitch Ruler
            val rulerX = w - 16.dp.toPx()
            val rulerHalfH = h * 0.17f
            val rulerTop = cy - rulerHalfH
            val rulerBottom = cy + rulerHalfH
            val pxPerDeg = 5.5.dp.toPx()

            drawLine(
                color = OpticalPaper.copy(alpha = 0.22f),
                start = Offset(rulerX, rulerTop),
                end = Offset(rulerX, rulerBottom),
                strokeWidth = 1.dp.toPx()
            )

            val pitchFloat = orientation.pitchDeg.toFloat()
            val minTick = (pitchFloat - 25f).roundToInt()
            val maxTick = (pitchFloat + 25f).roundToInt()
            for (deg in minTick..maxTick) {
                val y = cy - (deg - pitchFloat) * pxPerDeg
                if (y < rulerTop || y > rulerBottom) continue
                val isMajor = deg % 10 == 0
                val isMid = deg % 5 == 0
                val tickLen = when {
                    deg == 0 -> 14.dp.toPx()
                    isMajor -> 11.dp.toPx()
                    isMid -> 7.dp.toPx()
                    else -> 3.5.dp.toPx()
                }
                val tickColor = when {
                    deg == 0 -> OpticalLime
                    deg in -65..-8 -> OpticalPaper.copy(alpha = if (isMajor) 0.72f else 0.30f)
                    else -> EtchedMuted.copy(alpha = 0.50f)
                }
                drawLine(
                    color = tickColor,
                    start = Offset(rulerX - tickLen, y),
                    end = Offset(rulerX, y),
                    strokeWidth = if (isMajor || deg == 0) 1.5.dp.toPx() else 0.9.dp.toPx()
                )
            }

            val caretPath = Path().apply {
                moveTo(rulerX - 16.dp.toPx(), cy)
                lineTo(rulerX - 22.dp.toPx(), cy - 4.dp.toPx())
                lineTo(rulerX - 22.dp.toPx(), cy + 4.dp.toPx())
                close()
            }
            drawPath(path = caretPath, color = if (isLiveTracking) OpticalLime else SignalOrange)
        }

        // 5. Floating Anchor Tag Pills & Midpoint Dimension Pill on Live Laser Line
        if (laserLineOverlay != null && startPx != null && endPx != null) {
            HudAnchorBadge(
                label = laserLineOverlay.startLabel,
                accent = SignalOrange,
                modifier = Modifier.offset {
                    IntOffset(
                        (startPx.x + 14).roundToInt().coerceIn(12, (widthPx - 70).roundToInt()),
                        (startPx.y - 34).roundToInt().coerceIn(100, (heightPx - 140).roundToInt())
                    )
                }
            )
            if (laserLineOverlay.endAnchor != null && laserLineOverlay.endLabel != null) {
                HudAnchorBadge(
                    label = laserLineOverlay.endLabel,
                    accent = OpticalLime,
                    modifier = Modifier.offset {
                        IntOffset(
                            (endPx.x + 14).roundToInt().coerceIn(12, (widthPx - 70).roundToInt()),
                            (endPx.y - 34).roundToInt().coerceIn(100, (heightPx - 140).roundToInt())
                        )
                    }
                )
            }
            val midLabel = laserLineOverlay.midpointLabel
            val segLen = hypot(endPx.x - startPx.x, endPx.y - startPx.y)
            if (midLabel != null && segLen > 90f && laserLineOverlay.endAnchor != null) {
                val midX = (startPx.x + endPx.x) / 2f
                val midY = (startPx.y + endPx.y) / 2f
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (midX - 42).roundToInt().coerceIn(16, (widthPx - 140).roundToInt()),
                                (midY - 16).roundToInt().coerceIn(120, (heightPx - 200).roundToInt())
                            )
                        }
                        .background(GlassCarbon, RoundedCornerShape(8.dp))
                        .border(1.dp, OpticalLime, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = midLabel,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 13.sp,
                        color = OpticalLime
                    )
                }
            }
        }

        // 6. Floating Live Reticle Callout right beside crosshair!
        if (countdownState is CaptureCountdownState.CountingDown && !countdownState.isSamplingWindow) {
            val secsText = String.format(
                java.util.Locale.US,
                "%.1f",
                (countdownState.remainingMillis / 1000.0).coerceAtLeast(0.1)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = (-72).dp)
                    .background(GlassCarbon, RoundedCornerShape(10.dp))
                    .border(1.dp, SignalOrange, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "${secsText}s",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 20.sp,
                    color = SignalOrange
                )
            }
        } else if (liveHeightTracking != null) {
            val (hVal, hUnit) = RangefinderMath.formatDistance(liveHeightTracking.liveHeightMeters, unitSystem)
            val (dxVal, dxUnit) = RangefinderMath.formatDistance(abs(liveHeightTracking.liveLateralOffsetMeters), unitSystem)
            val errStr = RangefinderMath.formatErrorMargin(liveHeightTracking.heightAccuracy.absoluteErrorMeters, unitSystem)
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(x = 88.dp, y = (-42).dp)
                    .background(GlassCarbon, RoundedCornerShape(10.dp))
                    .border(1.dp, OpticalLime.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.label_live_height),
                    style = TelemetryMicroStyle,
                    color = OpticalLime
                )
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = hVal,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 22.sp,
                        color = OpticalPaper
                    )
                    Text(
                        text = hUnit,
                        style = TelemetryMicroStyle,
                        color = OpticalLime,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
                Text(
                    text = "$errStr · ΔX $dxVal$dxUnit",
                    style = TelemetryMicroStyle,
                    color = TitaniumSlate
                )
            }
        } else if (liveTwoPointPreview != null) {
            val (sVal, sUnit) = RangefinderMath.formatDistance(liveTwoPointPreview.distance3DMeters, unitSystem)
            val errStr = RangefinderMath.formatErrorMargin(liveTwoPointPreview.accuracy.absoluteErrorMeters, unitSystem)
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(x = 88.dp, y = (-42).dp)
                    .background(GlassCarbon, RoundedCornerShape(10.dp))
                    .border(1.dp, OpticalLime.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.label_span_3d),
                    style = TelemetryMicroStyle,
                    color = OpticalLime
                )
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = sVal,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 22.sp,
                        color = OpticalPaper
                    )
                    Text(
                        text = sUnit,
                        style = TelemetryMicroStyle,
                        color = OpticalLime,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
                Text(
                    text = errStr,
                    style = TelemetryMicroStyle,
                    color = TitaniumSlate
                )
            }
        } else if (liveGroundReading != null) {
            val (dVal, dUnit) = RangefinderMath.formatDistance(liveGroundReading.horizontalDistanceMeters, unitSystem)
            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(x = 80.dp, y = (-36).dp)
                    .background(GlassCarbon, RoundedCornerShape(8.dp))
                    .border(0.75.dp, EngravedHairline, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = dVal,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 15.sp,
                    color = OpticalPaper
                )
                Text(
                    text = dUnit,
                    style = TelemetryMicroStyle,
                    color = SignalOrange,
                    modifier = Modifier.padding(bottom = 1.dp)
                )
            }
        }
    }
}

private fun DrawScope.drawHudAnchorPin(
    center: Offset,
    color: Color,
    isOnScreen: Boolean
) {
    val outer = if (isOnScreen) 13.dp.toPx() else 9.dp.toPx()
    drawCircle(color = CarbonVoid.copy(alpha = 0.72f), radius = outer, center = center)
    drawCircle(
        color = color,
        radius = outer,
        center = center,
        style = Stroke(width = if (isOnScreen) 2.dp.toPx() else 1.5.dp.toPx())
    )
    if (isOnScreen) {
        val cross = 6.dp.toPx()
        drawLine(color, Offset(center.x - cross, center.y), Offset(center.x + cross, center.y), 1.3.dp.toPx())
        drawLine(color, Offset(center.x, center.y - cross), Offset(center.x, center.y + cross), 1.3.dp.toPx())
    }
    drawCircle(color = OpticalPaper, radius = 2.4.dp.toPx(), center = center)
}

@Composable
private fun HudAnchorBadge(label: String, accent: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(20.dp)
            .background(CarbonVoid.copy(alpha = 0.85f), CircleShape)
            .border(1.2.dp, accent, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, style = TelemetryMicroStyle, color = accent)
    }
}
