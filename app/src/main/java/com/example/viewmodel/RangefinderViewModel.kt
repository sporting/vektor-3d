package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.MeasurementRecordEntity
import com.example.data.MeasurementRepository
import com.example.data.PreferencesRepository
import com.example.data.VektorDatabase
import com.example.domain.AppLanguage
import com.example.domain.CameraIntrinsics
import com.example.domain.FreezeMeasureResult
import com.example.domain.LiveGroundReading
import com.example.domain.LiveHeightTracking
import com.example.domain.MeasurementMode
import com.example.domain.OrientationSample
import com.example.domain.PostureMode
import com.example.domain.RangefinderMath
import com.example.domain.ShutterTriggerMode
import com.example.domain.SinglePointResult
import com.example.domain.StabilityLevel
import com.example.domain.TwoPoint3DResult
import com.example.domain.TwoPointSubMode
import com.example.domain.UnitSystem
import com.example.domain.UserPreferences
import com.example.sensor.CameraIntrinsicsProvider
import com.example.sensor.SensorFusionEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface SinglePointPhase {
    data object AimingBase : SinglePointPhase
    data class BaseLocked(
        val baseHorizontalDistMeters: Double,
        val baseSlantDistMeters: Double,
        val basePitchDeg: Double,
        val baseYawDeg: Double
    ) : SinglePointPhase
    data class Completed(val result: SinglePointResult) : SinglePointPhase
}

sealed interface TwoPointPhase {
    data object AimingRefBase : TwoPointPhase
    data class AimingPointA(
        val refDistanceMeters: Double? = null,
        val refPitchDeg: Double? = null,
        val refYawDeg: Double? = null
    ) : TwoPointPhase
    data class AimingPointB(
        val refDistanceMeters: Double? = null,
        val refPitchDeg: Double? = null,
        val refYawDeg: Double? = null,
        val pitchADeg: Double,
        val yawADeg: Double
    ) : TwoPointPhase
    data class Completed(val result: TwoPoint3DResult) : TwoPointPhase
}

data class InclinometerUiState(
    val zeroPitchReferenceDeg: Double? = null,
    val isFrozen: Boolean = false,
    val frozenPitchDeg: Double = 0.0,
    val frozenRollDeg: Double = 0.0,
    val frozenAzimuthDeg: Double = 0.0
)

sealed interface CaptureCountdownState {
    data object Idle : CaptureCountdownState
    data class WaitingSteady(val steadyProgress: Float) : CaptureCountdownState
    data class CountingDown(
        val totalMillis: Long,
        val remainingMillis: Long,
        val isSamplingWindow: Boolean
    ) : CaptureCountdownState
}

data class FreezeSessionState(
    val bitmap: Bitmap?,
    val frozenSample: OrientationSample,
    val intrinsics: CameraIntrinsics,
    val isGroundSpanMode: Boolean = false,
    val pointA: Pair<Float, Float> = 0.50f to 0.72f,
    val pointB: Pair<Float, Float> = 0.50f to 0.28f,
    val result: FreezeMeasureResult? = null
)

data class CalibrationBusyState(
    val remainingSeconds: Double,
    val isSampling: Boolean
)

sealed interface HudEvent {
    data object LockHaptic : HudEvent
    data object InvalidAimDown : HudEvent
    data object InvalidCalibrationAngle : HudEvent
    data class ZeroCalibrated(val offsetDeg: Double) : HudEvent
    data class HeightCalibrated(val lensHeightMeters: Double) : HudEvent
    data object CalibrationReset : HudEvent
    data object RecordSaved : HudEvent
}

class RangefinderViewModel(application: Application) : AndroidViewModel(application) {

    private val database = VektorDatabase.getInstance(application)
    private val measurementRepo = MeasurementRepository(database.measurementDao())
    private val prefsRepo = PreferencesRepository(application)
    val sensorEngine = SensorFusionEngine(application)

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    val orientation: StateFlow<OrientationSample> = sensorEngine.orientation

    val records: StateFlow<List<MeasurementRecordEntity>> = measurementRepo.allRecords
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recordCount: StateFlow<Int> = measurementRepo.recordCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _activeMode = MutableStateFlow(MeasurementMode.SINGLE_POINT)
    val activeMode: StateFlow<MeasurementMode> = _activeMode.asStateFlow()

    private val _twoPointSubMode = MutableStateFlow(TwoPointSubMode.GROUND_PLANE)
    val twoPointSubMode: StateFlow<TwoPointSubMode> = _twoPointSubMode.asStateFlow()

    private val _singlePointPhase = MutableStateFlow<SinglePointPhase>(SinglePointPhase.AimingBase)
    val singlePointPhase: StateFlow<SinglePointPhase> = _singlePointPhase.asStateFlow()

    private val _twoPointPhase = MutableStateFlow<TwoPointPhase>(TwoPointPhase.AimingPointA())
    val twoPointPhase: StateFlow<TwoPointPhase> = _twoPointPhase.asStateFlow()

    private val _inclinometerState = MutableStateFlow(InclinometerUiState())
    val inclinometerState: StateFlow<InclinometerUiState> = _inclinometerState.asStateFlow()

    private val _countdownState = MutableStateFlow<CaptureCountdownState>(CaptureCountdownState.Idle)
    val countdownState: StateFlow<CaptureCountdownState> = _countdownState.asStateFlow()

    private val _zoomRatio = MutableStateFlow(1.0f)
    val zoomRatio: StateFlow<Float> = _zoomRatio.asStateFlow()

    private val _torchEnabled = MutableStateFlow(false)
    val torchEnabled: StateFlow<Boolean> = _torchEnabled.asStateFlow()

    private val _intrinsics = MutableStateFlow(
        CameraIntrinsicsProvider.loadRearCameraIntrinsics(application, 1.0f)
    )
    val intrinsics: StateFlow<CameraIntrinsics> = _intrinsics.asStateFlow()

    private val _freezeSession = MutableStateFlow<FreezeSessionState?>(null)
    val freezeSession: StateFlow<FreezeSessionState?> = _freezeSession.asStateFlow()

    private val _calibrationBusy = MutableStateFlow<CalibrationBusyState?>(null)
    val calibrationBusy: StateFlow<CalibrationBusyState?> = _calibrationBusy.asStateFlow()

    private val _events = MutableSharedFlow<HudEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<HudEvent> = _events.asSharedFlow()

    private var captureJob: Job? = null
    private var calibrationJob: Job? = null
    private var isLifecycleResumed: Boolean = false
    private var isUiOverlayPausingSensors: Boolean = false

    val liveGroundReading: StateFlow<LiveGroundReading?> = combine(
        orientation,
        preferences
    ) { sample, prefs ->
        RangefinderMath.computeLiveGroundReading(
            lensHeightMeters = prefs.effectiveLensHeightMeters,
            pitchDeg = sample.pitchDeg,
            jitterDeg = sample.stabilityJitterDeg,
            isHeightCalibrated = prefs.isHeightCalibrated,
            isZeroCalibrated = prefs.isZeroCalibrated,
            postureMode = prefs.postureMode
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val liveHeightTracking: StateFlow<LiveHeightTracking?> = combine(
        orientation,
        preferences,
        singlePointPhase
    ) { sample, prefs, phase ->
        if (phase is SinglePointPhase.BaseLocked) {
            RangefinderMath.computeLiveHeightTracking(
                baseHorizontalDistanceMeters = phase.baseHorizontalDistMeters,
                baseSlantDistanceMeters = phase.baseSlantDistMeters,
                basePitchDeg = phase.basePitchDeg,
                baseYawDeg = phase.baseYawDeg,
                livePitchDeg = sample.pitchDeg,
                liveYawDeg = sample.relativeYawDeg,
                lensHeightMeters = prefs.effectiveLensHeightMeters,
                jitterDeg = sample.stabilityJitterDeg,
                isHeightCalibrated = prefs.isHeightCalibrated,
                isZeroCalibrated = prefs.isZeroCalibrated,
                postureMode = prefs.postureMode
            )
        } else {
            null
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val liveTwoPointPreview: StateFlow<TwoPoint3DResult?> = combine(
        orientation,
        preferences,
        twoPointPhase,
        twoPointSubMode
    ) { sample, prefs, phase, subMode ->
        if (phase is TwoPointPhase.AimingPointB) {
            val lensH = prefs.effectiveLensHeightMeters
            if (subMode == TwoPointSubMode.GROUND_PLANE) {
                RangefinderMath.computeTwoPointGround(
                    lensHeightMeters = lensH,
                    pitchADeg = phase.pitchADeg,
                    yawADeg = phase.yawADeg,
                    pitchBDeg = sample.pitchDeg,
                    yawBDeg = sample.relativeYawDeg,
                    jitterDeg = sample.stabilityJitterDeg,
                    isHeightCalibrated = prefs.isHeightCalibrated,
                    isZeroCalibrated = prefs.isZeroCalibrated,
                    postureMode = prefs.postureMode
                )
            } else {
                val refD = phase.refDistanceMeters ?: return@combine null
                val refP = phase.refPitchDeg ?: -20.0
                val refY = phase.refYawDeg ?: phase.yawADeg
                RangefinderMath.computeTwoPointFacade(
                    lensHeightMeters = lensH,
                    refDistanceMeters = refD,
                    refPitchDeg = refP,
                    refYawDeg = refY,
                    pitchADeg = phase.pitchADeg,
                    yawADeg = phase.yawADeg,
                    pitchBDeg = sample.pitchDeg,
                    yawBDeg = sample.relativeYawDeg,
                    jitterDeg = sample.stabilityJitterDeg,
                    isHeightCalibrated = prefs.isHeightCalibrated,
                    isZeroCalibrated = prefs.isZeroCalibrated,
                    postureMode = prefs.postureMode
                )
            }
        } else {
            null
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    init {
        viewModelScope.launch {
            preferences.collect { prefs ->
                sensorEngine.setPitchZeroOffset(prefs.pitchZeroOffsetDeg)
                recomputeFreezeIfActive(prefs)
            }
        }
    }

    private fun syncSensorRunningState() {
        val shouldRun = isLifecycleResumed && !isUiOverlayPausingSensors && _freezeSession.value == null
        if (shouldRun) {
            sensorEngine.start()
        } else {
            sensorEngine.stop()
        }
    }

    fun startSensors() {
        isLifecycleResumed = true
        syncSensorRunningState()
    }

    fun stopSensors() {
        isLifecycleResumed = false
        cancelPendingCapture()
        syncSensorRunningState()
    }

    fun setUiOverlayPausingSensors(paused: Boolean) {
        if (isUiOverlayPausingSensors == paused) return
        isUiOverlayPausingSensors = paused
        syncSensorRunningState()
    }

    override fun onCleared() {
        super.onCleared()
        sensorEngine.stop()
    }

    fun selectMode(mode: MeasurementMode) {
        if (_activeMode.value == mode) return
        cancelPendingCapture()
        _activeMode.value = mode
        sensorEngine.setCompassNeeded(mode == MeasurementMode.INCLINOMETER)
        resetCurrentMeasurement()
    }

    fun selectTwoPointSubMode(subMode: TwoPointSubMode) {
        if (_twoPointSubMode.value == subMode) return
        cancelPendingCapture()
        _twoPointSubMode.value = subMode
        _twoPointPhase.value = when (subMode) {
            TwoPointSubMode.GROUND_PLANE -> TwoPointPhase.AimingPointA()
            TwoPointSubMode.VERTICAL_FACADE -> TwoPointPhase.AimingRefBase
        }
    }

    fun cycleZoom() {
        val next = when (_zoomRatio.value) {
            1.0f -> 2.0f
            2.0f -> 4.0f
            else -> 1.0f
        }
        _zoomRatio.value = next
        _intrinsics.value = _intrinsics.value.copy(zoomRatio = next)
    }

    fun toggleTorch() {
        _torchEnabled.value = !_torchEnabled.value
    }

    fun cycleShutterTriggerMode() {
        val next = preferences.value.shutterTriggerMode.next()
        viewModelScope.launch { prefsRepo.updateShutterTriggerMode(next) }
    }

    fun setShutterTriggerMode(mode: ShutterTriggerMode) {
        viewModelScope.launch { prefsRepo.updateShutterTriggerMode(mode) }
    }

    fun resetCurrentMeasurement() {
        cancelPendingCapture()
        _singlePointPhase.value = SinglePointPhase.AimingBase
        _twoPointPhase.value = when (_twoPointSubMode.value) {
            TwoPointSubMode.GROUND_PLANE -> TwoPointPhase.AimingPointA()
            TwoPointSubMode.VERTICAL_FACADE -> TwoPointPhase.AimingRefBase
        }
        _inclinometerState.value = _inclinometerState.value.copy(isFrozen = false)
    }

    fun cancelPendingCapture() {
        captureJob?.cancel()
        captureJob = null
        _countdownState.value = CaptureCountdownState.Idle
    }

    /**
     * Triggers anti-shake capture (AUTO steady-wait, 2s/3s/5s countdown, or 0s instant)
     * with a strictly vibration-free final 400ms quiet burst trimmed-mean sampling window.
     */
    fun triggerPrimaryShutter() {
        if (_countdownState.value !is CaptureCountdownState.Idle) {
            cancelPendingCapture()
            return
        }
        if (_activeMode.value == MeasurementMode.INCLINOMETER) {
            toggleInclinometerFreeze()
            return
        }
        if ((_activeMode.value == MeasurementMode.SINGLE_POINT && _singlePointPhase.value is SinglePointPhase.Completed) ||
            (_activeMode.value == MeasurementMode.TWO_POINT_3D && _twoPointPhase.value is TwoPointPhase.Completed)
        ) {
            resetCurrentMeasurement()
            return
        }

        val triggerMode = preferences.value.shutterTriggerMode
        runAntiShakeCapture(triggerMode) { stabilizedSample ->
            commitCapturedSample(stabilizedSample)
        }
    }

    /**
     * Captures a single stabilized frame + Camera2 pinhole intrinsics for Freeze & Drag 3D measurement.
     */
    fun triggerFreezeCapture(bitmapProvider: () -> Bitmap?) {
        if (_countdownState.value !is CaptureCountdownState.Idle) {
            cancelPendingCapture()
            return
        }
        val triggerMode = preferences.value.shutterTriggerMode
        runAntiShakeCapture(triggerMode) { stabilizedSample ->
            val bmp = bitmapProvider()
            val curIntrinsics = _intrinsics.value
            val prefs = preferences.value
            val isGround = _activeMode.value == MeasurementMode.TWO_POINT_3D &&
                _twoPointSubMode.value == TwoPointSubMode.GROUND_PLANE
            val defaultA = if (isGround) 0.28f to 0.66f else 0.50f to 0.72f
            val defaultB = if (isGround) 0.72f to 0.66f else 0.50f to 0.28f
            val res = RangefinderMath.computeFreezeMeasurement(
                uA = defaultA.first.toDouble(),
                vA = defaultA.second.toDouble(),
                uB = defaultB.first.toDouble(),
                vB = defaultB.second.toDouble(),
                isGroundSpanMode = isGround,
                lensHeightMeters = prefs.effectiveLensHeightMeters,
                intrinsics = curIntrinsics,
                sample = stabilizedSample,
                pitchZeroOffsetDeg = prefs.pitchZeroOffsetDeg,
                isHeightCalibrated = prefs.isHeightCalibrated,
                isZeroCalibrated = prefs.isZeroCalibrated,
                postureMode = prefs.postureMode
            )
            _freezeSession.value = FreezeSessionState(
                bitmap = bmp,
                frozenSample = stabilizedSample,
                intrinsics = curIntrinsics,
                isGroundSpanMode = isGround,
                pointA = defaultA,
                pointB = defaultB,
                result = res
            )
            syncSensorRunningState()
            _events.tryEmit(HudEvent.LockHaptic)
        }
    }

    fun updateFreezePoints(pointA: Pair<Float, Float>, pointB: Pair<Float, Float>) {
        val current = _freezeSession.value ?: return
        val clampedA = pointA.first.coerceIn(0.05f, 0.95f) to pointA.second.coerceIn(0.06f, 0.94f)
        val clampedB = pointB.first.coerceIn(0.05f, 0.95f) to pointB.second.coerceIn(0.06f, 0.94f)
        val prefs = preferences.value
        val res = RangefinderMath.computeFreezeMeasurement(
            uA = clampedA.first.toDouble(),
            vA = clampedA.second.toDouble(),
            uB = clampedB.first.toDouble(),
            vB = clampedB.second.toDouble(),
            isGroundSpanMode = current.isGroundSpanMode,
            lensHeightMeters = prefs.effectiveLensHeightMeters,
            intrinsics = current.intrinsics,
            sample = current.frozenSample,
            pitchZeroOffsetDeg = prefs.pitchZeroOffsetDeg,
            isHeightCalibrated = prefs.isHeightCalibrated,
            isZeroCalibrated = prefs.isZeroCalibrated,
            postureMode = prefs.postureMode
        )
        _freezeSession.value = current.copy(pointA = clampedA, pointB = clampedB, result = res)
    }

    fun setFreezeGroundMode(isGround: Boolean) {
        val current = _freezeSession.value ?: return
        val prefs = preferences.value
        val res = RangefinderMath.computeFreezeMeasurement(
            uA = current.pointA.first.toDouble(),
            vA = current.pointA.second.toDouble(),
            uB = current.pointB.first.toDouble(),
            vB = current.pointB.second.toDouble(),
            isGroundSpanMode = isGround,
            lensHeightMeters = prefs.effectiveLensHeightMeters,
            intrinsics = current.intrinsics,
            sample = current.frozenSample,
            pitchZeroOffsetDeg = prefs.pitchZeroOffsetDeg,
            isHeightCalibrated = prefs.isHeightCalibrated,
            isZeroCalibrated = prefs.isZeroCalibrated,
            postureMode = prefs.postureMode
        )
        _freezeSession.value = current.copy(isGroundSpanMode = isGround, result = res)
    }

    fun closeFreezeSession() {
        _freezeSession.value = null
        syncSensorRunningState()
    }

    private fun recomputeFreezeIfActive(prefs: UserPreferences) {
        val current = _freezeSession.value ?: return
        val res = RangefinderMath.computeFreezeMeasurement(
            uA = current.pointA.first.toDouble(),
            vA = current.pointA.second.toDouble(),
            uB = current.pointB.first.toDouble(),
            vB = current.pointB.second.toDouble(),
            isGroundSpanMode = current.isGroundSpanMode,
            lensHeightMeters = prefs.effectiveLensHeightMeters,
            intrinsics = current.intrinsics,
            sample = current.frozenSample,
            pitchZeroOffsetDeg = prefs.pitchZeroOffsetDeg,
            isHeightCalibrated = prefs.isHeightCalibrated,
            isZeroCalibrated = prefs.isZeroCalibrated,
            postureMode = prefs.postureMode
        )
        _freezeSession.value = current.copy(result = res)
    }

    private fun runAntiShakeCapture(
        triggerMode: ShutterTriggerMode,
        onStabilizedSample: (OrientationSample) -> Unit
    ) {
        captureJob?.cancel()
        captureJob = viewModelScope.launch {
            try {
                when (triggerMode) {
                    ShutterTriggerMode.INSTANT -> {
                        val avg = RangefinderMath.trimmedMeanOrientation(sensorEngine.getRecentSamples(8))
                        onStabilizedSample(avg)
                    }
                    ShutterTriggerMode.AUTO_STABLE -> {
                        // Brief 350ms settle after finger lifts off screen
                        delay(350L)
                        var steadyMillis = 0L
                        var elapsedTotal = 0L
                        val requiredSteadyMs = 400L
                        val maxWaitMs = 5000L
                        while (steadyMillis < requiredSteadyMs && elapsedTotal < maxWaitMs) {
                            val current = orientation.value
                            if (current.stabilityLevel == StabilityLevel.STABLE || !current.hasHardwareSensor) {
                                steadyMillis += 50L
                            } else {
                                steadyMillis = (steadyMillis - 80L).coerceAtLeast(0L)
                            }
                            _countdownState.value = CaptureCountdownState.WaitingSteady(
                                steadyProgress = (steadyMillis.toFloat() / requiredSteadyMs).coerceIn(0f, 1f)
                            )
                            delay(50L)
                            elapsedTotal += 50L
                        }
                        // Quiet sampling burst (400ms, ZERO motor vibration!)
                        val burst = collectQuietBurst(400L)
                        val avg = RangefinderMath.trimmedMeanOrientation(burst)
                        _countdownState.value = CaptureCountdownState.Idle
                        onStabilizedSample(avg)
                    }
                    else -> {
                        val totalMs = triggerMode.delaySeconds * 1000L
                        val samplingWindowMs = 400L
                        var remaining = totalMs
                        val burst = mutableListOf<OrientationSample>()
                        while (remaining > 0L) {
                            val inSampling = remaining <= samplingWindowMs
                            _countdownState.value = CaptureCountdownState.CountingDown(
                                totalMillis = totalMs,
                                remainingMillis = remaining,
                                isSamplingWindow = inSampling
                            )
                            if (inSampling) {
                                burst.add(orientation.value)
                            }
                            delay(50L)
                            remaining -= 50L
                        }
                        if (burst.isEmpty()) burst.addAll(sensorEngine.getRecentSamples(10))
                        val avg = RangefinderMath.trimmedMeanOrientation(burst)
                        _countdownState.value = CaptureCountdownState.Idle
                        onStabilizedSample(avg)
                    }
                }
            } finally {
                _countdownState.value = CaptureCountdownState.Idle
            }
        }
    }

    private suspend fun collectQuietBurst(durationMs: Long): List<OrientationSample> {
        val samples = mutableListOf<OrientationSample>()
        var elapsed = 0L
        while (elapsed < durationMs) {
            _countdownState.value = CaptureCountdownState.CountingDown(
                totalMillis = durationMs,
                remainingMillis = (durationMs - elapsed).coerceAtLeast(0L),
                isSamplingWindow = true
            )
            samples.add(orientation.value)
            delay(40L)
            elapsed += 40L
        }
        return if (samples.isEmpty()) sensorEngine.getRecentSamples(10) else samples
    }

    private fun commitCapturedSample(sample: OrientationSample) {
        val prefs = preferences.value
        val lensH = prefs.effectiveLensHeightMeters

        when (_activeMode.value) {
            MeasurementMode.SINGLE_POINT -> {
                when (val phase = _singlePointPhase.value) {
                    is SinglePointPhase.AimingBase -> {
                        val ground = RangefinderMath.computeGroundDistance(lensH, sample.pitchDeg)
                        if (ground == null) {
                            _events.tryEmit(HudEvent.InvalidAimDown)
                            return
                        }
                        _singlePointPhase.value = SinglePointPhase.BaseLocked(
                            baseHorizontalDistMeters = ground.first,
                            baseSlantDistMeters = ground.second,
                            basePitchDeg = sample.pitchDeg,
                            baseYawDeg = sample.relativeYawDeg
                        )
                        _events.tryEmit(HudEvent.LockHaptic)
                    }
                    is SinglePointPhase.BaseLocked -> {
                        val result = RangefinderMath.computeSinglePointResult(
                            baseHorizontalDistanceMeters = phase.baseHorizontalDistMeters,
                            baseSlantDistanceMeters = phase.baseSlantDistMeters,
                            basePitchDeg = phase.basePitchDeg,
                            baseYawDeg = phase.baseYawDeg,
                            topPitchDeg = sample.pitchDeg,
                            topYawDeg = sample.relativeYawDeg,
                            lensHeightMeters = lensH,
                            jitterDeg = sample.stabilityJitterDeg,
                            isHeightCalibrated = prefs.isHeightCalibrated,
                            isZeroCalibrated = prefs.isZeroCalibrated,
                            postureMode = prefs.postureMode
                        )
                        _singlePointPhase.value = SinglePointPhase.Completed(result)
                        _events.tryEmit(HudEvent.LockHaptic)
                    }
                    is SinglePointPhase.Completed -> Unit
                }
            }

            MeasurementMode.TWO_POINT_3D -> {
                when (val phase = _twoPointPhase.value) {
                    is TwoPointPhase.AimingRefBase -> {
                        val ground = RangefinderMath.computeGroundDistance(lensH, sample.pitchDeg)
                        if (ground == null) {
                            _events.tryEmit(HudEvent.InvalidAimDown)
                            return
                        }
                        _twoPointPhase.value = TwoPointPhase.AimingPointA(
                            refDistanceMeters = ground.first,
                            refPitchDeg = sample.pitchDeg,
                            refYawDeg = sample.relativeYawDeg
                        )
                        _events.tryEmit(HudEvent.LockHaptic)
                    }
                    is TwoPointPhase.AimingPointA -> {
                        if (_twoPointSubMode.value == TwoPointSubMode.GROUND_PLANE &&
                            RangefinderMath.computeGroundDistance(lensH, sample.pitchDeg) == null
                        ) {
                            _events.tryEmit(HudEvent.InvalidAimDown)
                            return
                        }
                        _twoPointPhase.value = TwoPointPhase.AimingPointB(
                            refDistanceMeters = phase.refDistanceMeters,
                            refPitchDeg = phase.refPitchDeg,
                            refYawDeg = phase.refYawDeg,
                            pitchADeg = sample.pitchDeg,
                            yawADeg = sample.relativeYawDeg
                        )
                        _events.tryEmit(HudEvent.LockHaptic)
                    }
                    is TwoPointPhase.AimingPointB -> {
                        val res = if (_twoPointSubMode.value == TwoPointSubMode.GROUND_PLANE) {
                            RangefinderMath.computeTwoPointGround(
                                lensHeightMeters = lensH,
                                pitchADeg = phase.pitchADeg,
                                yawADeg = phase.yawADeg,
                                pitchBDeg = sample.pitchDeg,
                                yawBDeg = sample.relativeYawDeg,
                                jitterDeg = sample.stabilityJitterDeg,
                                isHeightCalibrated = prefs.isHeightCalibrated,
                                isZeroCalibrated = prefs.isZeroCalibrated,
                                postureMode = prefs.postureMode
                            )
                        } else {
                            val refD = phase.refDistanceMeters ?: return
                            val refP = phase.refPitchDeg ?: -20.0
                            val refY = phase.refYawDeg ?: phase.yawADeg
                            RangefinderMath.computeTwoPointFacade(
                                lensHeightMeters = lensH,
                                refDistanceMeters = refD,
                                refPitchDeg = refP,
                                refYawDeg = refY,
                                pitchADeg = phase.pitchADeg,
                                yawADeg = phase.yawADeg,
                                pitchBDeg = sample.pitchDeg,
                                yawBDeg = sample.relativeYawDeg,
                                jitterDeg = sample.stabilityJitterDeg,
                                isHeightCalibrated = prefs.isHeightCalibrated,
                                isZeroCalibrated = prefs.isZeroCalibrated,
                                postureMode = prefs.postureMode
                            )
                        }
                        if (res == null) {
                            _events.tryEmit(HudEvent.InvalidAimDown)
                            return
                        }
                        _twoPointPhase.value = TwoPointPhase.Completed(res)
                        _events.tryEmit(HudEvent.LockHaptic)
                    }
                    is TwoPointPhase.Completed -> Unit
                }
            }

            MeasurementMode.INCLINOMETER -> Unit
        }
    }

    // --- Inclinometer Controls ---
    fun toggleInclinometerFreeze() {
        val current = _inclinometerState.value
        val sample = orientation.value
        if (current.isFrozen) {
            _inclinometerState.value = current.copy(isFrozen = false)
        } else {
            _inclinometerState.value = current.copy(
                isFrozen = true,
                frozenPitchDeg = sample.pitchDeg,
                frozenRollDeg = sample.rollDeg,
                frozenAzimuthDeg = sample.azimuthDeg
            )
            _events.tryEmit(HudEvent.LockHaptic)
        }
    }

    fun toggleInclinometerZeroReference() {
        val current = _inclinometerState.value
        val sample = orientation.value
        if (current.zeroPitchReferenceDeg != null) {
            _inclinometerState.value = current.copy(zeroPitchReferenceDeg = null)
        } else {
            val pitch = if (current.isFrozen) current.frozenPitchDeg else sample.pitchDeg
            _inclinometerState.value = current.copy(zeroPitchReferenceDeg = pitch)
            _events.tryEmit(HudEvent.LockHaptic)
        }
    }

    // --- Posture & Preferences ---
    fun updateUserHeightCm(cm: Int) {
        viewModelScope.launch { prefsRepo.updateUserHeightCm(cm) }
    }

    fun updatePostureMode(mode: PostureMode) {
        viewModelScope.launch { prefsRepo.updatePostureMode(mode) }
    }

    fun updateCustomLensHeight(meters: Double) {
        viewModelScope.launch { prefsRepo.updateCustomLensHeight(meters, calibrated = false) }
    }

    fun updateUnitSystem(unit: UnitSystem) {
        viewModelScope.launch { prefsRepo.updateUnitSystem(unit) }
    }

    fun updateAppLanguage(language: AppLanguage) {
        viewModelScope.launch { prefsRepo.updateAppLanguage(language) }
    }

    fun markPostureGuideSeen() {
        viewModelScope.launch { prefsRepo.markPostureGuideSeen() }
    }

    // --- Anti-Shake Calibrations (1.5s hands-off delay + 0.5s quiet burst average) ---
    fun runZeroLevelCalibration() {
        if (_calibrationBusy.value != null) return
        calibrationJob?.cancel()
        calibrationJob = viewModelScope.launch {
            try {
                runCalibrationCountdown(1500L)
                val samples = collectCalibrationSamples(500L)
                val rawOffset = RangefinderMath.trimmedMean(
                    samples.map { it.pitchDeg + preferences.value.pitchZeroOffsetDeg }
                )
                prefsRepo.updatePitchZeroOffset(rawOffset, calibrated = true)
                _events.tryEmit(HudEvent.ZeroCalibrated(rawOffset))
                _events.tryEmit(HudEvent.LockHaptic)
            } finally {
                _calibrationBusy.value = null
            }
        }
    }

    fun runKnownDistanceCalibration(knownDistanceMeters: Double) {
        if (_calibrationBusy.value != null) return
        calibrationJob?.cancel()
        calibrationJob = viewModelScope.launch {
            try {
                runCalibrationCountdown(1500L)
                val samples = collectCalibrationSamples(500L)
                val avgPitch = RangefinderMath.trimmedMean(samples.map { it.pitchDeg })
                val solvedHeight = RangefinderMath.solveLensHeightFromKnownDistance(
                    knownDistanceMeters = knownDistanceMeters,
                    measuredPitchDeg = avgPitch
                )
                if (solvedHeight == null) {
                    _events.tryEmit(HudEvent.InvalidCalibrationAngle)
                } else {
                    prefsRepo.updateCustomLensHeight(solvedHeight, calibrated = true)
                    _events.tryEmit(HudEvent.HeightCalibrated(solvedHeight))
                    _events.tryEmit(HudEvent.LockHaptic)
                }
            } finally {
                _calibrationBusy.value = null
            }
        }
    }

    fun resetCalibration() {
        viewModelScope.launch {
            prefsRepo.resetCalibration()
            _events.tryEmit(HudEvent.CalibrationReset)
        }
    }

    private suspend fun runCalibrationCountdown(totalMs: Long) {
        var rem = totalMs
        while (rem > 0L) {
            _calibrationBusy.value = CalibrationBusyState(rem / 1000.0, isSampling = false)
            delay(50L)
            rem -= 50L
        }
    }

    private suspend fun collectCalibrationSamples(durationMs: Long): List<OrientationSample> {
        val list = mutableListOf<OrientationSample>()
        var elapsed = 0L
        while (elapsed < durationMs) {
            _calibrationBusy.value = CalibrationBusyState(0.0, isSampling = true)
            list.add(orientation.value)
            delay(40L)
            elapsed += 40L
        }
        return if (list.isEmpty()) sensorEngine.getRecentSamples(12) else list
    }

    // --- Offline Room Persistence ---
    fun saveCurrentMeasurement(title: String, note: String) {
        val prefs = preferences.value
        val lensH = prefs.effectiveLensHeightMeters
        val posture = prefs.postureMode.name

        val entity: MeasurementRecordEntity? = when {
            _freezeSession.value?.result != null -> {
                val freeze = _freezeSession.value!!
                val res = freeze.result!!
                MeasurementRecordEntity(
                    mode = if (res.isGroundSpanMode) "FREEZE_GROUND" else "FREEZE_HEIGHT",
                    title = title,
                    note = note,
                    primaryValueMeters = if (res.isGroundSpanMode) res.span3DMeters else res.objectHeightMeters,
                    horizontalDistanceMeters = res.horizontalDistanceMeters,
                    slantDistanceMeters = res.slantDistanceMeters,
                    objectHeightMeters = res.objectHeightMeters,
                    lateralWidthMeters = res.lateralWidthMeters,
                    errorMarginMeters = res.accuracy.absoluteErrorMeters,
                    errorPercent = res.accuracy.relativeErrorPercent,
                    confidenceLevel = res.accuracy.confidenceLevel.name,
                    lensHeightMeters = lensH,
                    postureMode = posture
                )
            }
            _activeMode.value == MeasurementMode.SINGLE_POINT -> {
                when (val phase = _singlePointPhase.value) {
                    is SinglePointPhase.Completed -> {
                        val r = phase.result
                        MeasurementRecordEntity(
                            mode = "SINGLE_POINT",
                            title = title,
                            note = note,
                            primaryValueMeters = r.objectHeightMeters,
                            primaryAngleDeg = r.totalVerticalAngleDeg,
                            horizontalDistanceMeters = r.horizontalDistanceMeters,
                            slantDistanceMeters = r.slantDistanceMeters,
                            objectHeightMeters = r.objectHeightMeters,
                            lateralWidthMeters = r.lateralOffsetMeters,
                            errorMarginMeters = r.heightAccuracy.absoluteErrorMeters,
                            errorPercent = r.heightAccuracy.relativeErrorPercent,
                            confidenceLevel = r.heightAccuracy.confidenceLevel.name,
                            lensHeightMeters = lensH,
                            postureMode = posture
                        )
                    }
                    is SinglePointPhase.BaseLocked -> {
                        val live = liveHeightTracking.value
                        if (live != null) {
                            MeasurementRecordEntity(
                                mode = "SINGLE_POINT",
                                title = title,
                                note = note,
                                primaryValueMeters = live.liveHeightMeters,
                                horizontalDistanceMeters = live.baseHorizontalDistanceMeters,
                                slantDistanceMeters = live.baseSlantDistanceMeters,
                                objectHeightMeters = live.liveHeightMeters,
                                lateralWidthMeters = live.liveLateralOffsetMeters,
                                errorMarginMeters = live.heightAccuracy.absoluteErrorMeters,
                                errorPercent = live.heightAccuracy.relativeErrorPercent,
                                confidenceLevel = live.heightAccuracy.confidenceLevel.name,
                                lensHeightMeters = lensH,
                                postureMode = posture
                            )
                        } else null
                    }
                    else -> null
                }
            }
            _activeMode.value == MeasurementMode.TWO_POINT_3D -> {
                val phase = _twoPointPhase.value
                if (phase is TwoPointPhase.Completed) {
                    val r = phase.result
                    MeasurementRecordEntity(
                        mode = if (r.subMode == TwoPointSubMode.GROUND_PLANE) "TWO_POINT_GROUND" else "TWO_POINT_FACADE",
                        title = title,
                        note = note,
                        primaryValueMeters = r.distance3DMeters,
                        primaryAngleDeg = r.yawDeltaDeg,
                        horizontalDistanceMeters = r.pointADistanceMeters,
                        lateralWidthMeters = r.horizontalWidthMeters,
                        verticalDeltaMeters = r.verticalDeltaMeters,
                        errorMarginMeters = r.accuracy.absoluteErrorMeters,
                        errorPercent = r.accuracy.relativeErrorPercent,
                        confidenceLevel = r.accuracy.confidenceLevel.name,
                        lensHeightMeters = lensH,
                        postureMode = posture
                    )
                } else null
            }
            _activeMode.value == MeasurementMode.INCLINOMETER -> {
                val inc = _inclinometerState.value
                val sample = orientation.value
                val p = if (inc.isFrozen) inc.frozenPitchDeg else sample.pitchDeg
                val relP = inc.zeroPitchReferenceDeg?.let { p - it } ?: p
                val r = if (inc.isFrozen) inc.frozenRollDeg else sample.rollDeg
                MeasurementRecordEntity(
                    mode = "INCLINOMETER",
                    title = title,
                    note = note,
                    primaryValueMeters = 0.0,
                    primaryAngleDeg = relP,
                    verticalDeltaMeters = r,
                    horizontalDistanceMeters = RangefinderMath.pitchToSlopePercent(relP),
                    errorMarginMeters = 0.0,
                    errorPercent = 0.0,
                    confidenceLevel = "HIGH",
                    lensHeightMeters = lensH,
                    postureMode = posture
                )
            }
            else -> null
        }

        if (entity != null) {
            viewModelScope.launch {
                measurementRepo.insert(entity)
                _events.tryEmit(HudEvent.RecordSaved)
            }
        }
    }

    fun updateRecordNote(record: MeasurementRecordEntity, newTitle: String, newNote: String) {
        viewModelScope.launch {
            measurementRepo.update(record.copy(title = newTitle, note = newNote))
        }
    }

    fun deleteRecord(id: Long) {
        viewModelScope.launch { measurementRepo.deleteById(id) }
    }
}
