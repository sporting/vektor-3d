package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.AccuracyEstimate
import com.example.domain.ConfidenceLevel
import com.example.domain.DominantErrorSource
import com.example.domain.MeasurementMode
import com.example.domain.RangefinderMath
import com.example.domain.ScaleCategory
import com.example.domain.ShutterTriggerMode
import com.example.domain.StabilityLevel
import com.example.domain.TwoPointSubMode
import com.example.ui.components.CalibrationSheet
import com.example.ui.components.CameraViewfinder
import com.example.ui.components.FreezeDragOverlay
import com.example.ui.components.HudLaserLineOverlay
import com.example.ui.components.InclinometerDialView
import com.example.ui.components.OpticalReticleOverlay
import com.example.ui.components.PostureGuideSheet
import com.example.ui.components.postureLabel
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
import com.example.viewmodel.CaptureCountdownState
import com.example.viewmodel.HudEvent
import com.example.viewmodel.RangefinderViewModel
import com.example.viewmodel.SinglePointPhase
import com.example.viewmodel.TwoPointPhase
import kotlin.math.abs

/**
 * Primary 2026 Neo-Tactile Optical Instrument HUD Screen.
 * Integrates:
 * - Full-bleed CameraX viewfinder (or 3D Sensor Radar Grid fallback)
 * - Asymmetric top-left telemetry + Scale-Aware RSS error island
 * - Dynamic posture & live height coaching pill
 * - Right-edge mechanical Vernier pitch ruler & open-aperture reticle with 60fps live height callout
 * - Anti-shake AUTO / countdown tactile shutter deck
 * - One-tap Freeze & Drag 3D Pinhole overlay
 * - Swiss circular Inclinometer mode
 * - Calibration & Posture Guide sheets + Offline History Vault
 */
@Composable
fun RangefinderHudScreen(
    viewModel: RangefinderViewModel,
    hasCameraPermission: Boolean,
    onRequestCameraPermission: () -> Unit
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val orientation by viewModel.orientation.collectAsStateWithLifecycle()
    val activeMode by viewModel.activeMode.collectAsStateWithLifecycle()
    val twoPointSubMode by viewModel.twoPointSubMode.collectAsStateWithLifecycle()
    val singlePhase by viewModel.singlePointPhase.collectAsStateWithLifecycle()
    val twoPointPhase by viewModel.twoPointPhase.collectAsStateWithLifecycle()
    val inclinometerState by viewModel.inclinometerState.collectAsStateWithLifecycle()
    val countdownState by viewModel.countdownState.collectAsStateWithLifecycle()
    val liveGround by viewModel.liveGroundReading.collectAsStateWithLifecycle()
    val liveHeight by viewModel.liveHeightTracking.collectAsStateWithLifecycle()
    val liveTwoPointPreview by viewModel.liveTwoPointPreview.collectAsStateWithLifecycle()
    val intrinsics by viewModel.intrinsics.collectAsStateWithLifecycle()
    val zoomRatio by viewModel.zoomRatio.collectAsStateWithLifecycle()
    val torchEnabled by viewModel.torchEnabled.collectAsStateWithLifecycle()
    val freezeSession by viewModel.freezeSession.collectAsStateWithLifecycle()
    val calibrationBusy by viewModel.calibrationBusy.collectAsStateWithLifecycle()
    val records by viewModel.records.collectAsStateWithLifecycle()
    val recordCount by viewModel.recordCount.collectAsStateWithLifecycle()

    var showHistory by remember { mutableStateOf(false) }
    var showCalibration by remember { mutableStateOf(false) }
    var calibrationInitialTab by remember { mutableIntStateOf(0) }
    var showPostureGuide by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showErrorDetails by remember { mutableStateOf(false) }

    var bitmapProvider by remember { mutableStateOf<() -> Bitmap?>({ null }) }

    val snackbarHostState = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val view = LocalView.current

    // Keep screen awake during active measurement (released automatically on History or pause)
    val keepScreenAwake = !showHistory
    DisposableEffect(view, keepScreenAwake) {
        view.keepScreenOn = keepScreenAwake
        onDispose {
            view.keepScreenOn = false
        }
    }

    // Pause IMU sensors while viewing History Vault to save battery
    DisposableEffect(showHistory) {
        viewModel.setUiOverlayPausingSensors(showHistory)
        onDispose {
            viewModel.setUiOverlayPausingSensors(false)
        }
    }

    // Collect one-shot HUD events (haptic strictly AFTER quiet sampling finishes!)
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                HudEvent.LockHaptic -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                HudEvent.InvalidAimDown -> snackbarHostState.showSnackbar(context.getString(R.string.coach_aim_down))
                HudEvent.InvalidCalibrationAngle -> snackbarHostState.showSnackbar(context.getString(R.string.calib_dist_invalid))
                is HudEvent.ZeroCalibrated -> snackbarHostState.showSnackbar(
                    context.getString(R.string.calib_zero_done, event.offsetDeg)
                )
                is HudEvent.HeightCalibrated -> {
                    val (hV, hU) = RangefinderMath.formatDistance(event.lensHeightMeters, prefs.unitSystem)
                    snackbarHostState.showSnackbar(context.getString(R.string.calib_dist_done, "$hV $hU"))
                }
                HudEvent.CalibrationReset -> snackbarHostState.showSnackbar(context.getString(R.string.calib_reset_done))
                HudEvent.RecordSaved -> snackbarHostState.showSnackbar(context.getString(R.string.save_success))
            }
        }
    }

    // Full-screen History Vault route
    if (showHistory) {
        HistoryVaultScreen(
            records = records,
            unitSystem = prefs.unitSystem,
            onUpdateRecord = viewModel::updateRecordNote,
            onDeleteRecord = viewModel::deleteRecord,
            onBack = { showHistory = false }
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize().background(CarbonVoid)) {
        // 1. Low-power CameraX Live Viewfinder (auto-pauses when Freeze & Drag 3D is open)
        CameraViewfinder(
            hasCameraPermission = hasCameraPermission,
            isActive = freezeSession == null && !showHistory,
            zoomRatio = zoomRatio,
            torchEnabled = torchEnabled,
            pitchDegProvider = { viewModel.orientation.value.pitchDeg },
            rollDegProvider = { viewModel.orientation.value.rollDeg },
            onBitmapProviderReady = { bitmapProvider = it },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Center Optical Instrument Layer (Reticle + World-Anchored Laser Lines OR Inclinometer)
        if (activeMode == MeasurementMode.INCLINOMETER) {
            InclinometerDialView(
                orientation = orientation,
                state = inclinometerState,
                onToggleZero = viewModel::toggleInclinometerZeroReference,
                onToggleFreeze = viewModel::toggleInclinometerFreeze,
                onSaveClick = { showSaveDialog = true }
            )
        } else {
            val laserLineOverlay: HudLaserLineOverlay? = when (activeMode) {
                MeasurementMode.SINGLE_POINT -> when (val phase = singlePhase) {
                    is SinglePointPhase.BaseLocked -> {
                        val startPt = RangefinderMath.projectWorldAnglesToScreen(
                            anchorPitchDeg = phase.basePitchDeg,
                            anchorYawDeg = phase.baseYawDeg,
                            livePitchDeg = orientation.pitchDeg,
                            liveYawDeg = orientation.relativeYawDeg,
                            liveRollDeg = orientation.rollDeg,
                            intrinsics = intrinsics
                        )
                        HudLaserLineOverlay(
                            startAnchor = startPt,
                            startLabel = "A",
                            endAnchor = null,
                            showRightAngleGuides = true
                        )
                    }
                    is SinglePointPhase.Completed -> {
                        val r = phase.result
                        val startPt = RangefinderMath.projectWorldAnglesToScreen(
                            anchorPitchDeg = r.basePitchDeg,
                            anchorYawDeg = r.baseYawDeg,
                            livePitchDeg = orientation.pitchDeg,
                            liveYawDeg = orientation.relativeYawDeg,
                            liveRollDeg = orientation.rollDeg,
                            intrinsics = intrinsics
                        )
                        val endPt = RangefinderMath.projectWorldAnglesToScreen(
                            anchorPitchDeg = r.topPitchDeg,
                            anchorYawDeg = r.topYawDeg,
                            livePitchDeg = orientation.pitchDeg,
                            liveYawDeg = orientation.relativeYawDeg,
                            liveRollDeg = orientation.rollDeg,
                            intrinsics = intrinsics
                        )
                        val (hV, hU) = RangefinderMath.formatDistance(r.objectHeightMeters, prefs.unitSystem)
                        HudLaserLineOverlay(
                            startAnchor = startPt,
                            startLabel = "A",
                            endAnchor = endPt,
                            endLabel = "B",
                            showRightAngleGuides = true,
                            midpointLabel = "$hV $hU"
                        )
                    }
                    else -> null
                }
                MeasurementMode.TWO_POINT_3D -> when (val phase = twoPointPhase) {
                    is TwoPointPhase.AimingPointB -> {
                        val startPt = RangefinderMath.projectWorldAnglesToScreen(
                            anchorPitchDeg = phase.pitchADeg,
                            anchorYawDeg = phase.yawADeg,
                            livePitchDeg = orientation.pitchDeg,
                            liveYawDeg = orientation.relativeYawDeg,
                            liveRollDeg = orientation.rollDeg,
                            intrinsics = intrinsics
                        )
                        HudLaserLineOverlay(
                            startAnchor = startPt,
                            startLabel = "A",
                            endAnchor = null,
                            showRightAngleGuides = twoPointSubMode == TwoPointSubMode.VERTICAL_FACADE
                        )
                    }
                    is TwoPointPhase.Completed -> {
                        val r = phase.result
                        val startPt = RangefinderMath.projectWorldAnglesToScreen(
                            anchorPitchDeg = r.pitchADeg,
                            anchorYawDeg = r.yawADeg,
                            livePitchDeg = orientation.pitchDeg,
                            liveYawDeg = orientation.relativeYawDeg,
                            liveRollDeg = orientation.rollDeg,
                            intrinsics = intrinsics
                        )
                        val endPt = RangefinderMath.projectWorldAnglesToScreen(
                            anchorPitchDeg = r.pitchBDeg,
                            anchorYawDeg = r.yawBDeg,
                            livePitchDeg = orientation.pitchDeg,
                            liveYawDeg = orientation.relativeYawDeg,
                            liveRollDeg = orientation.rollDeg,
                            intrinsics = intrinsics
                        )
                        val (sV, sU) = RangefinderMath.formatDistance(r.distance3DMeters, prefs.unitSystem)
                        HudLaserLineOverlay(
                            startAnchor = startPt,
                            startLabel = "A",
                            endAnchor = endPt,
                            endLabel = "B",
                            showRightAngleGuides = r.subMode == TwoPointSubMode.VERTICAL_FACADE,
                            midpointLabel = "$sV $sU"
                        )
                    }
                    else -> null
                }
                else -> null
            }

            OpticalReticleOverlay(
                orientation = orientation,
                countdownState = countdownState,
                liveGroundReading = if (activeMode == MeasurementMode.SINGLE_POINT && singlePhase is SinglePointPhase.AimingBase) liveGround
                else if (activeMode == MeasurementMode.TWO_POINT_3D && (twoPointPhase is TwoPointPhase.AimingRefBase || (twoPointSubMode == TwoPointSubMode.GROUND_PLANE && twoPointPhase is TwoPointPhase.AimingPointA))) liveGround
                else null,
                liveHeightTracking = liveHeight,
                liveTwoPointPreview = liveTwoPointPreview,
                laserLineOverlay = laserLineOverlay,
                unitSystem = prefs.unitSystem,
                isBaseLocked = singlePhase is SinglePointPhase.BaseLocked
            )
        }

        // 3. Top Asymmetric Translucent Floating Optical Islands (Safe Area)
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
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                // Top-Left: Primary Telemetry & Scale-Aware Error Island
                if (activeMode != MeasurementMode.INCLINOMETER) {
                    val activeAccuracy: AccuracyEstimate? = when {
                        singlePhase is SinglePointPhase.Completed -> (singlePhase as SinglePointPhase.Completed).result.heightAccuracy
                        liveHeight != null -> liveHeight!!.heightAccuracy
                        twoPointPhase is TwoPointPhase.Completed -> (twoPointPhase as TwoPointPhase.Completed).result.accuracy
                        liveTwoPointPreview != null -> liveTwoPointPreview!!.accuracy
                        else -> liveGround?.accuracy
                    }

                    TelemetryAccuracyIsland(
                        activeMode = activeMode,
                        singlePhase = singlePhase,
                        twoPointPhase = twoPointPhase,
                        liveGround = liveGround,
                        liveHeight = liveHeight,
                        liveTwoPointPreview = liveTwoPointPreview,
                        pitchDeg = orientation.pitchDeg,
                        stabilityLevel = orientation.stabilityLevel,
                        accuracy = activeAccuracy,
                        unitSystem = prefs.unitSystem,
                        showTipExpanded = showErrorDetails,
                        onToggleTip = { showErrorDetails = !showErrorDetails }
                    )
                } else {
                    // Brand micro stamp in Inclinometer mode
                    Column(
                        modifier = Modifier
                            .background(GlassCarbon, RoundedCornerShape(14.dp))
                            .border(0.75.dp, EngravedHairline, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "VEKTOR 3D",
                            style = TelemetryMicroStyle,
                            color = SignalOrange
                        )
                        Text(
                            text = stringResource(R.string.mode_inclinometer),
                            fontSize = 15.sp,
                            color = OpticalPaper
                        )
                    }
                }

                // Top-Right: Compact Optical Tool Capsule (Timer, Zoom, Torch, Posture, Calibrate)
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .background(GlassCarbon, RoundedCornerShape(14.dp))
                            .border(0.75.dp, EngravedHairline, RoundedCornerShape(14.dp))
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Anti-Shake Timer Cycle Pill
                        Row(
                            modifier = Modifier
                                .testTag("hud_shutter_timer_button")
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = viewModel::cycleShutterTriggerMode)
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Timer,
                                contentDescription = stringResource(R.string.cd_shutter_timer),
                                tint = if (prefs.shutterTriggerMode == ShutterTriggerMode.INSTANT) TitaniumSlate else OpticalLime,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = shutterModeShortLabel(prefs.shutterTriggerMode),
                                style = TelemetryMicroStyle,
                                color = if (prefs.shutterTriggerMode == ShutterTriggerMode.INSTANT) TitaniumSlate else OpticalLime
                            )
                        }

                        // Zoom Pill (1x / 2x / 4x)
                        if (hasCameraPermission) {
                            Box(
                                modifier = Modifier
                                    .testTag("hud_zoom_button")
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(onClick = viewModel::cycleZoom)
                                    .padding(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "${zoomRatio.toInt()}x",
                                    style = TelemetryMicroStyle,
                                    color = if (zoomRatio > 1f) SignalOrange else OpticalPaper
                                )
                            }

                            IconButton(
                                onClick = viewModel::toggleTorch,
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("hud_torch_button")
                            ) {
                                Icon(
                                    imageVector = if (torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                    contentDescription = stringResource(R.string.cd_torch),
                                    tint = if (torchEnabled) OpticalLime else OpticalPaper,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // Posture Guide Icon
                        IconButton(
                            onClick = { showPostureGuide = true },
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("hud_posture_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccessibilityNew,
                                contentDescription = stringResource(R.string.cd_posture_guide),
                                tint = OpticalPaper,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        // Calibration & Settings Icon
                        IconButton(
                            onClick = {
                                calibrationInitialTab = 0
                                showCalibration = true
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("hud_calibrate_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = stringResource(R.string.cd_calibrate),
                                tint = if (prefs.isZeroCalibrated || prefs.isHeightCalibrated) OpticalLime else OpticalPaper,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    // Camera Permission Recovery Pill if running in Pure Sensor Grid mode
                    if (!hasCameraPermission) {
                        Row(
                            modifier = Modifier
                                .testTag("hud_enable_camera_button")
                                .clip(RoundedCornerShape(10.dp))
                                .background(SignalOrange.copy(alpha = 0.22f))
                                .border(0.75.dp, SignalOrange, RoundedCornerShape(10.dp))
                                .clickable(onClick = onRequestCameraPermission)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = null,
                                tint = SignalOrange,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.action_grant_camera),
                                style = TelemetryMicroStyle,
                                color = OpticalPaper
                            )
                        }
                    }
                }
            }

            // Dynamic Posture & Action Coaching Banner
            val coachingText = buildCoachingMessage(
                activeMode = activeMode,
                twoPointSubMode = twoPointSubMode,
                singlePhase = singlePhase,
                twoPointPhase = twoPointPhase,
                countdownState = countdownState,
                rollDeg = orientation.rollDeg,
                postureText = postureLabel(prefs.postureMode),
                unitSystem = prefs.unitSystem
            )
            val isRollWarn = abs(orientation.rollDeg) > 8.0 && activeMode != MeasurementMode.INCLINOMETER
            val coachBorder = when {
                countdownState is CaptureCountdownState.CountingDown && (countdownState as CaptureCountdownState.CountingDown).isSamplingWindow -> OpticalLime
                countdownState !is CaptureCountdownState.Idle -> SignalOrange
                isRollWarn -> InstrumentAmber
                singlePhase is SinglePointPhase.BaseLocked -> OpticalLime
                else -> EngravedHairline
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GlassCarbon, RoundedCornerShape(12.dp))
                    .border(0.75.dp, coachBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(
                    text = coachingText,
                    fontSize = 12.sp,
                    color = if (isRollWarn) InstrumentAmber else OpticalPaper,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // 4. Bottom Floating Tactile Mechanical Deck (Respects navigationBarsPadding!)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Contextual Sub-Action Bar:
            // - Completed / Live BaseLocked: Quick Save + Reset
            // - Aiming in Single/2-Pt: Sub-mode chips + One-Tap Freeze & Drag 3D button!
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val canSaveNow = (activeMode == MeasurementMode.SINGLE_POINT && (singlePhase is SinglePointPhase.Completed || singlePhase is SinglePointPhase.BaseLocked)) ||
                    (activeMode == MeasurementMode.TWO_POINT_3D && twoPointPhase is TwoPointPhase.Completed)

                if (canSaveNow) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FloatingActionChip(
                            label = stringResource(R.string.action_reset),
                            icon = Icons.Default.Refresh,
                            accent = TitaniumSlate,
                            filled = false,
                            onClick = viewModel::resetCurrentMeasurement,
                            tag = "hud_reset_button"
                        )
                        FloatingActionChip(
                            label = stringResource(R.string.action_save),
                            icon = Icons.Default.BookmarkAdd,
                            accent = OpticalLime,
                            filled = true,
                            onClick = { showSaveDialog = true },
                            tag = "hud_save_button"
                        )
                    }
                } else if (activeMode != MeasurementMode.INCLINOMETER) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (activeMode == MeasurementMode.TWO_POINT_3D) {
                            SubModePill(
                                label = stringResource(R.string.submode_ground_2pt),
                                selected = twoPointSubMode == TwoPointSubMode.GROUND_PLANE,
                                onClick = { viewModel.selectTwoPointSubMode(TwoPointSubMode.GROUND_PLANE) },
                                tag = "submode_ground_button"
                            )
                            SubModePill(
                                label = stringResource(R.string.submode_facade_3d),
                                selected = twoPointSubMode == TwoPointSubMode.VERTICAL_FACADE,
                                onClick = { viewModel.selectTwoPointSubMode(TwoPointSubMode.VERTICAL_FACADE) },
                                tag = "submode_facade_button"
                            )
                        }

                        // One-Tap Freeze & Drag 3D Pinhole Button!
                        FloatingActionChip(
                            label = stringResource(R.string.action_freeze_measure),
                            icon = Icons.Default.CenterFocusStrong,
                            accent = OpticalLime,
                            filled = false,
                            onClick = { viewModel.triggerFreezeCapture(bitmapProvider) },
                            tag = "hud_freeze_3d_button"
                        )
                    }
                }
            }

            // Segmented Floating Mode Capsule
            Row(
                modifier = Modifier
                    .background(GlassCarbon, RoundedCornerShape(16.dp))
                    .border(0.75.dp, EngravedHairline, RoundedCornerShape(16.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ModeSegmentPill(
                    label = stringResource(R.string.mode_single_point),
                    selected = activeMode == MeasurementMode.SINGLE_POINT,
                    onClick = { viewModel.selectMode(MeasurementMode.SINGLE_POINT) },
                    tag = "mode_single_button"
                )
                ModeSegmentPill(
                    label = stringResource(R.string.mode_two_point_3d),
                    selected = activeMode == MeasurementMode.TWO_POINT_3D,
                    onClick = { viewModel.selectMode(MeasurementMode.TWO_POINT_3D) },
                    tag = "mode_two_point_button"
                )
                ModeSegmentPill(
                    label = stringResource(R.string.mode_inclinometer),
                    selected = activeMode == MeasurementMode.INCLINOMETER,
                    onClick = { viewModel.selectMode(MeasurementMode.INCLINOMETER) },
                    tag = "mode_inclinometer_button"
                )
            }

            // Bottom Tactile Shutter Deck: [Vault]  (( SHUTTER ))  [Posture · H]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: Offline Measurement Vault Pill
                Row(
                    modifier = Modifier
                        .testTag("hud_history_button")
                        .clip(RoundedCornerShape(16.dp))
                        .background(GlassCarbon)
                        .border(0.75.dp, EngravedHairline, RoundedCornerShape(16.dp))
                        .clickable { showHistory = true }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = stringResource(R.string.cd_history),
                        tint = OpticalPaper,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.action_history),
                            fontSize = 11.sp,
                            color = OpticalPaper
                        )
                        Text(
                            text = "$recordCount",
                            style = TelemetryMicroStyle,
                            color = OpticalLime
                        )
                    }
                }

                // Center: Sculptural Mechanical Shutter Trigger Button
                TactileShutterButton(
                    activeMode = activeMode,
                    singlePhase = singlePhase,
                    twoPointPhase = twoPointPhase,
                    inclinometerFrozen = inclinometerState.isFrozen,
                    countdownState = countdownState,
                    isStable = orientation.stabilityLevel == StabilityLevel.STABLE,
                    onClick = viewModel::triggerPrimaryShutter
                )

                // Right: Posture & Lens Height Quick-Dial Pill
                val (hVal, hUnit) = RangefinderMath.formatDistance(
                    prefs.effectiveLensHeightMeters,
                    prefs.unitSystem
                )
                Row(
                    modifier = Modifier
                        .testTag("hud_lens_height_pill")
                        .clip(RoundedCornerShape(16.dp))
                        .background(GlassCarbon)
                        .border(0.75.dp, EngravedHairline, RoundedCornerShape(16.dp))
                        .clickable {
                            calibrationInitialTab = 0
                            showCalibration = true
                        }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = postureLabel(prefs.postureMode),
                            fontSize = 10.sp,
                            color = TitaniumSlate,
                            maxLines = 1
                        )
                        Text(
                            text = "$hVal $hUnit",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 13.sp,
                            color = SignalOrange
                        )
                    }
                }
            }
        }

        // Snackbar Host floating cleanly above shutter deck
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 175.dp)
        )

        // 5. Full-Screen Freeze & Drag 3D Pinhole Overlay when active
        freezeSession?.let { session ->
            FreezeDragOverlay(
                session = session,
                unitSystem = prefs.unitSystem,
                onPointsChanged = viewModel::updateFreezePoints,
                onToggleGroundMode = viewModel::setFreezeGroundMode,
                onRetake = viewModel::closeFreezeSession,
                onSaveClick = { showSaveDialog = true },
                onClose = viewModel::closeFreezeSession
            )
        }
    }

    // Calibration & Settings Sheet
    if (showCalibration) {
        CalibrationSheet(
            preferences = prefs,
            orientation = orientation,
            calibrationBusy = calibrationBusy,
            initialTab = calibrationInitialTab,
            onSelectPosture = viewModel::updatePostureMode,
            onUpdateUserHeightCm = viewModel::updateUserHeightCm,
            onUpdateCustomLensHeight = viewModel::updateCustomLensHeight,
            onRunZeroCalibration = viewModel::runZeroLevelCalibration,
            onRunKnownDistanceCalibration = viewModel::runKnownDistanceCalibration,
            onResetCalibration = viewModel::resetCalibration,
            onUpdateUnitSystem = viewModel::updateUnitSystem,
            onUpdateShutterMode = viewModel::setShutterTriggerMode,
            onUpdateLanguage = viewModel::updateAppLanguage,
            onDismiss = { showCalibration = false }
        )
    }

    // Posture Guide Blueprint Sheet
    if (showPostureGuide) {
        PostureGuideSheet(
            preferences = prefs,
            onSelectPosture = viewModel::updatePostureMode,
            onUpdateUserHeightCm = viewModel::updateUserHeightCm,
            onUpdateCustomLensHeight = viewModel::updateCustomLensHeight,
            onDismiss = {
                viewModel.markPostureGuideSeen()
                showPostureGuide = false
            }
        )
    }

    // Save Measurement Dialog
    if (showSaveDialog) {
        val defaultTitle = when {
            freezeSession != null -> stringResource(R.string.save_default_freeze)
            activeMode == MeasurementMode.SINGLE_POINT -> stringResource(R.string.save_default_single)
            activeMode == MeasurementMode.TWO_POINT_3D -> stringResource(R.string.save_default_two_pt)
            else -> stringResource(R.string.save_default_level)
        }
        var titleInput by remember(defaultTitle) { mutableStateOf(defaultTitle) }
        var noteInput by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = AnodizedSurface,
            titleContentColor = OpticalPaper,
            textContentColor = OpticalPaper,
            title = { Text(stringResource(R.string.save_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text(stringResource(R.string.save_field_title)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_title_input")
                    )
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        label = { Text(stringResource(R.string.save_field_note)) },
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_note_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveCurrentMeasurement(
                            title = titleInput.ifBlank { defaultTitle },
                            note = noteInput.trim()
                        )
                        showSaveDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SignalOrange),
                    modifier = Modifier.testTag("save_confirm_button")
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = TitaniumSlate)
                }
            }
        )
    }
}

@Composable
private fun TelemetryAccuracyIsland(
    activeMode: MeasurementMode,
    singlePhase: SinglePointPhase,
    twoPointPhase: TwoPointPhase,
    liveGround: com.example.domain.LiveGroundReading?,
    liveHeight: com.example.domain.LiveHeightTracking?,
    liveTwoPointPreview: com.example.domain.TwoPoint3DResult?,
    pitchDeg: Double,
    stabilityLevel: StabilityLevel,
    accuracy: AccuracyEstimate?,
    unitSystem: com.example.domain.UnitSystem,
    showTipExpanded: Boolean,
    onToggleTip: () -> Unit
) {
    val primaryLabel: String
    val primaryNum: String
    val primaryUnit: String
    val secondaryLine: String

    when {
        singlePhase is SinglePointPhase.Completed -> {
            val r = singlePhase.result
            val (hV, hU) = RangefinderMath.formatDistance(r.objectHeightMeters, unitSystem)
            val (dV, dU) = RangefinderMath.formatDistance(r.horizontalDistanceMeters, unitSystem)
            primaryLabel = stringResource(R.string.label_height)
            primaryNum = hV
            primaryUnit = hU
            secondaryLine = "${stringResource(R.string.label_horiz_dist)} $dV$dU"
        }
        liveHeight != null -> {
            val (hV, hU) = RangefinderMath.formatDistance(liveHeight.liveHeightMeters, unitSystem)
            val (dV, dU) = RangefinderMath.formatDistance(liveHeight.baseHorizontalDistanceMeters, unitSystem)
            primaryLabel = stringResource(R.string.label_live_height)
            primaryNum = hV
            primaryUnit = hU
            secondaryLine = "${stringResource(R.string.label_horiz_dist)} $dV$dU"
        }
        twoPointPhase is TwoPointPhase.Completed -> {
            val r = twoPointPhase.result
            val (sV, sU) = RangefinderMath.formatDistance(r.distance3DMeters, unitSystem)
            val (wV, wU) = RangefinderMath.formatDistance(r.horizontalWidthMeters, unitSystem)
            val (zV, zU) = RangefinderMath.formatDistance(r.verticalDeltaMeters, unitSystem)
            primaryLabel = stringResource(R.string.label_span_3d)
            primaryNum = sV
            primaryUnit = sU
            secondaryLine = if (r.verticalDeltaMeters > 0.01) {
                "ΔX $wV$wU · ΔZ $zV$zU"
            } else {
                "${stringResource(R.string.label_yaw_delta)} ${String.format(java.util.Locale.US, "%.1f°", r.yawDeltaDeg)}"
            }
        }
        liveTwoPointPreview != null -> {
            val r = liveTwoPointPreview
            val (sV, sU) = RangefinderMath.formatDistance(r.distance3DMeters, unitSystem)
            val (wV, wU) = RangefinderMath.formatDistance(r.horizontalWidthMeters, unitSystem)
            val (zV, zU) = RangefinderMath.formatDistance(r.verticalDeltaMeters, unitSystem)
            primaryLabel = stringResource(R.string.label_span_3d)
            primaryNum = sV
            primaryUnit = sU
            secondaryLine = if (r.verticalDeltaMeters > 0.01) {
                "ΔX $wV$wU · ΔZ $zV$zU"
            } else {
                "${stringResource(R.string.label_yaw_delta)} ${String.format(java.util.Locale.US, "%.1f°", r.yawDeltaDeg)}"
            }
        }
        liveGround != null -> {
            val (dV, dU) = RangefinderMath.formatDistance(liveGround.horizontalDistanceMeters, unitSystem)
            val (sV, sU) = RangefinderMath.formatDistance(liveGround.slantDistanceMeters, unitSystem)
            primaryLabel = stringResource(R.string.label_horiz_dist)
            primaryNum = dV
            primaryUnit = dU
            secondaryLine = "${stringResource(R.string.label_slant_dist)} $sV$sU"
        }
        else -> {
            primaryLabel = stringResource(R.string.label_pitch)
            primaryNum = String.format(java.util.Locale.US, "%+.1f", pitchDeg)
            primaryUnit = "°"
            secondaryLine = stringResource(R.string.label_est_error) + " --"
        }
    }

    val confColor = when (accuracy?.confidenceLevel) {
        ConfidenceLevel.HIGH -> OpticalLime
        ConfidenceLevel.ACCEPTABLE -> InstrumentAmber
        ConfidenceLevel.LOW_CAUTION -> PrecisionCrimson
        null -> TitaniumSlate
    }

    Column(
        modifier = Modifier
            .testTag("hud_telemetry_island")
            .clip(RoundedCornerShape(16.dp))
            .background(GlassCarbon)
            .border(0.75.dp, EngravedHairline, RoundedCornerShape(16.dp))
            .clickable(onClick = onToggleTip)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(
                        when (stabilityLevel) {
                            StabilityLevel.STABLE -> OpticalLime
                            StabilityLevel.MODERATE -> InstrumentAmber
                            StabilityLevel.SHAKY -> PrecisionCrimson
                        },
                        CircleShape
                    )
            )
            Text(text = primaryLabel, style = TelemetryMicroStyle, color = TitaniumSlate)
        }

        Row(verticalAlignment = Alignment.Bottom) {
            Text(text = primaryNum, style = TelemetryHeroStyle, color = OpticalPaper)
            Spacer(Modifier.width(3.dp))
            Text(
                text = primaryUnit,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 14.sp,
                color = if (liveHeight != null || singlePhase is SinglePointPhase.Completed) OpticalLime else SignalOrange,
                modifier = Modifier.padding(bottom = 5.dp)
            )
        }

        Text(text = secondaryLine, style = TelemetryMicroStyle, color = TitaniumSlate)

        // Scale-Aware Dual-Dimension Error Pill (±cm/m · ±% · Scale Tag)
        if (accuracy != null) {
            val errStr = RangefinderMath.formatErrorMargin(accuracy.absoluteErrorMeters, unitSystem)
            val pctStr = String.format(java.util.Locale.US, "%.1f%%", accuracy.relativeErrorPercent)
            val scaleTag = when (accuracy.scaleCategory) {
                ScaleCategory.CLOSE_OBJECT -> stringResource(R.string.scale_close)
                ScaleCategory.MEDIUM_SPACE -> stringResource(R.string.scale_medium)
                ScaleCategory.FAR_BUILDING -> stringResource(R.string.scale_far)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .padding(top = 2.dp)
                    .background(confColor.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Text(text = "$errStr · $pctStr", style = TelemetryMicroStyle, color = confColor)
                Text(text = "· $scaleTag", style = TelemetryMicroStyle, color = OpticalPaper)
            }

            AnimatedVisibility(visible = showTipExpanded || accuracy.confidenceLevel == ConfidenceLevel.LOW_CAUTION) {
                val tip = when (accuracy.dominantErrorSource) {
                    DominantErrorSource.LENS_HEIGHT -> stringResource(R.string.err_tip_close_height)
                    DominantErrorSource.SHALLOW_ANGLE -> stringResource(R.string.err_tip_shallow_angle)
                    DominantErrorSource.HAND_JITTER -> stringResource(R.string.err_tip_jitter)
                    DominantErrorSource.BALANCED -> stringResource(R.string.err_tip_optimal, scaleTag)
                }
                Text(
                    text = tip,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    color = if (accuracy.confidenceLevel == ConfidenceLevel.LOW_CAUTION) InstrumentAmber else TitaniumSlate,
                    modifier = Modifier
                        .padding(top = 3.dp)
                        .width(196.dp)
                )
            }
        }
    }
}

@Composable
private fun TactileShutterButton(
    activeMode: MeasurementMode,
    singlePhase: SinglePointPhase,
    twoPointPhase: TwoPointPhase,
    inclinometerFrozen: Boolean,
    countdownState: CaptureCountdownState,
    isStable: Boolean,
    onClick: () -> Unit
) {
    val isCounting = countdownState !is CaptureCountdownState.Idle
    val ringColor by animateColorAsState(
        targetValue = when {
            isCounting -> SignalOrange
            isStable -> OpticalLime
            else -> OpticalPaper.copy(alpha = 0.7f)
        },
        label = "shutterRing"
    )
    val scale by animateFloatAsState(
        targetValue = if (isCounting) 0.92f else 1.0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 350f),
        label = "shutterScale"
    )

    val actionLabel = when {
        isCounting -> stringResource(R.string.action_cancel)
        activeMode == MeasurementMode.INCLINOMETER ->
            if (inclinometerFrozen) stringResource(R.string.action_unfreeze_reading)
            else stringResource(R.string.action_freeze_reading)
        activeMode == MeasurementMode.SINGLE_POINT -> when (singlePhase) {
            is SinglePointPhase.AimingBase -> stringResource(R.string.action_lock_base)
            is SinglePointPhase.BaseLocked -> stringResource(R.string.action_lock_height)
            is SinglePointPhase.Completed -> stringResource(R.string.action_reset)
        }
        else -> when (twoPointPhase) {
            is TwoPointPhase.AimingRefBase -> stringResource(R.string.action_lock_plane)
            is TwoPointPhase.AimingPointA -> stringResource(R.string.action_lock_point_a)
            is TwoPointPhase.AimingPointB -> stringResource(R.string.action_lock_point_b)
            is TwoPointPhase.Completed -> stringResource(R.string.action_reset)
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .scale(scale)
                .testTag("hud_shutter_button")
                .clip(CircleShape)
                .background(CarbonVoid.copy(alpha = 0.75f))
                .border(2.5.dp, ringColor, CircleShape)
                .clickable(onClick = onClick)
                .padding(7.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(
                        when {
                            isCounting -> PrecisionCrimson
                            singlePhase is SinglePointPhase.BaseLocked -> OpticalLime
                            else -> SignalOrange
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isCounting) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                        tint = OpticalPaper,
                        modifier = Modifier.size(26.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .border(
                                1.5.dp,
                                if (singlePhase is SinglePointPhase.BaseLocked) CarbonVoid else OpticalPaper,
                                CircleShape
                            )
                    )
                }
            }
        }
        Text(
            text = actionLabel,
            style = TelemetryMicroStyle,
            color = OpticalPaper
        )
    }
}

@Composable
private fun ModeSegmentPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Box(
        modifier = Modifier
            .testTag(tag)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) SignalOrange else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = if (selected) OpticalPaper else TitaniumSlate
        )
    }
}

@Composable
private fun SubModePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Box(
        modifier = Modifier
            .testTag(tag)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) MilledControl else GlassCarbon)
            .border(0.75.dp, if (selected) SignalOrange else EngravedHairline, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = if (selected) SignalOrange else TitaniumSlate
        )
    }
}

@Composable
private fun FloatingActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    filled: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .testTag(tag)
            .clip(RoundedCornerShape(12.dp))
            .background(if (filled) accent else GlassCarbon)
            .border(0.9.dp, accent, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (filled) CarbonVoid else accent,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            fontSize = 12.sp,
            color = if (filled) CarbonVoid else OpticalPaper
        )
    }
}

@Composable
private fun shutterModeShortLabel(mode: ShutterTriggerMode): String = when (mode) {
    ShutterTriggerMode.AUTO_STABLE -> stringResource(R.string.shutter_auto)
    ShutterTriggerMode.DELAY_2S -> stringResource(R.string.shutter_2s)
    ShutterTriggerMode.DELAY_3S -> stringResource(R.string.shutter_3s)
    ShutterTriggerMode.DELAY_5S -> stringResource(R.string.shutter_5s)
    ShutterTriggerMode.INSTANT -> stringResource(R.string.shutter_instant)
}

@Composable
private fun buildCoachingMessage(
    activeMode: MeasurementMode,
    twoPointSubMode: TwoPointSubMode,
    singlePhase: SinglePointPhase,
    twoPointPhase: TwoPointPhase,
    countdownState: CaptureCountdownState,
    rollDeg: Double,
    postureText: String,
    unitSystem: com.example.domain.UnitSystem
): String {
    return when {
        countdownState is CaptureCountdownState.CountingDown && countdownState.isSamplingWindow ->
            stringResource(R.string.coach_sampling_quiet)
        countdownState is CaptureCountdownState.CountingDown ->
            stringResource(R.string.coach_counting_down, (countdownState.remainingMillis / 1000.0).coerceAtLeast(0.1))
        countdownState is CaptureCountdownState.WaitingSteady ->
            stringResource(R.string.coach_waiting_steady)
        activeMode != MeasurementMode.INCLINOMETER && abs(rollDeg) > 8.0 ->
            stringResource(R.string.coach_roll_warning, abs(rollDeg))
        activeMode == MeasurementMode.INCLINOMETER ->
            stringResource(R.string.coach_level_ready)
        activeMode == MeasurementMode.SINGLE_POINT -> when (singlePhase) {
            is SinglePointPhase.AimingBase -> stringResource(R.string.coach_single_aim_base, postureText)
            is SinglePointPhase.BaseLocked -> {
                val (dV, dU) = RangefinderMath.formatDistance(singlePhase.baseHorizontalDistMeters, unitSystem)
                stringResource(R.string.coach_single_live_height, "$dV$dU")
            }
            is SinglePointPhase.Completed -> stringResource(R.string.coach_single_done)
        }
        else -> when (twoPointPhase) {
            is TwoPointPhase.AimingRefBase -> stringResource(R.string.coach_two_facade_ref)
            is TwoPointPhase.AimingPointA -> {
                if (twoPointSubMode == TwoPointSubMode.VERTICAL_FACADE && twoPointPhase.refDistanceMeters != null) {
                    val (dV, dU) = RangefinderMath.formatDistance(twoPointPhase.refDistanceMeters, unitSystem)
                    stringResource(R.string.coach_two_facade_a, "$dV$dU")
                } else {
                    stringResource(R.string.coach_two_ground_a, postureText)
                }
            }
            is TwoPointPhase.AimingPointB -> {
                if (twoPointSubMode == TwoPointSubMode.VERTICAL_FACADE) {
                    stringResource(R.string.coach_two_facade_b)
                } else {
                    stringResource(R.string.coach_two_ground_b)
                }
            }
            is TwoPointPhase.Completed -> stringResource(R.string.coach_two_done)
        }
    }
}
