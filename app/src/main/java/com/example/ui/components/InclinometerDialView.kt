package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ExposureZero
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import com.example.R
import com.example.domain.OrientationSample
import com.example.domain.RangefinderMath
import com.example.ui.theme.AnodizedSurface
import com.example.ui.theme.CarbonVoid
import com.example.ui.theme.EngravedHairline
import com.example.ui.theme.EtchedMuted
import com.example.ui.theme.GlassCarbon
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OpticalLime
import com.example.ui.theme.OpticalPaper
import com.example.ui.theme.SignalOrange
import com.example.ui.theme.TelemetryMicroStyle
import com.example.ui.theme.TitaniumSlate
import com.example.viewmodel.InclinometerUiState
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Swiss / Braun inspired precision dual-axis inclinometer and optical protractor.
 * Snaps to Optical Lime highlight within ±0.6° of 0°, 45°, or 90°.
 */
@Composable
fun InclinometerDialView(
    orientation: OrientationSample,
    state: InclinometerUiState,
    onToggleZero: () -> Unit,
    onToggleFreeze: () -> Unit,
    onSaveClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activePitch = if (state.isFrozen) state.frozenPitchDeg else orientation.pitchDeg
    val displayPitch = state.zeroPitchReferenceDeg?.let { activePitch - it } ?: activePitch
    val activeRoll = if (state.isFrozen) state.frozenRollDeg else orientation.rollDeg
    val activeAzimuth = if (state.isFrozen) state.frozenAzimuthDeg else orientation.azimuthDeg
    val slopePct = RangefinderMath.pitchToSlopePercent(displayPitch)

    val absP = abs(displayPitch)
    val isSnapped = absP <= 0.6 || abs(absP - 45.0) <= 0.6 || abs(absP - 90.0) <= 0.6
    val accentColor by animateColorAsState(
        targetValue = if (isSnapped) OpticalLime else SignalOrange,
        label = "inclinometerAccent"
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        // Circular Swiss Protractor Dial
        Canvas(
            modifier = Modifier
                .size(276.dp)
        ) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val outerR = size.minDimension / 2f - 6.dp.toPx()
            val innerR = outerR - 18.dp.toPx()

            // Dark translucent instrument bezel
            drawCircle(color = GlassCarbon, radius = outerR, center = Offset(cx, cy))
            drawCircle(
                color = if (isSnapped) OpticalLime else EngravedHairline,
                radius = outerR,
                center = Offset(cx, cy),
                style = Stroke(width = if (isSnapped) 2.dp.toPx() else 1.2.dp.toPx())
            )

            // 360 degree engraved precision ticks (every 2° minor, 10° mid, 45° major)
            for (deg in 0 until 360 step 2) {
                val rad = Math.toRadians(deg.toDouble())
                val isCardinal = deg % 45 == 0
                val isMajor = deg % 15 == 0
                val len = when {
                    isCardinal -> 14.dp.toPx()
                    isMajor -> 9.dp.toPx()
                    else -> 4.dp.toPx()
                }
                val start = Offset(
                    cx + (outerR - len) * cos(rad).toFloat(),
                    cy + (outerR - len) * sin(rad).toFloat()
                )
                val end = Offset(
                    cx + (outerR - 2.dp.toPx()) * cos(rad).toFloat(),
                    cy + (outerR - 2.dp.toPx()) * sin(rad).toFloat()
                )
                val color = when {
                    isCardinal -> OpticalLime.copy(alpha = 0.85f)
                    isMajor -> OpticalPaper.copy(alpha = 0.55f)
                    else -> EtchedMuted.copy(alpha = 0.40f)
                }
                drawLine(
                    color = color,
                    start = start,
                    end = end,
                    strokeWidth = if (isCardinal) 1.8.dp.toPx() else 1.dp.toPx()
                )
            }

            // Rotating artificial horizon / pitch bar
            rotate(degrees = (-displayPitch).toFloat().coerceIn(-89f, 89f), pivot = Offset(cx, cy)) {
                drawLine(
                    color = accentColor,
                    start = Offset(cx - innerR + 12.dp.toPx(), cy),
                    end = Offset(cx - 48.dp.toPx(), cy),
                    strokeWidth = 2.4.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = accentColor,
                    start = Offset(cx + 48.dp.toPx(), cy),
                    end = Offset(cx + innerR - 12.dp.toPx(), cy),
                    strokeWidth = 2.4.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Dual-axis precision bubble dot driven by Roll (x) and Pitch (y)
            val maxTravel = innerR * 0.65f
            val bx = cx + ((activeRoll / 45.0).coerceIn(-1.0, 1.0) * maxTravel).toFloat()
            val by = cy + ((displayPitch / 45.0).coerceIn(-1.0, 1.0) * maxTravel).toFloat()
            drawCircle(
                color = accentColor.copy(alpha = 0.22f),
                radius = 14.dp.toPx(),
                center = Offset(bx, by)
            )
            drawCircle(
                color = accentColor,
                radius = 5.dp.toPx(),
                center = Offset(bx, by)
            )

            // Center reference cross ring
            drawCircle(
                color = OpticalPaper.copy(alpha = 0.25f),
                radius = 44.dp.toPx(),
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx())
            )
        }

        // Center oversized digital pitch readout
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (state.zeroPitchReferenceDeg != null) "Δ ${stringResource(R.string.label_pitch)}"
                else stringResource(R.string.label_pitch),
                style = TelemetryMicroStyle,
                color = accentColor
            )
            Text(
                text = String.format(java.util.Locale.US, "%+.1f°", displayPitch),
                fontFamily = JetBrainsMonoFamily,
                fontSize = 36.sp,
                color = OpticalPaper
            )
            Text(
                text = "${stringResource(R.string.label_slope)} ${String.format(java.util.Locale.US, "%.1f%%", slopePct)}",
                style = TelemetryMicroStyle,
                color = TitaniumSlate
            )
        }

        // Secondary telemetry + quick action pills floating below dial
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(top = 340.dp, start = 20.dp, end = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .background(GlassCarbon, RoundedCornerShape(12.dp))
                    .border(0.75.dp, EngravedHairline, RoundedCornerShape(12.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                MetricMiniColumn(
                    label = stringResource(R.string.label_roll),
                    value = String.format(java.util.Locale.US, "%+.1f°", activeRoll)
                )
                MetricMiniColumn(
                    label = stringResource(R.string.label_azimuth),
                    value = String.format(java.util.Locale.US, "%.0f°", activeAzimuth)
                )
                MetricMiniColumn(
                    label = stringResource(R.string.label_slope),
                    value = String.format(java.util.Locale.US, "%.1f%%", slopePct)
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                InstrumentPillAction(
                    label = if (state.zeroPitchReferenceDeg != null) stringResource(R.string.action_clear_zero)
                    else stringResource(R.string.action_zero_angle),
                    icon = Icons.Default.ExposureZero,
                    highlighted = state.zeroPitchReferenceDeg != null,
                    onClick = onToggleZero,
                    tag = "inclinometer_zero_button"
                )
                InstrumentPillAction(
                    label = if (state.isFrozen) stringResource(R.string.action_unfreeze_reading)
                    else stringResource(R.string.action_freeze_reading),
                    icon = if (state.isFrozen) Icons.Default.PlayArrow else Icons.Default.Pause,
                    highlighted = state.isFrozen,
                    onClick = onToggleFreeze,
                    tag = "inclinometer_freeze_button"
                )
                InstrumentPillAction(
                    label = stringResource(R.string.action_save),
                    icon = Icons.Default.BookmarkAdd,
                    highlighted = false,
                    onClick = onSaveClick,
                    tag = "inclinometer_save_button"
                )
            }
        }
    }
}

@Composable
private fun MetricMiniColumn(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, style = TelemetryMicroStyle, color = TitaniumSlate)
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 15.sp,
            color = OpticalPaper
        )
    }
}

@Composable
private fun InstrumentPillAction(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    highlighted: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .testTag(tag)
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlighted) OpticalLime else AnodizedSurface.copy(alpha = 0.9f))
            .border(0.75.dp, if (highlighted) OpticalLime else EngravedHairline, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (highlighted) CarbonVoid else OpticalPaper,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            fontSize = 12.sp,
            color = if (highlighted) CarbonVoid else OpticalPaper
        )
    }
}
