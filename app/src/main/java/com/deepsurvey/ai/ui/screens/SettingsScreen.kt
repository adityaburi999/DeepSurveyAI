package com.deepsurvey.ai.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import com.deepsurvey.ai.data.local.AiProvider
import com.deepsurvey.ai.ui.viewmodel.AdvancedSettingsState
import com.deepsurvey.ai.ui.viewmodel.MainViewModel
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val persisted by viewModel.settingsState.collectAsState()
    val metrics by viewModel.metrics.collectAsState()

    var provider by remember { mutableStateOf(persisted.provider) }
    var apiKey by remember { mutableStateOf(persisted.apiKey) }
    var endpoint by remember { mutableStateOf(persisted.endpoint) }
    var model by remember { mutableStateOf(persisted.model) }
    var temperature by remember { mutableFloatStateOf(persisted.temperature) }
    var maxTokens by remember { mutableIntStateOf(persisted.maxTokens) }
    var rateLimitMs by remember { mutableLongStateOf(persisted.rateLimitMs) }
    var maxRetries by remember { mutableIntStateOf(persisted.maxRetries) }
    var scanIntervalMs by remember { mutableLongStateOf(persisted.scanIntervalMs) }
    var actionDelayMs by remember { mutableLongStateOf(persisted.actionDelayMs) }
    var minConfidence by remember { mutableFloatStateOf(persisted.minConfidence) }
    var ocrEnabled by remember { mutableStateOf(persisted.ocrEnabled) }
    var preferAccessibility by remember { mutableStateOf(persisted.preferAccessibility) }
    var ocrMinConfidence by remember { mutableFloatStateOf(persisted.ocrMinConfidence) }
    var autoClickNext by remember { mutableStateOf(persisted.autoClickNext) }
    var autoScroll by remember { mutableStateOf(persisted.autoScroll) }
    var fallbackNeutral by remember { mutableStateOf(persisted.fallbackNeutralOption) }
    var verboseLogging by remember { mutableStateOf(persisted.verboseLogging) }
    var gameTameUrl by remember { mutableStateOf(persisted.gameTameUrl) }
    var gameTameRoutes by remember { mutableStateOf(persisted.gameTameRoutes) }
    var hourlyCheckEnabled by remember { mutableStateOf(persisted.hourlyCheckEnabled) }

    var providerExpanded by remember { mutableStateOf(false) }
    var savedBanner by remember { mutableStateOf(false) }

    LaunchedEffect(persisted) {
        provider = persisted.provider
        apiKey = persisted.apiKey
        endpoint = persisted.endpoint
        model = persisted.model
        temperature = persisted.temperature
        maxTokens = persisted.maxTokens
        rateLimitMs = persisted.rateLimitMs
        maxRetries = persisted.maxRetries
        scanIntervalMs = persisted.scanIntervalMs
        actionDelayMs = persisted.actionDelayMs
        minConfidence = persisted.minConfidence
        ocrEnabled = persisted.ocrEnabled
        preferAccessibility = persisted.preferAccessibility
        ocrMinConfidence = persisted.ocrMinConfidence
        autoClickNext = persisted.autoClickNext
        autoScroll = persisted.autoScroll
        fallbackNeutral = persisted.fallbackNeutralOption
        verboseLogging = persisted.verboseLogging
        gameTameUrl = persisted.gameTameUrl
        gameTameRoutes = persisted.gameTameRoutes
        hourlyCheckEnabled = persisted.hourlyCheckEnabled
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Advanced Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        // 1. AI Provider & Model
        SettingsSection("AI Provider & Model") {
            ExposedDropdownMenuBox(
                expanded = providerExpanded,
                onExpandedChange = { providerExpanded = !providerExpanded }
            ) {
                OutlinedTextField(
                    value = provider.displayName,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Model Provider") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = providerExpanded) },
                    modifier = Modifier
                        .menuAnchor()
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = providerExpanded,
                    onDismissRequest = { providerExpanded = false }
                ) {
                    AiProvider.entries.forEach { p ->
                        DropdownMenuItem(
                            text = { Text(p.displayName) },
                            onClick = {
                                provider = p
                                endpoint = p.defaultEndpoint
                                model = p.defaultModel
                                providerExpanded = false
                                savedBanner = false
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it; savedBanner = false },
                label = {
                    Text(
                        if (provider == AiProvider.AZURE_FOUNDRY) "Azure API Key (Keystore Encrypted)"
                        else "API Key (Keystore Encrypted)"
                    )
                },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = endpoint,
                onValueChange = { endpoint = it; savedBanner = false },
                label = {
                    Text(
                        if (provider == AiProvider.AZURE_FOUNDRY) "Azure Foundry Full Endpoint URL"
                        else "API Base URL"
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = model,
                onValueChange = { model = it; savedBanner = false },
                label = { Text("Model / Deployment Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            SliderRow(
                label = "Temperature: ${"%.2f".format(temperature)}",
                value = temperature,
                range = 0f..1f
            ) { temperature = it; savedBanner = false }

            SliderRow(
                label = "Max Tokens: $maxTokens",
                value = maxTokens.toFloat(),
                range = 128f..2048f
            ) { maxTokens = it.roundToInt(); savedBanner = false }

            SliderRow(
                label = "Rate Limit Interval: ${rateLimitMs}ms",
                value = rateLimitMs.toFloat(),
                range = 200f..5000f
            ) { rateLimitMs = it.roundToInt().toLong(); savedBanner = false }

            SliderRow(
                label = "API Retries on Failure: $maxRetries",
                value = maxRetries.toFloat(),
                range = 0f..5f
            ) { maxRetries = it.roundToInt(); savedBanner = false }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { viewModel.testAiConnection() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Test Connection")
                }
            }
            Text(
                "Status: ${metrics.aiStatus}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        // 2. Automation & Timing
        SettingsSection("Automation & Timing") {
            SliderRow(
                label = "Screen Scan Interval: ${scanIntervalMs}ms",
                value = scanIntervalMs.toFloat(),
                range = 1000f..10000f
            ) { scanIntervalMs = it.roundToInt().toLong(); savedBanner = false }

            SliderRow(
                label = "Click-Next Delay: ${actionDelayMs}ms",
                value = actionDelayMs.toFloat(),
                range = 200f..3000f
            ) { actionDelayMs = it.roundToInt().toLong(); savedBanner = false }

            SliderRow(
                label = "Min AI Confidence: ${"%.2f".format(minConfidence)}",
                value = minConfidence,
                range = 0.1f..0.95f
            ) { minConfidence = it; savedBanner = false }

            SettingToggle("Auto-Click Next / Continue", autoClickNext) { autoClickNext = it }
            SettingToggle("Auto-Scroll if Option Not Visible", autoScroll) { autoScroll = it }
            SettingToggle("Pick Neutral Option if Profile Missing", fallbackNeutral) { fallbackNeutral = it }
        }

        // 3. GameTame In-App Browser & Hourly Schedule
        SettingsSection("GameTame Browser & Hourly Check") {
            OutlinedTextField(
                value = gameTameUrl,
                onValueChange = { gameTameUrl = it; savedBanner = false },
                label = { Text("GameTame Home URL") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = gameTameRoutes,
                onValueChange = { gameTameRoutes = it; savedBanner = false },
                label = { Text("Routes to Cycle (comma-separated)") },
                modifier = Modifier.fillMaxWidth()
            )
            SettingToggle("Check GameTame Every 1 Hour", hourlyCheckEnabled) {
                hourlyCheckEnabled = it
                savedBanner = false
            }
        }

        // 4. OCR & Screen Reading
        SettingsSection("OCR & Screen Understanding") {
            SettingToggle("Enable On-Device OCR (ML Kit)", ocrEnabled) { ocrEnabled = it }
            SettingToggle("Prefer Accessibility Tree Over OCR", preferAccessibility) { preferAccessibility = it }
            SliderRow(
                label = "OCR Min Confidence: ${"%.2f".format(ocrMinConfidence)}",
                value = ocrMinConfidence,
                range = 0.3f..0.95f
            ) { ocrMinConfidence = it; savedBanner = false }
        }

        // 4. Save Button
        Button(
            onClick = {
                viewModel.saveAdvancedSettings(
                    AdvancedSettingsState(
                        provider = provider,
                        apiKey = apiKey,
                        endpoint = endpoint,
                        model = model,
                        temperature = temperature,
                        maxTokens = maxTokens,
                        rateLimitMs = rateLimitMs,
                        maxRetries = maxRetries,
                        scanIntervalMs = scanIntervalMs,
                        actionDelayMs = actionDelayMs,
                        minConfidence = minConfidence,
                        ocrEnabled = ocrEnabled,
                        preferAccessibility = preferAccessibility,
                        ocrMinConfidence = ocrMinConfidence,
                        autoClickNext = autoClickNext,
                        autoScroll = autoScroll,
                        fallbackNeutralOption = fallbackNeutral,
                        verboseLogging = verboseLogging,
                        gameTameUrl = gameTameUrl,
                        gameTameRoutes = gameTameRoutes,
                        hourlyCheckEnabled = hourlyCheckEnabled
                    )
                )
                savedBanner = true
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Save All Settings")
        }

        if (savedBanner) {
            Text("All settings saved.", color = MaterialTheme.colorScheme.primary)
        }

        // 5. System, Permissions & Data
        SettingsSection("Permissions, Battery & Data") {
            SettingToggle("Verbose Structured Logging", verboseLogging) { verboseLogging = it }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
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
                    Text("Shizuku")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                        runCatching { context.startActivity(intent) }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Battery Exempt")
                }
                OutlinedButton(
                    onClick = { viewModel.resetStats() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Reset Stats")
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            content()
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}

@Composable
private fun SettingToggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
