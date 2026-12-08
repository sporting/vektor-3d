package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.MeasurementRecordEntity
import com.example.domain.RangefinderMath
import com.example.domain.UnitSystem
import com.example.ui.theme.AnodizedSurface
import com.example.ui.theme.CarbonVoid
import com.example.ui.theme.EngravedHairline
import com.example.ui.theme.EtchedMuted
import com.example.ui.theme.InstrumentAmber
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MilledControl
import com.example.ui.theme.OpticalLime
import com.example.ui.theme.OpticalPaper
import com.example.ui.theme.PrecisionCrimson
import com.example.ui.theme.SignalOrange
import com.example.ui.theme.TelemetryMicroStyle
import com.example.ui.theme.TitaniumSlate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Offline Swiss Technical Grid Measurement Vault (Room-backed).
 */
@Composable
fun HistoryVaultScreen(
    records: List<MeasurementRecordEntity>,
    unitSystem: UnitSystem,
    onUpdateRecord: (MeasurementRecordEntity, String, String) -> Unit,
    onDeleteRecord: (Long) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var filterIndex by remember { mutableIntStateOf(0) } // 0=All, 1=Height, 2=3D Span, 3=Angle
    var editingRecord by remember { mutableStateOf<MeasurementRecordEntity?>(null) }
    val context = LocalContext.current

    val filtered = remember(records, filterIndex) {
        when (filterIndex) {
            1 -> records.filter { it.mode == "SINGLE_POINT" || it.mode == "FREEZE_HEIGHT" }
            2 -> records.filter { it.mode == "TWO_POINT_GROUND" || it.mode == "TWO_POINT_FACADE" || it.mode == "FREEZE_GROUND" }
            3 -> records.filter { it.mode == "INCLINOMETER" }
            else -> records
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CarbonVoid)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("history_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = OpticalPaper
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.history_title),
                    fontSize = 20.sp,
                    color = OpticalPaper
                )
            }

            Box(
                modifier = Modifier
                    .background(MilledControl, RoundedCornerShape(8.dp))
                    .border(0.75.dp, EngravedHairline, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "${filtered.size} REC",
                    style = TelemetryMicroStyle,
                    color = OpticalLime
                )
            }
        }

        // Filter Pills
        val filters = listOf(
            stringResource(R.string.history_filter_all),
            stringResource(R.string.history_filter_height),
            stringResource(R.string.history_filter_3d),
            stringResource(R.string.history_filter_level)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 12.dp)
        ) {
            items(filters.indices.toList()) { idx ->
                val selected = filterIndex == idx
                Box(
                    modifier = Modifier
                        .testTag("history_filter_$idx")
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) SignalOrange else AnodizedSurface)
                        .border(
                            0.75.dp,
                            if (selected) SignalOrange else EngravedHairline,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { filterIndex = idx }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = filters[idx],
                        fontSize = 12.sp,
                        color = if (selected) OpticalPaper else TitaniumSlate
                    )
                }
            }
        }

        HorizontalDivider(color = EngravedHairline, thickness = 0.75.dp)

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Straighten,
                        contentDescription = null,
                        tint = EtchedMuted,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = stringResource(R.string.history_empty_title),
                        fontSize = 17.sp,
                        color = OpticalPaper
                    )
                    Text(
                        text = stringResource(R.string.history_empty_desc),
                        fontSize = 13.sp,
                        color = TitaniumSlate,
                        lineHeight = 19.sp
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filtered, key = { it.id }) { record ->
                    SwissRecordCard(
                        record = record,
                        unitSystem = unitSystem,
                        onEdit = { editingRecord = record },
                        onShare = {
                            val summary = buildShareSummary(
                                header = context.getString(R.string.history_share_header),
                                record = record,
                                unitSystem = unitSystem
                            )
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, summary)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, record.title))
                        },
                        onDelete = { onDeleteRecord(record.id) }
                    )
                }
            }
        }
    }

    editingRecord?.let { rec ->
        var titleText by remember(rec.id) { mutableStateOf(rec.title) }
        var noteText by remember(rec.id) { mutableStateOf(rec.note) }
        AlertDialog(
            onDismissRequest = { editingRecord = null },
            containerColor = AnodizedSurface,
            titleContentColor = OpticalPaper,
            textContentColor = OpticalPaper,
            title = { Text(stringResource(R.string.history_edit_note)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = titleText,
                        onValueChange = { titleText = it },
                        label = { Text(stringResource(R.string.save_field_title)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text(stringResource(R.string.save_field_note)) },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateRecord(rec, titleText.ifBlank { rec.title }, noteText)
                        editingRecord = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SignalOrange)
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { editingRecord = null }) {
                    Text(stringResource(R.string.action_cancel), color = TitaniumSlate)
                }
            }
        )
    }
}

@Composable
private fun SwissRecordCard(
    record: MeasurementRecordEntity,
    unitSystem: UnitSystem,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val timeStr = remember(record.timestampMillis) {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(record.timestampMillis))
    }
    val isAngle = record.mode == "INCLINOMETER"
    val (heroVal, heroUnit) = if (isAngle) {
        String.format(Locale.US, "%+.1f", record.primaryAngleDeg) to "°"
    } else {
        RangefinderMath.formatDistance(record.primaryValueMeters, unitSystem)
    }
    val confColor = when (record.confidenceLevel) {
        "HIGH" -> OpticalLime
        "ACCEPTABLE" -> InstrumentAmber
        else -> PrecisionCrimson
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_card_${record.id}")
            .background(AnodizedSurface, RoundedCornerShape(16.dp))
            .border(0.75.dp, EngravedHairline, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header: Mode micro tag + Title + Timestamp
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .background(SignalOrange.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = recordModeTag(record.mode),
                        style = TelemetryMicroStyle,
                        color = SignalOrange
                    )
                }
                Text(
                    text = record.title,
                    fontSize = 15.sp,
                    color = OpticalPaper,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(text = timeStr, style = TelemetryMicroStyle, color = EtchedMuted)
        }

        // Swiss Grid Body: Left Hero Readout | Vertical Hairline | Right 3D Specs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(0.95f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = heroVal,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 30.sp,
                        color = OpticalPaper
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = heroUnit,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 14.sp,
                        color = OpticalLime,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                if (!isAngle && record.errorMarginMeters > 0.0) {
                    val errStr = RangefinderMath.formatErrorMargin(record.errorMarginMeters, unitSystem)
                    Text(
                        text = "$errStr · ${String.format(Locale.US, "%.1f%%", record.errorPercent)}",
                        style = TelemetryMicroStyle,
                        color = confColor
                    )
                }
            }

            Box(
                modifier = Modifier
                    .width(0.75.dp)
                    .fillMaxHeight()
                    .background(EngravedHairline)
            )

            Column(
                modifier = Modifier.weight(1.15f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (isAngle) {
                    SpecLine(
                        stringResource(R.string.label_roll),
                        String.format(Locale.US, "%+.1f°", record.verticalDeltaMeters)
                    )
                    SpecLine(
                        stringResource(R.string.label_slope),
                        String.format(Locale.US, "%.1f%%", record.horizontalDistanceMeters)
                    )
                } else {
                    val (dVal, dUnit) = RangefinderMath.formatDistance(record.horizontalDistanceMeters, unitSystem)
                    SpecLine(stringResource(R.string.label_horiz_dist), "$dVal $dUnit")
                    if (record.lateralWidthMeters > 0.01) {
                        val (wVal, wUnit) = RangefinderMath.formatDistance(record.lateralWidthMeters, unitSystem)
                        SpecLine(stringResource(R.string.label_width), "$wVal $wUnit")
                    }
                    if (record.verticalDeltaMeters > 0.01) {
                        val (zVal, zUnit) = RangefinderMath.formatDistance(record.verticalDeltaMeters, unitSystem)
                        SpecLine(stringResource(R.string.label_vert_delta), "$zVal $zUnit")
                    }
                    val (lhVal, lhUnit) = RangefinderMath.formatDistance(record.lensHeightMeters, unitSystem)
                    SpecLine(stringResource(R.string.label_lens_h), "$lhVal $lhUnit")
                }
            }
        }

        if (record.note.isNotBlank()) {
            Text(
                text = record.note,
                fontSize = 12.sp,
                color = TitaniumSlate,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CarbonVoid, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        HorizontalDivider(color = EngravedHairline.copy(alpha = 0.6f), thickness = 0.75.dp)

        // Action Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onEdit) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = TitaniumSlate)
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.history_edit_note), fontSize = 12.sp, color = TitaniumSlate)
            }
            TextButton(onClick = onShare) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp), tint = OpticalLime)
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.history_share), fontSize = 12.sp, color = OpticalLime)
            }
            TextButton(onClick = onDelete) {
                Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = PrecisionCrimson)
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.history_delete), fontSize = 12.sp, color = PrecisionCrimson)
            }
        }
    }
}

@Composable
private fun SpecLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = TelemetryMicroStyle, color = TitaniumSlate)
        Text(text = value, style = TelemetryMicroStyle, color = OpticalPaper)
    }
}

private fun recordModeTag(mode: String): String = when (mode) {
    "SINGLE_POINT" -> "DIST·H"
    "TWO_POINT_GROUND" -> "2PT·GND"
    "TWO_POINT_FACADE" -> "3D·WALL"
    "FREEZE_HEIGHT" -> "FREEZE·H"
    "FREEZE_GROUND" -> "FREEZE·2P"
    "INCLINOMETER" -> "LEVEL"
    else -> "3D"
}

private fun buildShareSummary(
    header: String,
    record: MeasurementRecordEntity,
    unitSystem: UnitSystem
): String {
    val sb = StringBuilder()
    sb.appendLine("$header — ${record.title}")
    if (record.mode == "INCLINOMETER") {
        sb.appendLine(String.format(Locale.US, "Pitch: %+.1f° | Roll: %+.1f° | Slope: %.1f%%", record.primaryAngleDeg, record.verticalDeltaMeters, record.horizontalDistanceMeters))
    } else {
        val (pV, pU) = RangefinderMath.formatDistance(record.primaryValueMeters, unitSystem)
        val (dV, dU) = RangefinderMath.formatDistance(record.horizontalDistanceMeters, unitSystem)
        val err = RangefinderMath.formatErrorMargin(record.errorMarginMeters, unitSystem)
        sb.appendLine("Primary: $pV $pU ($err, ${String.format(Locale.US, "%.1f%%", record.errorPercent)})")
        sb.appendLine("Horizontal Dist: $dV $dU")
        if (record.lateralWidthMeters > 0.01) {
            val (wV, wU) = RangefinderMath.formatDistance(record.lateralWidthMeters, unitSystem)
            sb.appendLine("Width / ΔX: $wV $wU")
        }
    }
    if (record.note.isNotBlank()) sb.appendLine("Note: ${record.note}")
    return sb.toString().trim()
}
