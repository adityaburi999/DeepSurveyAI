package com.deepsurvey.ai.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.deepsurvey.ai.automation.ShizukuController
import com.deepsurvey.ai.ui.viewmodel.MainViewModel

@Composable
fun SettingsScreen(viewModel: MainViewModel) {
    val context = LocalContext.current

    var apiKey by remember { mutableStateOf(viewModel.getApiKey()) }
    var endpoint by remember { mutableStateOf(viewModel.getEndpoint()) }
    var model by remember { mutableStateOf(viewModel.getModel()) }
    var ocrEnabled by remember { mutableStateOf(viewModel.isOcrEnabled()) }
    var autoClickNext by remember { mutableStateOf(viewModel.isAutoClickNext()) }
    var verboseLogging by remember { mutableStateOf(viewModel.isVerboseLogging()) }
    var savedBanner by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Configuration", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it; savedBanner = false },
            label = { Text("DeepSeek API Key (Keystore Encrypted)") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = endpoint,
            onValueChange = { endpoint = it; savedBanner = false },
            label = { Text("API Endpoint") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = model,
            onValueChange = { model = it; savedBanner = false },
            label = { Text("Model (e.g. deepseek-chat, deepseek-reasoner)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        SettingToggle("Enable On-Device OCR (ML Kit)", ocrEnabled) { ocrEnabled = it }
        SettingToggle("Auto-Click Next / Continue", autoClickNext) { autoClickNext = it }
        SettingToggle("Verbose Logging", verboseLogging) { verboseLogging = it }

        Button(
            onClick = {
                viewModel.saveSettings(apiKey, endpoint, model, ocrEnabled, autoClickNext, verboseLogging)
                savedBanner = true
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Save Settings")
        }

        if (savedBanner) {
            Text("Settings saved securely.", color = MaterialTheme.colorScheme.primary)
        }

        Spacer(Modifier.height(8.dp))
        Text("Permissions & Privileged Access", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Accessibility")
            }
            OutlinedButton(
                onClick = {
                    ShizukuController.requestPermission()
                    viewModel.refreshMetrics()
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Request Shizuku")
            }
        }
    }
}

@Composable
private fun SettingToggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
