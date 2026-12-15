package com.deepsurvey.ai.automation

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ScreenSnapshot(
    val packageName: String,
    val texts: List<String>,
    val clickableTexts: List<String>,
    val hasEditText: Boolean,
    val contentHash: Int,
    val timestamp: Long = System.currentTimeMillis()
)

class SurveyAccessibilityService : AccessibilityService() {

    private var lastEventTimeMs = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString().orEmpty()
        if (pkg == packageName) return

        val now = System.currentTimeMillis()
        if (now - lastEventTimeMs < 500L && event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            return
        }
        lastEventTimeMs = now

        val root = rootInActiveWindow ?: return
        val texts = mutableListOf<String>()
        val clickableTexts = mutableListOf<String>()
        var hasEditText = false

        traverseNode(root, texts, clickableTexts) { node ->
            if (node.className?.toString()?.contains("EditText") == true) {
                hasEditText = true
            }
        }

        val hash = texts.joinToString("|").hashCode()
        val prev = _latestSnapshot.value
        if (prev == null || prev.contentHash != hash) {
            _latestSnapshot.value = ScreenSnapshot(
                packageName = event.packageName?.toString().orEmpty(),
                texts = texts.distinct(),
                clickableTexts = clickableTexts.distinct(),
                hasEditText = hasEditText,
                contentHash = hash
            )
        }
    }

    override fun onInterrupt() {
        _isConnected.value = false
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        _isConnected.value = false
    }

    private fun traverseNode(
        node: AccessibilityNodeInfo?,
        texts: MutableList<String>,
        clickableTexts: MutableList<String>,
        onNode: (AccessibilityNodeInfo) -> Unit
    ) {
        if (node == null) return
        onNode(node)
        val text = node.text?.toString()?.trim()
            ?: node.contentDescription?.toString()?.trim()
        if (!text.isNullOrBlank()) {
            texts.add(text)
            if (node.isClickable || node.isCheckable) {
                clickableTexts.add(text)
            }
        }
        for (i in 0 until node.childCount) {
            traverseNode(node.getChild(i), texts, clickableTexts, onNode)
        }
    }

    fun clickNodeByText(targetText: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val matches = root.findAccessibilityNodeInfosByText(targetText)
        for (node in matches) {
            var current: AccessibilityNodeInfo? = node
            while (current != null) {
                if (current.isClickable) {
                    return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                }
                current = current.parent
            }
        }
        return false
    }

    fun setTextInFirstEditText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val editNode = findFirstEditText(root) ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return editNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun findFirstEditText(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.className?.toString()?.contains("EditText") == true && node.isEditable) {
            return node
        }
        for (i in 0 until node.childCount) {
            val found = findFirstEditText(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    fun scrollForward(): Boolean {
        val root = rootInActiveWindow ?: return false
        return performScrollOnScrollable(root)
    }

    private fun performScrollOnScrollable(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        if (node.isScrollable) {
            return node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
        }
        for (i in 0 until node.childCount) {
            if (performScrollOnScrollable(node.getChild(i))) return true
        }
        return false
    }

    fun getNodeBoundsByText(targetText: String): Rect? {
        val root = rootInActiveWindow ?: return null
        val node = root.findAccessibilityNodeInfosByText(targetText).firstOrNull() ?: return null
        val rect = Rect()
        node.getBoundsInScreen(rect)
        return rect
    }

    companion object {
        @Volatile
        var instance: SurveyAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _latestSnapshot = MutableStateFlow<ScreenSnapshot?>(null)
        val latestSnapshot: StateFlow<ScreenSnapshot?> = _latestSnapshot.asStateFlow()
    }
}
