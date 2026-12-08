package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.AppLanguage
import com.example.domain.OrientationSample
import com.example.domain.PostureMode
import com.example.domain.ShutterTriggerMode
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
import com.example.viewmodel.CalibrationBusyState

/**
 * 4-Tab Optical Calibration & Preferences Modal Bottom Sheet:
 * 1. Posture & Lens Height (with interactive blueprint diagram)
 * 2. Zero-Level Pitch Calibration (1.5s hands-off anti-shake delay)
 * 3. Known-Distance Effective Lens Height Solver (1.5s hands-off delay)
 * 4. Units, Anti-Shake Shutter Mode & 5-Language Instant Switcher
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CalibrationSheet(
    preferences: UserPreferences,
    orientation: OrientationSample,
    calibrationBusy: CalibrationBusyState?,
    initialTab: Int = 0,
    onSelectPosture: (PostureMode) -> Unit,
    onUpdateUserHeightCm: (Int) -> Unit,
    onUpdateCustomLensHeight: (Double) -> Unit,
    onRunZeroCalibration: () -> Unit,
    onRunKnownDistanceCalibration: (Double) -> Unit,
    onResetCalibration: () -> Unit,
    onUpdateUnitSystem: (UnitSystem) -> Unit,
    onUpdateShutterMode: (ShutterTriggerMode) -> Unit,
    onUpdateLanguage: (AppLanguage) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var knownDistInput by remember { mutableStateOf("2.00") }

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
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.calib_title),
                    fontSize = 20.sp,
                    color = OpticalPaper
                )
                val isCalib = preferences.isZeroCalibrated || preferences.isHeightCalibrated
                Box(
                    modifier = Modifier
                        .background(
                            if (isCalib) OpticalLime.copy(alpha = 0.16f) else MilledControl,
                            RoundedCornerShape(8.dp)
                        )
                        .border(
                            0.75.dp,
                            if (isCalib) OpticalLime else EngravedHairline,
                            RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = stringResource(if (isCalib) R.string.calib_badge_calibrated else R.string.calib_badge_default),
                        style = TelemetryMicroStyle,
                        color = if (isCalib) OpticalLime else TitaniumSlate
                    )
                }
            }

            // Segmented 4-Tab Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CarbonVoid, RoundedCornerShape(12.dp))
                    .border(0.75.dp, EngravedHairline, RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val tabs = listOf(
                    stringResource(R.string.calib_tab_posture),
                    stringResource(R.string.calib_tab_zero),
                    stringResource(R.string.calib_tab_distance),
                    stringResource(R.string.calib_tab_prefs)
                )
                tabs.forEachIndexed { idx, title ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("calib_tab_$idx")
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (selectedTab == idx) SignalOrange else Color.Transparent)
                            .clickable { selectedTab = idx }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title,
                            fontSize = 11.sp,
                            color = if (selectedTab == idx) OpticalPaper else TitaniumSlate,
                            maxLines = 1
                        )
                    }
                }
            }

            // Active Calibration Countdown Progress Banner
            if (calibrationBusy != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CarbonVoid, RoundedCornerShape(12.dp))
                        .border(1.dp, OpticalLime, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (calibrationBusy.isSampling) {
                            stringResource(R.string.coach_sampling_quiet)
                        } else {
                            stringResource(R.string.coach_counting_down, calibrationBusy.remainingSeconds)
                        },
                        style = TelemetryMicroStyle,
                        color = OpticalLime
                    )
                    LinearProgressIndicator(
                        color = OpticalLime,
                        trackColor = EngravedHairline,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            when (selectedTab) {
                0 -> {
                    PostureSelectorContent(
                        preferences = preferences,
                        onSelectPosture = onSelectPosture,
                        onUpdateUserHeightCm = onUpdateUserHeightCm,
                        onUpdateCustomLensHeight = onUpdateCustomLensHeight
                    )
                }
                1 -> {
                    // Zero-Level Pitch Calibration
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(CarbonVoid, RoundedCornerShape(16.dp))
                            .border(0.75.dp, EngravedHairline, RoundedCornerShape(16.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.calib_zero_desc),
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = TitaniumSlate
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${stringResource(R.string.label_pitch)}: ${String.format(java.util.Locale.US, "%+.2f°", orientation.pitchDeg)}",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 15.sp,
                                color = OpticalPaper
                            )
                            Text(
                                text = stringResource(R.string.calib_zero_current, preferences.pitchZeroOffsetDeg),
                                style = TelemetryMicroStyle,
                                color = OpticalLime
                            )
                        }
                        Button(
                            onClick = onRunZeroCalibration,
                            enabled = calibrationBusy == null,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SignalOrange,
                                contentColor = OpticalPaper
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("calib_zero_run_button")
                        ) {
                            Text(stringResource(R.string.calib_zero_button))
                        }
                        OutlinedButton(
                            onClick = onResetCalibration,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("calib_reset_button")
                        ) {
                            Text(stringResource(R.string.calib_reset_button), color = TitaniumSlate)
                        }
                    }
                }
                2 -> {
                    // Known-Distance Calibration
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(CarbonVoid, RoundedCornerShape(16.dp))
                            .border(0.75.dp, EngravedHairline, RoundedCornerShape(16.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.calib_dist_desc),
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = TitaniumSlate
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("1.50", "2.00", "3.00", "5.00").forEach { preset ->
                                val active = knownDistInput == preset
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (active) SignalOrange.copy(alpha = 0.2f) else MilledControl)
                                        .border(
                                            0.75.dp,
                                            if (active) SignalOrange else EngravedHairline,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { knownDistInput = preset }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${preset}m",
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 13.sp,
                                        color = if (active) SignalOrange else OpticalPaper
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = knownDistInput,
                            onValueChange = { knownDistInput = it },
                            label = { Text(stringResource(R.string.calib_dist_input_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("calib_known_dist_input")
                        )
                        Text(
                            text = "${stringResource(R.string.label_pitch)}: ${String.format(java.util.Locale.US, "%+.1f°", orientation.pitchDeg)}",
                            style = TelemetryMicroStyle,
                            color = OpticalLime
                        )
                        Button(
                            onClick = {
                                val dist = knownDistInput.toDoubleOrNull() ?: 2.0
                                onRunKnownDistanceCalibration(dist)
                            },
                            enabled = calibrationBusy == null,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SignalOrange,
                                contentColor = OpticalPaper
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("calib_dist_run_button")
                        ) {
                            Text(stringResource(R.string.calib_dist_button))
                        }
                    }
                }
                3 -> {
                    // Units, Anti-Shake Shutter & 5-Language Instant Switcher
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        // Units
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.prefs_unit_title), style = TelemetryMicroStyle, color = TitaniumSlate)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SelectableChip(
                                    label = stringResource(R.string.prefs_unit_metric),
                                    selected = preferences.unitSystem == UnitSystem.METRIC,
                                    onClick = { onUpdateUnitSystem(UnitSystem.METRIC) },
                                    modifier = Modifier.weight(1f).testTag("unit_metric_chip")
                                )
                                SelectableChip(
                                    label = stringResource(R.string.prefs_unit_imperial),
                                    selected = preferences.unitSystem == UnitSystem.IMPERIAL,
                                    onClick = { onUpdateUnitSystem(UnitSystem.IMPERIAL) },
                                    modifier = Modifier.weight(1f).testTag("unit_imperial_chip")
                                )
                            }
                        }

                        // Anti-Shake Shutter Mode
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.prefs_shutter_title), style = TelemetryMicroStyle, color = TitaniumSlate)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ShutterTriggerMode.entries.forEach { mode ->
                                    val label = when (mode) {
                                        ShutterTriggerMode.AUTO_STABLE -> stringResource(R.string.shutter_auto)
                                        ShutterTriggerMode.DELAY_2S -> stringResource(R.string.shutter_2s)
                                        ShutterTriggerMode.DELAY_3S -> stringResource(R.string.shutter_3s)
                                        ShutterTriggerMode.DELAY_5S -> stringResource(R.string.shutter_5s)
                                        ShutterTriggerMode.INSTANT -> stringResource(R.string.shutter_instant)
                                    }
                                    SelectableChip(
                                        label = label,
                                        selected = preferences.shutterTriggerMode == mode,
                                        onClick = { onUpdateShutterMode(mode) }
                                    )
                                }
                            }
                        }

                        // 5-Language Instant Switcher
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.prefs_language_title), style = TelemetryMicroStyle, color = TitaniumSlate)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AppLanguage.entries.forEach { lang ->
                                    val label = if (lang == AppLanguage.SYSTEM) {
                                        stringResource(R.string.prefs_language_system)
                                    } else {
                                        lang.nativeLabel
                                    }
                                    SelectableChip(
                                        label = label,
                                        selected = preferences.appLanguage == lang,
                                        onClick = { onUpdateLanguage(lang) },
                                        modifier = Modifier.testTag("lang_chip_${lang.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectableChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) SignalOrange.copy(alpha = 0.20f) else MilledControl)
            .border(
                width = if (selected) 1.2.dp else 0.75.dp,
                color = if (selected) SignalOrange else EngravedHairline,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = if (selected) OpticalPaper else TitaniumSlate
        )
    }
}
