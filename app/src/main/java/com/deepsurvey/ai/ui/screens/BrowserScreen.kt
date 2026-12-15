package com.deepsurvey.ai.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.deepsurvey.ai.DeepSurveyApp
import com.deepsurvey.ai.automation.HourlySurveyWorker
import com.deepsurvey.ai.automation.WebSurveyAgent
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen() {
    val context = LocalContext.current
    val storage = DeepSurveyApp.instance.storage
    val agent = remember { WebSurveyAgent() }

    var currentUrl by remember { mutableStateOf(storage.gameTameUrl) }
    var urlInput by remember { mutableStateOf(storage.gameTameUrl) }
    var autoRun by remember { mutableStateOf(storage.webAutoRunEnabled) }
    var agentStatus by remember { mutableStateOf("Sign in to GameTame, then enable Auto-Run.") }
    var loadProgress by remember { mutableIntStateOf(100) }

    val hourlyTick by HourlySurveyWorker.hourlyTriggerCount.collectAsState()

    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.setSupportMultipleWindows(false)
            // Standard mobile Chrome UA so survey routers don't block Android WebView (; wv)
            settings.userAgentString = settings.userAgentString.replace("; wv", "")

            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            cm.setAcceptThirdPartyCookies(this, true)

            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    if (url != null) {
                        currentUrl = url
                        urlInput = url
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    // Rewrite target="_blank" so survey links open inside this WebView
                    view?.evaluateJavascript(
                        "document.querySelectorAll('a[target=\"_blank\"]').forEach(a => a.setAttribute('target', '_self'));",
                        null
                    )
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    return false
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    loadProgress = newProgress
                }
            }

            loadUrl(storage.gameTameUrl)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            CookieManager.getInstance().flush()
        }
    }

    // Hourly trigger reloads GameTame home URL for a fresh sweep
    LaunchedEffect(hourlyTick) {
        if (hourlyTick > 0 && autoRun) {
            agentStatus = "Hourly check triggered — reloading GameTame..."
            webView.loadUrl(storage.gameTameUrl)
        }
    }

    // Autonomous WebView survey loop
    LaunchedEffect(autoRun) {
        storage.webAutoRunEnabled = autoRun
        if (!autoRun) {
            agentStatus = "Auto-Run paused. Browse or sign in freely."
            return@LaunchedEffect
        }
        while (isActive && autoRun) {
            if (loadProgress >= 90) {
                try {
                    agent.runStep(webView) { status ->
                        agentStatus = status
                    }
                } catch (e: Exception) {
                    agentStatus = "Error: ${e.message?.take(50)}"
                }
            }
            delay(storage.scanIntervalMs)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Top URL & Navigation Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { if (webView.canGoBack()) webView.goBack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            IconButton(onClick = { if (webView.canGoForward()) webView.goForward() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward")
            }
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = {
                    val target = if (urlInput.startsWith("http")) urlInput else "https://$urlInput"
                    webView.loadUrl(target)
                }),
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { webView.reload() }) {
                Icon(Icons.Default.Refresh, contentDescription = "Reload")
            }
            IconButton(onClick = { webView.loadUrl(storage.gameTameUrl) }) {
                Icon(Icons.Default.Home, contentDescription = "GameTame Home")
            }
        }

        // Auto-Run & Live Status Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = agentStatus,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Auto-Run", style = MaterialTheme.typography.labelMedium)
                Switch(checked = autoRun, onCheckedChange = { autoRun = it })
            }
        }

        if (loadProgress in 1..99) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                modifier = Modifier.fillMaxWidth()
            )
        }

        AndroidView(
            factory = { webView },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )
    }
}
