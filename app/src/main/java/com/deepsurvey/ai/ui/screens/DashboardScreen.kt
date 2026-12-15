package com.deepsurvey.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.deepsurvey.ai.automation.AutomationState
import com.deepsurvey.ai.ui.viewmodel.MainViewModel

@Composable
fun DashboardScreen(viewModel: MainViewModel) {
    val metrics by viewModel.metrics.collectAsState()
    val automationState by viewModel.automationState.collectAsState()
    val a11yConnected by viewModel.accessibilityConnected.collectAsState()
    val errorLogs by viewModel.errorLogs.collectAsState()
    val pendingQuestions by viewModel.pendingQuestions.collectAsState()

    val isRunning = automationState != AutomationState.IDLE

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            Text(
                text = "DeepSurvey AI",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Autonomous Personal Survey Assistant",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item(key = "automation_card") {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Automation Status", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = automationState.label,
                        style = MaterialTheme.typography.titleLarge,
                        color = if (isRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.toggleAutomation() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isRunning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (isRunning) "Stop 24/7 Service" else "Start 24/7 Service")
                        }
                        OutlinedButton(onClick = { viewModel.testAiConnection() }) {
                            Text("Test AI")
                        }
                    }
                }
            }
        }

        if (pendingQuestions.isNotEmpty()) {
            item(key = "pending_banner") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "${pendingQuestions.size} Questions Waiting in Profile",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Open the Profile tab to answer them so the AI can use them in future surveys.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item(key = "row_ai") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                StatCard("AI Provider", "${metrics.providerName}\n${metrics.aiStatus}", Modifier.weight(1f))
                StatCard("Model", metrics.modelName, Modifier.weight(1f))
            }
        }

        item(key = "row_surveys") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                StatCard("Surveys Detected", metrics.surveysDetected.toString(), Modifier.weight(1f))
                StatCard("Questions Analyzed", metrics.questionsAnalyzed.toString(), Modifier.weight(1f))
            }
        }

        item(key = "row_tokens") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                StatCard("Dropped / Queued", metrics.clarificationsNeeded.toString(), Modifier.weight(1f))
                StatCard("API Tokens Used", metrics.totalTokensUsed.toString(), Modifier.weight(1f))
            }
        }

        item(key = "row_perms") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                StatCard("Shizuku", if (metrics.shizukuReady) "Authorized" else "Not Ready", Modifier.weight(1f))
                StatCard("Accessibility", if (a11yConnected) "Connected" else "Disabled", Modifier.weight(1f))
            }
        }

        item(key = "err_header") {
            Text(
                text = "Recent Errors (${errorLogs.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }

        if (errorLogs.isEmpty()) {
            item(key = "no_err") {
                Text(
                    text = "No errors recorded.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(errorLogs.take(5), key = { it.id }) { log ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(log.tag, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                        Text(log.message, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(title: String, value: String, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}
