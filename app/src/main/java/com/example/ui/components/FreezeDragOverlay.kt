package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.ConfidenceLevel
import com.example.domain.RangefinderMath
import com.example.domain.UnitSystem
import com.example.ui.theme.AnodizedSurface
import com.example.ui.theme.CarbonVoid
import com.example.ui.theme.EngravedHairline
import com.example.ui.theme.GlassCarbon
import com.example.ui.theme.InstrumentAmber
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MilledControl
import com.example.ui.theme.OpticalLime
import com.example.ui.theme.OpticalPaper
import com.example.ui.theme.PrecisionCrimson
import com.example.ui.theme.SignalOrange
import com.example.ui.theme.TelemetryHeroStyle
import com.example.ui.theme.TelemetryMicroStyle
import com.example.ui.theme.TitaniumSlate
import com.example.viewmodel.FreezeSessionState
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Single-Shot Freeze & Drag 3D Pinhole Projection Overlay:
 * - Freezes a stabilized frame + Camera2 physical FOV intrinsics + 3x3 rotation matrix.
 * - Lets user comfortably drag Point A (base) and Point B (top / 2nd point) with a 2.5x
 *   anti-occlusion optical magnifier loupe floating above the fingertip.
 * - Eliminates all arm movement and gyroscope yaw drift between two aim points!
 */
@Composable
fun FreezeDragOverlay(
    session: FreezeSessionState,
    unitSystem: UnitSystem,
    onPointsChanged: (Pair<Float, Float>, Pair<Float, Float>) -> Unit,
    onToggleGroundMode: (Boolean) -> Unit,
    onRetake: () -> Unit,
    onSaveClick: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    val imageBitmap = remember(session.bitmap) { session.bitmap?.asImageBitmap() }
    var draggingAnchor by remember { mutableStateOf<Int?>(null) } // 0 = A, 1 = B

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CarbonVoid)
    ) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val heightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        // 1. Frozen Image or Matching Frozen 3D Sensor Grid
        if (imageBitmap != null) {
            Image(
                bitmap = imageBitmap,
                contentDescription = stringResource(R.string.freeze_title),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            SensorRadarBackdrop(
                pitchDeg = session.frozenSample.pitchDeg,
                rollDeg = session.frozenSample.rollDeg,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 2. Interactive Drag & 3D Vector Projection Canvas
        val ax = session.pointA.first * widthPx
        val ay = session.pointA.second * heightPx
        val bx = session.pointB.first * widthPx
        val by = session.pointB.second * heightPx

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(session.pointA, session.pointB, widthPx, heightPx) {
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            val dA = hypot(startOffset.x - ax, startOffset.y - ay)
                            val dB = hypot(startOffset.x - bx, startOffset.y - by)
                            draggingAnchor = if (dA <= dB) 0 else 1
                        },
                        onDragEnd = { draggingAnchor = null },
                        onDragCancel = { draggingAnchor = null },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val du = dragAmount.x / widthPx
                            val dv = dragAmount.y / heightPx
                            when (draggingAnchor) {
                                0 -> onPointsChanged(
                                    (session.pointA.first + du) to (session.pointA.second + dv),
                                    session.pointB
                                )
                                1 -> onPointsChanged(
                                    session.pointA,
                                    (session.pointB.first + du) to (session.pointB.second + dv)
                                )
                            }
                        }
                    )
                }
        ) {
            val ptA = Offset(ax, ay)
            val ptB = Offset(bx, by)

            // Right-angle projection helper lines for vertical height mode
            if (!session.isGroundSpanMode) {
                val corner = Offset(ax, by)
                drawLine(
                    color = OpticalPaper.copy(alpha = 0.42f),
                    start = ptA,
                    end = corner,
                    strokeWidth = 1.4.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                )
                drawLine(
                    color = OpticalPaper.copy(alpha = 0.42f),
                    start = corner,
                    end = ptB,
                    strokeWidth = 1.4.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                )
            }

            // Primary laser 3D span line A -> B
            drawLine(
                color = OpticalLime,
                start = ptA,
                end = ptB,
                strokeWidth = 2.4.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Anchor A (Base — Signal Orange)
            drawAnchorHandle(center = ptA, color = SignalOrange, isDragging = draggingAnchor == 0)
            // Anchor B (Top / End — Optical Lime)
            drawAnchorHandle(center = ptB, color = OpticalLime, isDragging = draggingAnchor == 1)

            // 2.5x Anti-Occlusion Optical Magnifier Loupe floating cleanly above the dragged point!
            val activeIdx = draggingAnchor
            if (activeIdx != null) {
                val activeNorm = if (activeIdx == 0) session.pointA else session.pointB
                val activeColor = if (activeIdx == 0) SignalOrange else OpticalLime
                val activePx = Offset(activeNorm.first * widthPx, activeNorm.second * heightPx)
                val loupeRadius = 48.dp.toPx()
                val loupeCenter = Offset(
                    x = activePx.x.coerceIn(loupeRadius + 16f, widthPx - loupeRadius - 16f),
                    y = (activePx.y - loupeRadius * 2.15f).coerceAtLeast(130.dp.toPx())
                )

                // Dark circular housing
                drawCircle(color = CarbonVoid, radius = loupeRadius + 3.dp.toPx(), center = loupeCenter)

                if (imageBitmap != null) {
                    // Crop zoomed region centered on activeNorm
                    val zoomFactor = 2.5f
                    val srcW = (imageBitmap.width / (widthPx / (loupeRadius * 2f)) / zoomFactor).roundToInt().coerceAtLeast(24)
                    val srcH = (imageBitmap.height / (heightPx / (loupeRadius * 2f)) / zoomFactor).roundToInt().coerceAtLeast(24)
                    val srcX = (activeNorm.first * imageBitmap.width - srcW / 2f).roundToInt()
                        .coerceIn(0, (imageBitmap.width - srcW).coerceAtLeast(0))
                    val srcY = (activeNorm.second * imageBitmap.height - srcH / 2f).roundToInt()
                        .coerceIn(0, (imageBitmap.height - srcH).coerceAtLeast(0))
                    drawImage(
                        image = imageBitmap,
                        srcOffset = IntOffset(srcX, srcY),
                        srcSize = IntSize(srcW.coerceAtMost(imageBitmap.width - srcX), srcH.coerceAtMost(imageBitmap.height - srcY)),
                        dstOffset = IntOffset((loupeCenter.x - loupeRadius).roundToInt(), (loupeCenter.y - loupeRadius).roundToInt()),
                        dstSize = IntSize((loupeRadius * 2f).roundToInt(), (loupeRadius * 2f).roundToInt())
                    )
                }

                // Precision crosshair inside loupe
                drawLine(OpticalPaper.copy(alpha = 0.85f), Offset(loupeCenter.x - 18.dp.toPx(), loupeCenter.y), Offset(loupeCenter.x + 18.dp.toPx(), loupeCenter.y), 1.2.dp.toPx())
                drawLine(OpticalPaper.copy(alpha = 0.85f), Offset(loupeCenter.x, loupeCenter.y - 18.dp.toPx()), Offset(loupeCenter.x, loupeCenter.y + 18.dp.toPx()), 1.2.dp.toPx())
                drawCircle(color = activeColor, radius = 3.dp.toPx(), center = loupeCenter)
                drawCircle(
                    color = activeColor,
                    radius = loupeRadius,
                    center = loupeCenter,
                    style = Stroke(width = 2.2.dp.toPx())
                )
            }
        }

        // Point A / B tiny floating labels next to anchors
        AnchorTagPill(
            label = "A",
            accent = SignalOrange,
            modifier = Modifier
                .offset { IntOffset((ax + 26).roundToInt(), (ay - 36).roundToInt()) }
        )
        AnchorTagPill(
            label = "B",
            accent = OpticalLime,
            modifier = Modifier
                .offset { IntOffset((bx + 26).roundToInt(), (by - 36).roundToInt()) }
        )

        // 3. Top Translucent Header Bar (Safe Area)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .background(GlassCarbon, RoundedCornerShape(14.dp))
                        .border(0.75.dp, EngravedHairline, RoundedCornerShape(14.dp))
                        .padding(end = 12.dp)
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("freeze_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = OpticalPaper
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.freeze_title),
                            fontSize = 14.sp,
                            color = OpticalPaper
                        )
                        val intr = session.intrinsics
                        val sub = if (intr.isHardwareCalibrated && intr.focalLengthMm != null) {
                            stringResource(R.string.freeze_subtitle_hw, intr.focalLengthMm, intr.verticalFovDeg)
                        } else {
                            stringResource(R.string.freeze_subtitle_std, intr.verticalFovDeg)
                        }
                        Text(text = sub, style = TelemetryMicroStyle, color = OpticalLime)
                    }
                }

                // Mode Switch: Height vs Ground Span
                Row(
                    modifier = Modifier
                        .background(GlassCarbon, RoundedCornerShape(12.dp))
                        .border(0.75.dp, EngravedHairline, RoundedCornerShape(12.dp))
                        .padding(3.dp)
                ) {
                    FreezeModeChip(
                        label = stringResource(R.string.freeze_mode_height),
                        selected = !session.isGroundSpanMode,
                        onClick = { onToggleGroundMode(false) }
                    )
                    FreezeModeChip(
                        label = stringResource(R.string.freeze_mode_ground),
                        selected = session.isGroundSpanMode,
                        onClick = { onToggleGroundMode(true) }
                    )
                }
            }

            // Hint banner
            val hintText = when {
                session.result == null -> stringResource(R.string.freeze_invalid_ray)
                session.isGroundSpanMode -> stringResource(R.string.freeze_hint_ground)
                else -> stringResource(R.string.freeze_hint_height)
            }
            Box(
                modifier = Modifier
                    .background(GlassCarbon, RoundedCornerShape(10.dp))
                    .border(
                        0.75.dp,
                        if (session.result == null) PrecisionCrimson else EngravedHairline,
                        RoundedCornerShape(10.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = hintText,
                    fontSize = 12.sp,
                    color = if (session.result == null) PrecisionCrimson else TitaniumSlate
                )
            }
        }

        // 4. Bottom Floating Precision Result Deck
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .background(AnodizedSurface.copy(alpha = 0.94f), RoundedCornerShape(20.dp))
                .border(0.75.dp, EngravedHairline, RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val res = session.result
            if (res != null) {
                val primaryVal = if (res.isGroundSpanMode) res.span3DMeters else res.objectHeightMeters
                val (pStr, pUnit) = RangefinderMath.formatDistance(primaryVal, unitSystem)
                val (dStr, dUnit) = RangefinderMath.formatDistance(res.horizontalDistanceMeters, unitSystem)
                val (wStr, wUnit) = RangefinderMath.formatDistance(res.lateralWidthMeters, unitSystem)
                val errStr = RangefinderMath.formatErrorMargin(res.accuracy.absoluteErrorMeters, unitSystem)
                val confColor = when (res.accuracy.confidenceLevel) {
                    ConfidenceLevel.HIGH -> OpticalLime
                    ConfidenceLevel.ACCEPTABLE -> InstrumentAmber
                    ConfidenceLevel.LOW_CAUTION -> PrecisionCrimson
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text(
                            text = if (res.isGroundSpanMode) stringResource(R.string.label_span_3d)
                            else stringResource(R.string.label_height),
                            style = TelemetryMicroStyle,
                            color = OpticalLime
                        )
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(text = pStr, style = TelemetryHeroStyle, color = OpticalPaper)
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = pUnit,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 16.sp,
                                color = OpticalLime,
                                modifier = Modifier.padding(bottom = 5.dp)
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "$errStr · ${String.format(java.util.Locale.US, "%.1f%%", res.accuracy.relativeErrorPercent)}",
                            style = TelemetryMicroStyle,
                            color = confColor
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${stringResource(R.string.label_horiz_dist)} $dStr$dUnit  |  ${stringResource(R.string.label_lateral)} $wStr$wUnit",
                            style = TelemetryMicroStyle,
                            color = TitaniumSlate
                        )
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.freeze_invalid_ray),
                    fontSize = 14.sp,
                    color = PrecisionCrimson
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onRetake,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("freeze_retake_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.freeze_retake))
                }
                Button(
                    onClick = onSaveClick,
                    enabled = res != null,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SignalOrange,
                        contentColor = OpticalPaper
                    ),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                        .testTag("freeze_save_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawAnchorHandle(
    center: Offset,
    color: Color,
    isDragging: Boolean
) {
    val outer = if (isDragging) 24.dp.toPx() else 18.dp.toPx()
    drawCircle(color = CarbonVoid.copy(alpha = 0.65f), radius = outer, center = center)
    drawCircle(
        color = color,
        radius = outer,
        center = center,
        style = Stroke(width = if (isDragging) 2.5.dp.toPx() else 1.8.dp.toPx())
    )
    drawLine(color, Offset(center.x - 9.dp.toPx(), center.y), Offset(center.x + 9.dp.toPx(), center.y), 1.4.dp.toPx())
    drawLine(color, Offset(center.x, center.y - 9.dp.toPx()), Offset(center.x, center.y + 9.dp.toPx()), 1.4.dp.toPx())
    drawCircle(color = OpticalPaper, radius = 2.6.dp.toPx(), center = center)
}

@Composable
private fun AnchorTagPill(label: String, accent: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(22.dp)
            .background(CarbonVoid.copy(alpha = 0.85f), CircleShape)
            .border(1.2.dp, accent, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, style = TelemetryMicroStyle, color = accent)
    }
}

@Composable
private fun FreezeModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) SignalOrange else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = if (selected) OpticalPaper else TitaniumSlate
        )
    }
}
