package com.parkar.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parkar.app.BuildConfig
import com.parkar.app.R
import com.parkar.app.settings.AppSettings
import com.parkar.app.ui.components.ParkArTopBar
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(private val settings: AppSettings) : ViewModel() {
    val vibrationEnabled = settings.vibrationEnabled
    val aiEnabled = settings.aiDetectionEnabled
    val showDebug = settings.showDebug
    val walkingRoute = settings.walkingRouteEnabled
    val streetRouting = settings.streetRoutingEnabled
    fun setStreetRouting(enabled: Boolean) = settings.setStreetRoutingEnabled(enabled)
    fun setWalkingRoute(enabled: Boolean) = settings.setWalkingRouteEnabled(enabled)
    fun setVibrationEnabled(enabled: Boolean) = settings.setVibrationEnabled(enabled)
    fun setAiEnabled(enabled: Boolean) = settings.setAiDetectionEnabled(enabled)
    fun setShowDebug(enabled: Boolean) = settings.setShowDebug(enabled)
}

@Composable
fun SettingsScreen(onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val vibration by viewModel.vibrationEnabled.collectAsStateWithLifecycle()
    val ai by viewModel.aiEnabled.collectAsStateWithLifecycle()
    val debug by viewModel.showDebug.collectAsStateWithLifecycle()
    val walkingRoute by viewModel.walkingRoute.collectAsStateWithLifecycle()
    val streetRouting by viewModel.streetRouting.collectAsStateWithLifecycle()

    Scaffold(topBar = { ParkArTopBar(stringResource(R.string.settings_title), onBack = onBack) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SettingSwitch(
                title = stringResource(R.string.settings_vibration),
                description = stringResource(R.string.settings_vibration_desc),
                checked = vibration,
                onChange = viewModel::setVibrationEnabled,
            )
            HorizontalDivider()
            SettingSwitch(
                title = stringResource(R.string.settings_ai),
                description = stringResource(R.string.settings_ai_desc),
                checked = ai,
                onChange = viewModel::setAiEnabled,
            )
            HorizontalDivider()
            SettingSwitch(
                title = stringResource(R.string.settings_debug),
                description = stringResource(R.string.settings_debug_desc),
                checked = debug,
                onChange = viewModel::setShowDebug,
            )
            HorizontalDivider()
            SettingSwitch(
                title = stringResource(R.string.settings_street_routing),
                description = stringResource(R.string.settings_street_routing_desc),
                checked = streetRouting,
                onChange = viewModel::setStreetRouting,
            )
            HorizontalDivider()
            SettingSwitch(
                title = stringResource(R.string.settings_walking_route),
                description = stringResource(R.string.settings_walking_route_desc),
                checked = walkingRoute,
                onChange = viewModel::setWalkingRoute,
            )
            HorizontalDivider()
            Text(
                stringResource(
                    if (BuildConfig.HAS_ARCORE_API_KEY) R.string.settings_geo_key_ok else R.string.settings_geo_key_missing,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.settings_about, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingSwitch(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodyMedium)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            modifier = Modifier.semantics { contentDescription = title },
        )
    }
}
