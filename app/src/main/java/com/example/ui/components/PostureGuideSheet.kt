package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.PostureMode
import com.example.domain.RangefinderMath
import com.example.domain.UnitSystem
import com.example.domain.UserPreferences
import com.example.ui.theme.AnodizedSurface
import com.example.ui.theme.CarbonVoid
import com.example.ui.theme.EngravedHairline
import com.example.ui.theme.EtchedMuted
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MilledControl
import com.example.ui.theme.OpticalLime
import com.example.ui.theme.OpticalPaper
import com.example.ui.theme.SignalOrange
import com.example.ui.theme.TelemetryMicroStyle
import com.example.ui.theme.TitaniumSlate
import kotlin.math.roundToInt

/**
 * Interactive Posture Guidance Sheet with custom industrial blueprint silhouette diagrams
 * showing exact holding posture and lens-to-ground geometry for Chest Stand, Eye Stand,
 * Seated, and Tripod/Custom modes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostureGuideSheet(
    preferences: UserPreferences,
    onSelectPosture: (PostureMode) -> Unit,
    onUpdateUserHeightCm: (Int) -> Unit,
    onUpdateCustomLensHeight: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AnodizedSurface,
        contentColor = OpticalPaper
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.action_posture_guide),
                fontSize = 20.sp,
                color = OpticalPaper
            )

            PostureSelectorContent(
                preferences = preferences,
                onSelectPosture = onSelectPosture,
                onUpdateUserHeightCm = onUpdateUserHeightCm,
                onUpdateCustomLensHeight = onUpdateCustomLensHeight
            )

            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SignalOrange,
                    contentColor = OpticalPaper
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("posture_guide_confirm_button")
            ) {
                Text(stringResource(R.string.action_got_it), fontSize = 15.sp)
            }
        }
    }
}

@Composable
fun PostureSelectorContent(
    preferences: UserPreferences,
    onSelectPosture: (PostureMode) -> Unit,
    onUpdateUserHeightCm: (Int) -> Unit,
    onUpdateCustomLensHeight: (Double) -> Unit
) {
    val (effStr, effUnit) = RangefinderMath.formatDistance(
        preferences.effectiveLensHeightMeters,
        preferences.unitSystem
    )

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 1. Industrial Blueprint Visual Diagram Card for the Selected Posture
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CarbonVoid, RoundedCornerShape(16.dp))
                .border(0.75.dp, EngravedHairline, RoundedCornerShape(16.dp))
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PostureBlueprintCanvas(
                postureMode = preferences.postureMode,
                modifier = Modifier.size(width = 104.dp, height = 118.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = postureLabel(preferences.postureMode),
                        fontSize = 16.sp,
                        color = OpticalPaper
                    )
                    Text(
                        text = "$effStr $effUnit",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 14.sp,
                        color = OpticalLime
                    )
                }
                Text(
                    text = postureDescription(preferences.postureMode),
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = TitaniumSlate
                )
            }
        }

        // 2. Four Posture Mode Cards (2x2 Grid)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PostureOptionTile(
                    mode = PostureMode.STANDING_CHEST,
                    selected = preferences.postureMode == PostureMode.STANDING_CHEST,
                    ratioBadge = "×0.80",
                    onClick = { onSelectPosture(PostureMode.STANDING_CHEST) },
                    modifier = Modifier.weight(1f)
                )
                PostureOptionTile(
                    mode = PostureMode.STANDING_EYE,
                    selected = preferences.postureMode == PostureMode.STANDING_EYE,
                    ratioBadge = "×0.92",
                    onClick = { onSelectPosture(PostureMode.STANDING_EYE) },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PostureOptionTile(
                    mode = PostureMode.SEATED,
                    selected = preferences.postureMode == PostureMode.SEATED,
                    ratioBadge = "×0.62",
                    onClick = { onSelectPosture(PostureMode.SEATED) },
                    modifier = Modifier.weight(1f)
                )
                PostureOptionTile(
                    mode = PostureMode.CUSTOM_TRIPOD,
                    selected = preferences.postureMode == PostureMode.CUSTOM_TRIPOD,
                    ratioBadge = "EXACT",
                    onClick = { onSelectPosture(PostureMode.CUSTOM_TRIPOD) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 3. Height Input: Standing Height (for auto-ratio postures) OR Direct Measured Lens Height
        if (preferences.postureMode != PostureMode.CUSTOM_TRIPOD) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MilledControl, RoundedCornerShape(14.dp))
                    .border(0.75.dp, EngravedHairline, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.calib_user_height_label),
                        fontSize = 13.sp,
                        color = TitaniumSlate
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { onUpdateUserHeightCm(preferences.userHeightCm - 1) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = null, tint = OpticalPaper)
                        }
                        Text(
                            text = "${preferences.userHeightCm} cm",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 16.sp,
                            color = OpticalPaper,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                        IconButton(
                            onClick = { onUpdateUserHeightCm(preferences.userHeightCm + 1) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = OpticalPaper)
                        }
                    }
                }
                Slider(
                    value = preferences.userHeightCm.toFloat(),
                    onValueChange = { onUpdateUserHeightCm(it.roundToInt()) },
                    valueRange = 130f..210f,
                    colors = SliderDefaults.colors(
                        thumbColor = SignalOrange,
                        activeTrackColor = SignalOrange,
                        inactiveTrackColor = EngravedHairline
                    )
                )
                Text(
                    text = stringResource(
                        R.string.calib_formula_preview,
                        preferences.userHeightCm,
                        preferences.postureMode.heightRatio,
                        "$effStr $effUnit"
                    ),
                    style = TelemetryMicroStyle,
                    color = OpticalLime
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MilledControl, RoundedCornerShape(14.dp))
                    .border(0.75.dp, EngravedHairline, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.calib_custom_height_label),
                        fontSize = 12.sp,
                        color = TitaniumSlate,
                        modifier = Modifier.weight(1f)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { onUpdateCustomLensHeight((preferences.customLensHeightMeters - 0.01).coerceAtLeast(0.15)) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = null, tint = OpticalPaper)
                        }
                        Text(
                            text = "$effStr $effUnit",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 16.sp,
                            color = OpticalLime,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                        IconButton(
                            onClick = { onUpdateCustomLensHeight((preferences.customLensHeightMeters + 0.01).coerceAtMost(4.5)) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = OpticalPaper)
                        }
                    }
                }
                Slider(
                    value = preferences.customLensHeightMeters.toFloat().coerceIn(0.2f, 2.5f),
                    onValueChange = {
                        val rounded = (it * 100f).roundToInt() / 100.0
                        onUpdateCustomLensHeight(rounded)
                    },
                    valueRange = 0.2f..2.5f,
                    colors = SliderDefaults.colors(
                        thumbColor = OpticalLime,
                        activeTrackColor = OpticalLime,
                        inactiveTrackColor = EngravedHairline
                    )
                )
            }
        }
    }
}

@Composable
private fun PostureOptionTile(
    mode: PostureMode,
    selected: Boolean,
    ratioBadge: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .testTag("posture_tile_${mode.name.lowercase()}")
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) SignalOrange.copy(alpha = 0.16f) else MilledControl)
            .border(
                width = if (selected) 1.2.dp else 0.75.dp,
                color = if (selected) SignalOrange else EngravedHairline,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = postureLabel(mode),
            fontSize = 13.sp,
            color = if (selected) OpticalPaper else TitaniumSlate
        )
        Text(
            text = ratioBadge,
            style = TelemetryMicroStyle,
            color = if (selected) SignalOrange else EtchedMuted
        )
    }
}

/**
 * Custom Swiss technical blueprint vector drawing illustrating exact body/tripod geometry
 * and ground-to-lens vertical height H_lens.
 */
@Composable
fun PostureBlueprintCanvas(
    postureMode: PostureMode,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val groundY = h - 10.dp.toPx()
        val figX = w * 0.34f
        val stroke = 2.dp.toPx()

        // Ground baseline
        drawLine(
            color = EngravedHairline,
            start = Offset(4.dp.toPx(), groundY),
            end = Offset(w - 4.dp.toPx(), groundY),
            strokeWidth = 1.4.dp.toPx()
        )

        val phonePos: Offset
        when (postureMode) {
            PostureMode.STANDING_CHEST -> {
                val headCenter = Offset(figX, h * 0.18f)
                drawCircle(OpticalPaper, radius = 8.dp.toPx(), center = headCenter, style = Stroke(stroke))
                // Torso & straight legs
                drawLine(OpticalPaper, Offset(figX, h * 0.26f), Offset(figX, h * 0.58f), stroke, StrokeCap.Round)
                drawLine(OpticalPaper, Offset(figX, h * 0.58f), Offset(figX - 6.dp.toPx(), groundY), stroke, StrokeCap.Round)
                drawLine(OpticalPaper, Offset(figX, h * 0.58f), Offset(figX + 6.dp.toPx(), groundY), stroke, StrokeCap.Round)
                // Elbow braced at ribs -> phone at chest
                val elbow = Offset(figX + 6.dp.toPx(), h * 0.44f)
                phonePos = Offset(figX + 22.dp.toPx(), h * 0.36f)
                drawLine(OpticalPaper, Offset(figX, h * 0.31f), elbow, stroke, StrokeCap.Round)
                drawLine(OpticalPaper, elbow, phonePos, stroke, StrokeCap.Round)
            }
            PostureMode.STANDING_EYE -> {
                val headCenter = Offset(figX, h * 0.18f)
                drawCircle(OpticalPaper, radius = 8.dp.toPx(), center = headCenter, style = Stroke(stroke))
                drawLine(OpticalPaper, Offset(figX, h * 0.26f), Offset(figX, h * 0.58f), stroke, StrokeCap.Round)
                drawLine(OpticalPaper, Offset(figX, h * 0.58f), Offset(figX - 6.dp.toPx(), groundY), stroke, StrokeCap.Round)
                drawLine(OpticalPaper, Offset(figX, h * 0.58f), Offset(figX + 6.dp.toPx(), groundY), stroke, StrokeCap.Round)
                // Arm raised to eye level
                val elbow = Offset(figX + 12.dp.toPx(), h * 0.34f)
                phonePos = Offset(figX + 20.dp.toPx(), h * 0.18f)
                drawLine(OpticalPaper, Offset(figX, h * 0.30f), elbow, stroke, StrokeCap.Round)
                drawLine(OpticalPaper, elbow, phonePos, stroke, StrokeCap.Round)
            }
            PostureMode.SEATED -> {
                // Chair blueprint
                val seatY = h * 0.64f
                drawLine(EtchedMuted, Offset(figX - 12.dp.toPx(), h * 0.40f), Offset(figX - 12.dp.toPx(), groundY), 1.4.dp.toPx())
                drawLine(EtchedMuted, Offset(figX - 12.dp.toPx(), seatY), Offset(figX + 12.dp.toPx(), seatY), 1.4.dp.toPx())
                drawLine(EtchedMuted, Offset(figX + 10.dp.toPx(), seatY), Offset(figX + 10.dp.toPx(), groundY), 1.4.dp.toPx())
                // Seated person
                drawCircle(OpticalPaper, radius = 7.5.dp.toPx(), center = Offset(figX, h * 0.34f), style = Stroke(stroke))
                drawLine(OpticalPaper, Offset(figX, h * 0.42f), Offset(figX, seatY), stroke, StrokeCap.Round)
                drawLine(OpticalPaper, Offset(figX, seatY), Offset(figX + 14.dp.toPx(), seatY), stroke, StrokeCap.Round)
                drawLine(OpticalPaper, Offset(figX + 14.dp.toPx(), seatY), Offset(figX + 14.dp.toPx(), groundY), stroke, StrokeCap.Round)
                phonePos = Offset(figX + 20.dp.toPx(), h * 0.48f)
                drawLine(OpticalPaper, Offset(figX, h * 0.47f), phonePos, stroke, StrokeCap.Round)
            }
            PostureMode.CUSTOM_TRIPOD -> {
                // Tripod silhouette
                val headY = h * 0.40f
                phonePos = Offset(figX + 8.dp.toPx(), headY - 6.dp.toPx())
                drawLine(OpticalPaper, Offset(figX + 8.dp.toPx(), headY), Offset(figX - 12.dp.toPx(), groundY), stroke, StrokeCap.Round)
                drawLine(OpticalPaper, Offset(figX + 8.dp.toPx(), headY), Offset(figX + 8.dp.toPx(), groundY), 1.4.dp.toPx(), StrokeCap.Round)
                drawLine(OpticalPaper, Offset(figX + 8.dp.toPx(), headY), Offset(figX + 26.dp.toPx(), groundY), stroke, StrokeCap.Round)
            }
        }

        // Phone rectangle at phonePos (Signal Orange)
        drawRoundRect(
            color = SignalOrange,
            topLeft = Offset(phonePos.x - 3.dp.toPx(), phonePos.y - 7.dp.toPx()),
            size = Size(6.dp.toPx(), 14.dp.toPx()),
            cornerRadius = CornerRadius(2.dp.toPx())
        )

        // Vertical Lens Height dimension line H (Optical Lime dashed)
        val dimX = w * 0.80f
        drawLine(
            color = OpticalLime,
            start = Offset(dimX, phonePos.y),
            end = Offset(dimX, groundY),
            strokeWidth = 1.6.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f))
        )
        // Top & bottom dimension ticks
        drawLine(OpticalLime, Offset(dimX - 5.dp.toPx(), phonePos.y), Offset(dimX + 5.dp.toPx(), phonePos.y), 1.5.dp.toPx())
        drawLine(OpticalLime, Offset(dimX - 5.dp.toPx(), groundY), Offset(dimX + 5.dp.toPx(), groundY), 1.5.dp.toPx())

        // Sightline ray from lens toward ground target
        drawLine(
            color = SignalOrange.copy(alpha = 0.6f),
            start = Offset(phonePos.x + 3.dp.toPx(), phonePos.y),
            end = Offset(w - 6.dp.toPx(), groundY),
            strokeWidth = 1.2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f))
        )
    }
}

@Composable
fun postureLabel(mode: PostureMode): String = when (mode) {
    PostureMode.STANDING_CHEST -> stringResource(R.string.posture_chest)
    PostureMode.STANDING_EYE -> stringResource(R.string.posture_eye)
    PostureMode.SEATED -> stringResource(R.string.posture_seated)
    PostureMode.CUSTOM_TRIPOD -> stringResource(R.string.posture_tripod)
}

@Composable
fun postureDescription(mode: PostureMode): String = when (mode) {
    PostureMode.STANDING_CHEST -> stringResource(R.string.posture_chest_desc)
    PostureMode.STANDING_EYE -> stringResource(R.string.posture_eye_desc)
    PostureMode.SEATED -> stringResource(R.string.posture_seated_desc)
    PostureMode.CUSTOM_TRIPOD -> stringResource(R.string.posture_tripod_desc)
}
