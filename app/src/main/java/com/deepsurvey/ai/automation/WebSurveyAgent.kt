package com.deepsurvey.ai.automation

import android.webkit.WebView
import com.deepsurvey.ai.DeepSurveyApp
import com.deepsurvey.ai.data.local.LogLevel
import com.deepsurvey.ai.data.local.PendingQuestion
import com.deepsurvey.ai.data.local.ProfileCategory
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

    suspend fun runStep(webView: WebView, onStatus: (String) -> Unit) {
        val app = DeepSurveyApp.instance
        val snapshot = extractDomSnapshot(webView) ?: return

        if (snapshot.hasCaptcha) {
            onStatus("CAPTCHA detected — please complete it manually in the browser.")
            log(LogLevel.WARN, "WebAgent", "CAPTCHA detected on ${snapshot.url}; waiting for manual completion.")
            return
        }

        if (snapshot.needsLogin) {
            onStatus("Sign in to your GameTame account to continue.")
            return
        }

        if (snapshot.pageHash == lastProcessedHash && snapshot.pageHash != 0) {
            // Same page; if we're on a hub with no question, cycle to next route
            if (snapshot.question.isBlank() && snapshot.surveyLinks.isEmpty()) {
                visitNextConfiguredRoute(webView, onStatus)
            }
            return
        }

        // Case 1: Active survey question detected
        if (snapshot.question.isNotBlank() && (snapshot.options.isNotEmpty() || snapshot.hasTextInput)) {
            lastProcessedHash = snapshot.pageHash
            app.storage.surveysDetected += 1
            onStatus("Analyzing: ${snapshot.question.take(45)}...")

            val profile = withContext(Dispatchers.IO) { app.database.profileDao().getAll() }
            val result = app.analyzer.analyzeQuestion(snapshot.question, snapshot.options, profile)

            result.onSuccess { output ->
                app.storage.questionsAnalyzed += 1
                val res = output.result
                log(
                    LogLevel.AI_DECISION,
                    "WebAgent",
                    "Q: ${res.question} | Ans: ${res.suggestedAnswer} | Conf: ${res.confidence}"
                )

                val lowConf = res.confidence < app.storage.minConfidence
                if (res.requiresUserInput || res.suggestedAnswer.isNullOrBlank() || lowConf) {
                    app.storage.clarificationsNeeded += 1
                    val qText = res.question.ifBlank { snapshot.question }
                    withContext(Dispatchers.IO) {
                        val pendingDao = app.database.pendingQuestionDao()
                        if (!pendingDao.existsByQuestion(qText)) {
                            pendingDao.insert(
                                PendingQuestion(
                                    question = qText,
                                    category = ProfileCategory.GENERAL,
                                    hint = snapshot.options.take(3).joinToString(" / "),
                                    source = "survey"
                                )
                            )
                        }
                    }
                    onStatus("Dropped question (queued in Profile): ${qText.take(35)}")
                    return@onSuccess
                }

                val answer = res.suggestedAnswer
                onStatus("Answering: $answer")
                val clicked = applyAnswerInDom(webView, answer, res.type == "text_input")
                if (clicked && app.storage.autoClickNext) {
                    delay(app.storage.actionDelayMs)
                    clickNextInDom(webView)
                }
            }.onFailure { err ->
                onStatus("AI Error: ${err.message}")
                log(LogLevel.ERROR, "WebAgent", "AI failure: ${err.message}")
            }
            return
        }

        // Case 2: On GameTame listing / hub page -> open a survey link or cycle route
        if (snapshot.surveyLinks.isNotEmpty()) {
            lastProcessedHash = snapshot.pageHash
            val target = snapshot.surveyLinks.first()
            onStatus("Opening survey section: ${target.take(40)}")
            log(LogLevel.INFO, "WebAgent", "Navigating to survey link: $target")
            withContext(Dispatchers.Main) {
                webView.loadUrl(target)
            }
            return
        }

        lastProcessedHash = snapshot.pageHash
        visitNextConfiguredRoute(webView, onStatus)
    }

    private suspend fun visitNextConfiguredRoute(webView: WebView, onStatus: (String) -> Unit) {
        val routes = DeepSurveyApp.instance.storage.gameTameRoutes
            .split(",")
            .map { it.trim() }
            .filter { it.startsWith("http") }
        if (routes.isEmpty()) return

        val nextUrl = routes[routeIndex % routes.size]
        routeIndex++
        onStatus("Visiting: $nextUrl")
        withContext(Dispatchers.Main) {
            webView.loadUrl(nextUrl)
        }
    }

    private suspend fun extractDomSnapshot(webView: WebView): WebPageSnapshot? {
        val js = """
            (function() {
                try {
                    const bodyText = (document.body ? document.body.innerText : '') || '';
                    const lower = bodyText.toLowerCase();
                    const hasCaptcha = !!(
                        document.querySelector('iframe[src*="recaptcha"], iframe[src*="hcaptcha"], iframe[src*="turnstile"], .g-recaptcha, .h-captcha') ||
                        lower.includes('verify you are human') ||
                        lower.includes('i am not a robot')
                    );
                    const needsLogin = !!(
                        document.querySelector('input[type="password"]') &&
                        (lower.includes('sign in') || lower.includes('log in') || lower.includes('login'))
                    );

                    const qCandidates = Array.from(document.querySelectorAll('h1, h2, h3, legend, .question, [class*="question"], p, label'))
                        .map(el => (el.innerText || '').trim())
                        .filter(t => t.length > 8 && t.length < 300);
                    const question = qCandidates.find(t => t.includes('?')) || qCandidates[0] || '';

                    const optionEls = Array.from(document.querySelectorAll('label, [role="radio"], [role="checkbox"], button, .option, [class*="option"], [class*="answer"]'));
                    const navWords = ['next', 'continue', 'submit', 'back', 'previous', 'login', 'sign in', 'register', 'menu'];
                    const options = Array.from(new Set(
                        optionEls
                            .map(el => (el.innerText || '').trim())
                            .filter(t => t.length > 0 && t.length < 120 && t !== question && !navWords.includes(t.toLowerCase()))
                    )).slice(0, 15);

                    const hasTextInput = !!document.querySelector('input[type="text"]:not([name*="search"]), textarea');

                    const surveyLinks = Array.from(document.querySelectorAll('a[href]'))
                        .map(a => a.href)
                        .filter(href => href && href.startsWith('http') && (
                            href.toLowerCase().includes('survey') ||
                            href.toLowerCase().includes('offer') ||
                            href.toLowerCase().includes('earn')
                        ))
                        .slice(0, 5);

                    return JSON.stringify({
                        url: window.location.href,
                        title: document.title || '',
                        hasCaptcha: hasCaptcha,
                        needsLogin: needsLogin,
                        question: question,
                        options: options,
                        hasTextInput: hasTextInput,
                        surveyLinks: surveyLinks
                    });
                } catch (e) {
                    return JSON.stringify({ url: window.location.href, error: String(e) });
                }
            })();
        """.trimIndent()

        val raw = evalJs(webView, js) ?: return null
        return runCatching {
            val clean = if (raw.startsWith("\"") && raw.endsWith("\"")) {
                gson.fromJson(raw, String::class.java)
            } else raw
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
                const el = document.querySelector('input[type="text"]:not([name*="search"]), textarea');
                if (!el) return false;
                el.focus();
                el.value = $escaped;
                el.dispatchEvent(new Event('input', { bubbles: true }));
                el.dispatchEvent(new Event('change', { bubbles: true }));
                return true;
            })();
            """.trimIndent()
        } else {
            """
            (function() {
                const target = $escaped.toLowerCase();
                const els = Array.from(document.querySelectorAll('label, [role="radio"], [role="checkbox"], button, .option, [class*="option"], [class*="answer"], span, div'));
                const match = els.find(el => (el.innerText || '').trim().toLowerCase() === target)
                    || els.find(el => (el.innerText || '').trim().toLowerCase().includes(target));
                if (!match) return false;
                match.click();
                const input = match.querySelector('input[type="radio"], input[type="checkbox"]');
                if (input) {
                    input.checked = true;
                    input.dispatchEvent(new Event('change', { bubbles: true }));
                }
                return true;
            })();
            """.trimIndent()
        }
        return evalJs(webView, js) == "true"
    }

    private suspend fun clickNextInDom(webView: WebView): Boolean {
        val js = """
            (function() {
                const labels = ['next', 'continue', 'submit', 'proceed', 'done'];
                const btns = Array.from(document.querySelectorAll('button, input[type="submit"], input[type="button"], a[role="button"]'));
                const match = btns.find(b => {
                    const txt = (b.innerText || b.value || '').trim().toLowerCase();
                    return labels.some(l => txt === l || txt.includes(l));
                });
                if (!match) return false;
                match.click();
                return true;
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
