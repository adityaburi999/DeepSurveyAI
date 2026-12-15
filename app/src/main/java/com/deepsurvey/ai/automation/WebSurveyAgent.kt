package com.deepsurvey.ai.automation

import android.webkit.WebView
import com.deepsurvey.ai.DeepSurveyApp
import com.deepsurvey.ai.data.local.LogLevel
import com.deepsurvey.ai.data.local.SurveyLog
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.coroutines.resume

data class WebPageSnapshot(
    val url: String = "",
    val title: String = "",
    val hasCaptcha: Boolean = false,
    val needsLogin: Boolean = false,
    val question: String = "",
    val options: List<String> = emptyList(),
    val hasTextInput: Boolean = false,
    val surveyLinks: List<String> = emptyList(),
    val pageHash: Int = 0
)

class WebSurveyAgent(private val gson: Gson = Gson()) {

    private var lastProcessedHash: Int = 0
    private var routeIndex: Int = 0
    private var idleCycles: Int = 0

    suspend fun runStep(webView: WebView, onStatus: (String) -> Unit) {
        val app = DeepSurveyApp.instance
        val snapshot = extractDomSnapshot(webView) ?: run {
            onStatus("Waiting for page DOM...")
            return
        }

        if (snapshot.hasCaptcha) {
            onStatus("CAPTCHA detected — please solve manually in browser.")
            return
        }

        if (snapshot.needsLogin) {
            onStatus("Please sign in to your GameTame account.")
            return
        }

        if (snapshot.pageHash == lastProcessedHash && snapshot.pageHash != 0) {
            idleCycles++
            if (idleCycles >= 6 && snapshot.question.isBlank()) {
                idleCycles = 0
                visitNextConfiguredRoute(webView, onStatus)
            }
            return
        }
        idleCycles = 0

        // Case 1: Active survey question detected
        if (snapshot.question.isNotBlank() && (snapshot.options.isNotEmpty() || snapshot.hasTextInput)) {
            lastProcessedHash = snapshot.pageHash
            app.storage.surveysDetected += 1
            onStatus("AI analyzing: ${snapshot.question.take(40)}...")

            val profile = withContext(Dispatchers.IO) { app.database.profileDao().getAll() }
            val result = app.analyzer.analyzeQuestion(snapshot.question, snapshot.options, profile)

            result.onSuccess { output ->
                app.storage.questionsAnalyzed += 1
                val res = output.result
                val answer = res.suggestedAnswer?.takeIf { it.isNotBlank() }
                    ?: snapshot.options.firstOrNull()
                    ?: "Yes"

                log(
                    LogLevel.AI_DECISION,
                    "WebAgent",
                    "Q: ${res.question} | Ans: $answer | Conf: ${res.confidence}"
                )

                onStatus("Selecting: $answer")
                val acted = applyAnswerInDom(webView, answer, res.type == "text_input" && snapshot.hasTextInput)
                if (acted && app.storage.autoClickNext) {
                    delay(app.storage.actionDelayMs)
                    clickNextInDom(webView)
                } else if (!acted) {
                    onStatus("Could not click '$answer' — retrying next scan")
                }
            }.onFailure { err ->
                val msg = err.message ?: "Unknown AI error"
                onStatus("AI Error: ${msg.take(60)}")
                log(LogLevel.ERROR, "WebAgent", "AI failure: $msg")
            }
            return
        }

        // Case 2: On GameTame listing / hub page -> open an available survey link
        if (snapshot.surveyLinks.isNotEmpty()) {
            lastProcessedHash = snapshot.pageHash
            val target = snapshot.surveyLinks.first()
            onStatus("Opening survey: ${target.take(45)}")
            log(LogLevel.INFO, "WebAgent", "Navigating to survey link: $target")
            withContext(Dispatchers.Main) {
                webView.loadUrl(target)
            }
            return
        }

        lastProcessedHash = snapshot.pageHash
        onStatus("Scanning GameTame (${snapshot.title.ifBlank { snapshot.url }.take(30)})...")
    }

    private suspend fun visitNextConfiguredRoute(webView: WebView, onStatus: (String) -> Unit) {
        val routes = DeepSurveyApp.instance.storage.gameTameRoutes
            .split(",")
            .map { it.trim() }
            .filter { it.startsWith("http") }
        if (routes.isEmpty()) return

        val nextUrl = routes[routeIndex % routes.size]
        routeIndex++
        onStatus("Checking route: $nextUrl")
        withContext(Dispatchers.Main) {
            webView.loadUrl(nextUrl)
        }
    }

    private suspend fun extractDomSnapshot(webView: WebView): WebPageSnapshot? {
        val js = """
            (function() {
                try {
                    function getDocs() {
                        const docs = [document];
                        const iframes = document.querySelectorAll('iframe');
                        for (let i = 0; i < iframes.length; i++) {
                            try {
                                if (iframes[i].contentDocument) docs.push(iframes[i].contentDocument);
                            } catch (e) {}
                        }
                        return docs;
                    }
                    const docs = getDocs();
                    let bodyText = '';
                    let hasCaptcha = false;
                    let needsLogin = false;
                    let question = '';
                    let options = [];
                    let hasTextInput = false;
                    let surveyLinks = [];
                    const navWords = ['next', 'continue', 'submit', 'back', 'previous', 'login', 'sign in', 'register', 'menu', 'home', 'close', 'cancel'];

                    for (const doc of docs) {
                        const txt = (doc.body ? doc.body.innerText : '') || '';
                        bodyText += ' ' + txt;
                        const lower = txt.toLowerCase();
                        if (doc.querySelector('iframe[src*="recaptcha"], iframe[src*="hcaptcha"], iframe[src*="turnstile"], .g-recaptcha, .h-captcha') ||
                            lower.includes('verify you are human') || lower.includes('i am not a robot')) {
                            hasCaptcha = true;
                        }
                        if (doc.querySelector('input[type="password"]') &&
                            (lower.includes('sign in') || lower.includes('log in') || lower.includes('login'))) {
                            needsLogin = true;
                        }

                        if (!question) {
                            const qCandidates = Array.from(doc.querySelectorAll('h1, h2, h3, h4, legend, .question, [class*="question"], p, label'))
                                .map(el => (el.innerText || '').trim())
                                .filter(t => t.length > 8 && t.length < 300);
                            question = qCandidates.find(t => t.includes('?')) || qCandidates[0] || '';
                        }

                        const optEls = Array.from(doc.querySelectorAll('label, [role="radio"], [role="checkbox"], button, .option, [class*="option"], [class*="answer"], select option'));
                        for (const el of optEls) {
                            const t = (el.innerText || el.textContent || '').trim();
                            if (t.length > 0 && t.length < 120 && t !== question && !navWords.includes(t.toLowerCase())) {
                                if (!options.includes(t)) options.push(t);
                            }
                        }

                        if (doc.querySelector('input[type="text"]:not([name*="search"]), textarea')) {
                            hasTextInput = true;
                        }

                        const links = Array.from(doc.querySelectorAll('a[href]'))
                            .map(a => a.href)
                            .filter(href => href && href.startsWith('http') && (
                                href.toLowerCase().includes('survey') ||
                                href.toLowerCase().includes('offer') ||
                                href.toLowerCase().includes('earn')
                            ));
                        for (const l of links) {
                            if (!surveyLinks.includes(l)) surveyLinks.push(l);
                        }
                    }

                    return JSON.stringify({
                        url: window.location.href || '',
                        title: document.title || '',
                        hasCaptcha: hasCaptcha,
                        needsLogin: needsLogin,
                        question: question,
                        options: options.slice(0, 15),
                        hasTextInput: hasTextInput,
                        surveyLinks: surveyLinks.slice(0, 5)
                    });
                } catch (e) {
                    return JSON.stringify({ url: window.location.href || '', error: String(e) });
                }
            })();
        """.trimIndent()

        val raw = evalJs(webView, js) ?: return null
        if (raw == "null" || raw.isBlank()) return null

        return runCatching {
            val clean = if (raw.startsWith("\"") && raw.endsWith("\"")) {
                gson.fromJson(raw, String::class.java)
            } else raw
            if (clean.isNullOrBlank() || clean == "null") return null

            val obj = JSONObject(clean)
            val optsJson = obj.optJSONArray("options")
            val opts = buildList {
                if (optsJson != null) {
                    for (i in 0 until optsJson.length()) add(optsJson.getString(i))
                }
            }
            val linksJson = obj.optJSONArray("surveyLinks")
            val links = buildList {
                if (linksJson != null) {
                    for (i in 0 until linksJson.length()) add(linksJson.getString(i))
                }
            }
            val q = obj.optString("question", "")
            val url = obj.optString("url", "")
            WebPageSnapshot(
                url = url,
                title = obj.optString("title", ""),
                hasCaptcha = obj.optBoolean("hasCaptcha", false),
                needsLogin = obj.optBoolean("needsLogin", false),
                question = q,
                options = opts,
                hasTextInput = obj.optBoolean("hasTextInput", false),
                surveyLinks = links,
                pageHash = "$url|$q|${opts.joinToString("|")}".hashCode()
            )
        }.getOrNull()
    }

    private suspend fun applyAnswerInDom(webView: WebView, answer: String, isTextInput: Boolean): Boolean {
        val escaped = JSONObject.quote(answer)
        val js = if (isTextInput) {
            """
            (function() {
                try {
                    const el = document.querySelector('input[type="text"]:not([name*="search"]), textarea');
                    if (!el) return false;
                    el.focus();
                    el.value = $escaped;
                    el.dispatchEvent(new Event('input', { bubbles: true }));
                    el.dispatchEvent(new Event('change', { bubbles: true }));
                    return true;
                } catch (e) { return false; }
            })();
            """.trimIndent()
        } else {
            """
            (function() {
                try {
                    const target = $escaped.toLowerCase();
                    const els = Array.from(document.querySelectorAll('label, [role="radio"], [role="checkbox"], button, .option, [class*="option"], [class*="answer"], span, div'));
                    const match = els.find(el => (el.innerText || '').trim().toLowerCase() === target)
                        || els.find(el => (el.innerText || '').trim().toLowerCase().includes(target));
                    if (match) {
                        match.click();
                        const input = match.querySelector('input[type="radio"], input[type="checkbox"]');
                        if (input) {
                            input.checked = true;
                            input.dispatchEvent(new Event('change', { bubbles: true }));
                        }
                        return true;
                    }
                    const selects = Array.from(document.querySelectorAll('select'));
                    for (const sel of selects) {
                        const opt = Array.from(sel.options).find(o => o.text.trim().toLowerCase().includes(target));
                        if (opt) {
                            sel.value = opt.value;
                            sel.dispatchEvent(new Event('change', { bubbles: true }));
                            return true;
                        }
                    }
                    return false;
                } catch (e) { return false; }
            })();
            """.trimIndent()
        }
        return evalJs(webView, js) == "true"
    }

    private suspend fun clickNextInDom(webView: WebView): Boolean {
        val js = """
            (function() {
                try {
                    const labels = ['next', 'continue', 'submit', 'proceed', 'done'];
                    const btns = Array.from(document.querySelectorAll('button, input[type="submit"], input[type="button"], a[role="button"]'));
                    const match = btns.find(b => {
                        const txt = (b.innerText || b.value || '').trim().toLowerCase();
                        return labels.some(l => txt === l || txt.includes(l));
                    });
                    if (!match) return false;
                    match.click();
                    return true;
                } catch (e) { return false; }
            })();
        """.trimIndent()
        return evalJs(webView, js) == "true"
    }

    private suspend fun evalJs(webView: WebView, script: String): String? =
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                webView.evaluateJavascript(script) { result ->
                    if (cont.isActive) cont.resume(result)
                }
            }
        }

    private suspend fun log(level: LogLevel, tag: String, message: String) {
        withContext(Dispatchers.IO) {
            DeepSurveyApp.instance.database.logDao().insert(
                SurveyLog(level = level, tag = tag, message = message)
            )
        }
    }
}
