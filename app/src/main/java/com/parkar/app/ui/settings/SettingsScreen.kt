package com.parkar.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parkar.app.R
import com.parkar.app.settings.AppSettings
import com.parkar.app.ui.components.ParkArTopBar
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(private val settings: AppSettings) : ViewModel() {
    val vibrationEnabled = settings.vibrationEnabled
    fun setVibrationEnabled(enabled: Boolean) = settings.setVibrationEnabled(enabled)
}

/** Week 1: vibration toggle. Week 4 adds AI detection on/off and debug overlay. */
@Composable
fun SettingsScreen(onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val vibration by viewModel.vibrationEnabled.collectAsStateWithLifecycle()
    Scaffold(topBar = { ParkArTopBar(stringResource(R.string.settings_title), onBack = onBack) }) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_vibration), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.settings_vibration_desc), style = MaterialTheme.typography.bodyMedium)
                }
                Switch(checked = vibration, onCheckedChange = viewModel::setVibrationEnabled)
            }
            Text(
                stringResource(R.string.settings_more_soon),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
