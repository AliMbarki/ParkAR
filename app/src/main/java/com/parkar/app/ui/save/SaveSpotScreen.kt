package com.parkar.app.ui.save

import android.Manifest
import android.content.ActivityNotFoundException
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parkar.app.R
import com.parkar.app.ui.components.BigButton
import com.parkar.app.ui.components.BigOutlinedButton
import com.parkar.app.ui.components.MessageCard
import com.parkar.app.ui.components.ParkArTopBar
import com.parkar.app.ui.components.SpotPhoto
import com.parkar.app.ui.components.formatTime
import com.parkar.app.ui.components.hasPermission
import com.parkar.app.ui.components.openAppSettings
import com.parkar.app.ui.components.openLocationSettings
import com.parkar.app.ui.components.rememberLocationPermission
import com.parkar.app.ui.theme.DangerRed
import com.parkar.app.ui.theme.SuccessGreen
import com.parkar.app.ui.theme.WarningAmber
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@Composable
fun SaveSpotScreen(
    onBack: () -> Unit,
    onSaved: () -> Unit,
    onScanMarker: () -> Unit,
    /** Marker name returned by the Indoor screen in "pick" mode (null = none). */
    pickedPillar: String? = null,
    onPickedPillarConsumed: () -> Unit = {},
    viewModel: SaveSpotViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    fun showMessage(resId: Int) {
        scope.launch { snackbar.showSnackbar(context.getString(resId)) }
    }

    // ----- Location permission + GPS updates while the screen is visible -----
    val permission = rememberLocationPermission()
    LifecycleResumeEffect(permission.granted) {
        viewModel.onResume(permission.granted)
        onPauseOrDispose { viewModel.onPause() }
    }

    // ----- Photo: ask camera permission, then open the system camera app -----
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        viewModel.onPhotoResult(ok)
    }
    fun launchCamera() {
        try {
            takePicture.launch(viewModel.createPhotoUri())
        } catch (_: ActivityNotFoundException) {
            viewModel.onPhotoResult(false)
            showMessage(R.string.error_no_camera_app)
        }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchCamera() else showMessage(R.string.error_camera_denied)
    }

    // ----- Paid parking: notifications permission is needed on Android 13+ -----
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) showMessage(R.string.error_notifications_denied)
    }
    fun choosePaidUntil(epochMs: Long?) {
        viewModel.setPaidUntil(epochMs)
        if (epochMs != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !context.hasPermission(Manifest.permission.POST_NOTIFICATIONS)
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // ----- Plate scan: photo of the plate, then OCR -----
    val takePlatePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        viewModel.onPlatePhotoResult(ok)
    }
    fun launchPlateCamera() {
        try {
            takePlatePicture.launch(viewModel.createPlatePhotoUri())
        } catch (_: ActivityNotFoundException) {
            viewModel.onPlatePhotoResult(false)
            showMessage(R.string.error_no_camera_app)
        }
    }
    val plateCameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchPlateCamera() else showMessage(R.string.error_camera_denied)
    }

    LaunchedEffect(pickedPillar) {
        if (pickedPillar != null) {
            viewModel.onPillarPicked(pickedPillar)
            onPickedPillarConsumed()
        }
    }
    LaunchedEffect(state.plateScanResult) {
        state.plateScanResult?.let {
            snackbar.showSnackbar(context.getString(R.string.plate_scan_ok, it))
            viewModel.consumePlateScanResult()
        }
    }
    LaunchedEffect(state.saved) { if (state.saved) onSaved() }
    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let { showMessage(it); viewModel.consumeError() }
    }

    Scaffold(
        topBar = { ParkArTopBar(stringResource(R.string.save_title), onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. Location status / accuracy indicator
            when {
                !permission.granted -> MessageCard(
                    message = stringResource(
                        if (permission.askedOnce) R.string.location_denied else R.string.location_rationale,
                    ),
                    icon = Icons.Filled.LocationOff,
                    primaryAction = stringResource(R.string.action_allow) to permission.request,
                    secondaryAction = stringResource(R.string.action_open_settings) to { context.openAppSettings() },
                )
                !state.locationEnabled -> MessageCard(
                    message = stringResource(R.string.location_disabled),
                    icon = Icons.Filled.LocationOff,
                    primaryAction = stringResource(R.string.action_enable_location) to { context.openLocationSettings() },
                )
                state.locationError -> MessageCard(
                    message = stringResource(R.string.location_error),
                    icon = Icons.Filled.LocationOff,
                    primaryAction = stringResource(R.string.action_retry) to { viewModel.onResume(permission.granted) },
                )
                else -> AccuracyIndicator(accuracyM = state.fix?.accuracyM, precise = state.preciseLocation)
            }

            // 2. Photo
            state.photoPath?.let { SpotPhoto(it) }
            BigOutlinedButton(
                text = stringResource(if (state.photoPath == null) R.string.action_add_photo else R.string.action_retake_photo),
                icon = Icons.Filled.AddAPhoto,
                onClick = {
                    if (context.hasPermission(Manifest.permission.CAMERA)) launchCamera()
                    else cameraPermission.launch(Manifest.permission.CAMERA)
                },
            )

            // 3. Plate, level, note
            OutlinedTextField(
                value = state.plate,
                onValueChange = viewModel::onPlateChange,
                label = { Text(stringResource(R.string.field_plate)) },
                supportingText = { Text(stringResource(R.string.field_plate_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = {
                    if (state.scanningPlate) {
                        CircularProgressIndicator(Modifier.size(24.dp))
                    } else {
                        IconButton(onClick = {
                            if (context.hasPermission(Manifest.permission.CAMERA)) launchPlateCamera()
                            else plateCameraPermission.launch(Manifest.permission.CAMERA)
                        }) {
                            Icon(Icons.Filled.DocumentScanner, contentDescription = stringResource(R.string.cd_scan_plate))
                        }
                    }
                },
            )
            OutlinedTextField(
                value = state.level,
                onValueChange = viewModel::onLevelChange,
                label = { Text(stringResource(R.string.field_level)) },
                placeholder = { Text(stringResource(R.string.field_level_placeholder)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.note,
                onValueChange = viewModel::onNoteChange,
                label = { Text(stringResource(R.string.field_note)) },
                placeholder = { Text(stringResource(R.string.field_note_placeholder)) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            // 4. Paid parking
            PaidUntilSelector(paidUntil = state.paidUntil, onChange = ::choosePaidUntil)

            // 5. Indoor mode: scan the marker on the nearest pillar
            if (state.pillarId != null) {
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.save_pillar_value, state.pillarId!!, state.level),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = viewModel::clearPillar) { Text(stringResource(R.string.action_remove)) }
                    }
                }
            }
            BigOutlinedButton(
                text = stringResource(if (state.pillarId == null) R.string.action_scan_marker else R.string.action_rescan_marker),
                icon = Icons.Filled.QrCodeScanner,
                onClick = onScanMarker,
            )

            // 6. Save
            BigButton(
                text = stringResource(if (state.saving) R.string.saving else R.string.action_save),
                icon = Icons.Filled.Save,
                enabled = state.canSave,
                onClick = viewModel::save,
            )
            if (state.fix == null && state.pillarId == null && permission.granted && state.locationEnabled) {
                Text(
                    stringResource(R.string.save_waiting_gps),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Spacer(Modifier.size(24.dp))
        }
    }
}

/** Coloured dot + "± 6 m" so the user knows whether the saved position is reliable. */
@Composable
private fun AccuracyIndicator(accuracyM: Float?, precise: Boolean) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (accuracyM == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.gps_searching), style = MaterialTheme.typography.titleMedium)
                }
            } else {
                val (color, labelRes) = when {
                    accuracyM <= 10f -> SuccessGreen to R.string.accuracy_good
                    accuracyM <= 30f -> WarningAmber to R.string.accuracy_medium
                    else -> DangerRed to R.string.accuracy_poor
                }
                val label = stringResource(labelRes)
                val text = stringResource(R.string.accuracy_value, accuracyM.toInt(), label)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.semantics { contentDescription = text },
                ) {
                    Box(Modifier.size(20.dp).clip(CircleShape).background(color))
                    Spacer(Modifier.width(12.dp))
                    Text(text, style = MaterialTheme.typography.titleMedium)
                }
            }
            if (!precise) {
                Text(stringResource(R.string.location_approximate), color = DangerRed)
            }
        }
    }
}

/** Quick choices (+30 min, +1 h, +2 h), a custom time, or none. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaidUntilSelector(paidUntil: Long?, onChange: (Long?) -> Unit) {
    var showPicker by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.paid_title), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = paidUntil == null,
                onClick = { onChange(null) },
                label = { Text(stringResource(R.string.paid_none)) },
            )
            listOf(30 to R.string.paid_30min, 60 to R.string.paid_1h, 120 to R.string.paid_2h).forEach { (minutes, label) ->
                FilterChip(
                    selected = false,
                    onClick = { onChange(System.currentTimeMillis() + minutes * 60_000L) },
                    label = { Text(stringResource(label)) },
                )
            }
            FilterChip(
                selected = false,
                onClick = { showPicker = true },
                label = { Text(stringResource(R.string.paid_custom)) },
            )
        }
        if (paidUntil != null) {
            Text(
                stringResource(R.string.paid_until_value, formatTime(paidUntil)),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
    if (showPicker) {
        PaidUntilTimeDialog(
            onDismiss = { showPicker = false },
            onConfirm = { epoch -> showPicker = false; onChange(epoch) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PaidUntilTimeDialog(onDismiss: () -> Unit, onConfirm: (Long) -> Unit) {
    val context = LocalContext.current
    val now = remember { LocalTime.now() }
    val pickerState = rememberTimePickerState(
        initialHour = (now.hour + 1) % 24,
        initialMinute = now.minute,
        is24Hour = DateFormat.is24HourFormat(context),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.paid_custom)) },
        text = { TimePicker(state = pickerState) },
        confirmButton = {
            TextButton(onClick = {
                // A time earlier than now means "tomorrow" (e.g. paid until 01:00 after 23:00).
                val zone = ZoneId.systemDefault()
                var dateTime = LocalDate.now().atTime(pickerState.hour, pickerState.minute)
                if (!dateTime.atZone(zone).toInstant().isAfter(java.time.Instant.now())) dateTime = dateTime.plusDays(1)
                onConfirm(dateTime.atZone(zone).toInstant().toEpochMilli())
            }) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
