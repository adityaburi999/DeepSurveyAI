package com.deepsurvey.ai

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.deepsurvey.ai.automation.HourlySurveyWorker
import com.deepsurvey.ai.ui.screens.BrowserScreen
import com.deepsurvey.ai.ui.screens.DashboardScreen
import com.deepsurvey.ai.ui.screens.LogsScreen
import com.deepsurvey.ai.ui.screens.ProfileScreen
import com.deepsurvey.ai.ui.screens.SettingsScreen
import com.deepsurvey.ai.ui.theme.DeepSurveyTheme
import com.deepsurvey.ai.ui.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val openBrowser = intent?.getBooleanExtra(HourlySurveyWorker.EXTRA_OPEN_BROWSER, false) == true

        setContent {
            DeepSurveyTheme {
                val vm: MainViewModel = viewModel()
                var selectedTab by remember { mutableIntStateOf(if (openBrowser) 1 else 0) }

                val tabs = listOf(
                    "Home" to Icons.Default.Dashboard,
                    "Browser" to Icons.Default.Language,
                    "Profile" to Icons.Default.Person,
                    "Logs" to Icons.Default.List,
                    "Settings" to Icons.Default.Settings
                )

                Scaffold(
                    bottomBar = {
                        NavigationBar {
                            tabs.forEachIndexed { index, (title, icon) ->
                                NavigationBarItem(
                                    selected = selectedTab == index,
                                    onClick = { selectedTab = index },
                                    icon = { Icon(icon, contentDescription = title) },
                                    label = { Text(title, maxLines = 1, softWrap = false) }
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .padding(innerPadding)
                            .fillMaxSize()
                    ) {
                        // Keep BrowserScreen mounted at all times so switching tabs never refreshes or stops it
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(if (selectedTab == 1) 1f else 0f)
                        ) {
                            BrowserScreen()
                        }

                        if (selectedTab != 1) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(2f)
                                    .background(MaterialTheme.colorScheme.background)
                            ) {
                                when (selectedTab) {
                                    0 -> DashboardScreen(vm)
                                    2 -> ProfileScreen(vm)
                                    3 -> LogsScreen(vm)
                                    4 -> SettingsScreen(vm)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
