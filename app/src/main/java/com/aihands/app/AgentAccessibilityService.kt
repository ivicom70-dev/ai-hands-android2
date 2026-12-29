package com.aihands.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONObject

class AgentAccessibilityService : AccessibilityService() {

    companion object {
        var instance: AgentAccessibilityService? = null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    fun executeCommand(json: JSONObject): String {
        val action = json.optString("action", "")
        return when (action) {
            "home" -> {
                performGlobalAction(GLOBAL_ACTION_HOME)
                "OK: home"
            }
            "back" -> {
                performGlobalAction(GLOBAL_ACTION_BACK)
                "OK: back"
            }
            "recents" -> {
                performGlobalAction(GLOBAL_ACTION_RECENTS)
                "OK: recents"
            }
            "open_app" -> {
                val pkg = json.optString("package", "")
                val intent = packageManager.getLaunchIntentForPackage(pkg)
                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(intent)
                    "OK: opened $pkg"
                } else {
                    "ERROR: app not found ($pkg)"
                }
            }
            "click" -> {
                val x = json.optDouble("x", 0.0).toFloat()
                val y = json.optDouble("y", 0.0).toFloat()
                performClick(x, y)
                "OK: click ($x, $y)"
            }
            "swipe" -> {
                val x1 = json.optDouble("x1", 0.0).toFloat()
                val y1 = json.optDouble("y1", 0.0).toFloat()
                val x2 = json.optDouble("x2", 0.0).toFloat()
                val y2 = json.optDouble("y2", 0.0).toFloat()
                val dur = json.optLong("duration_ms", 300L)
                performSwipe(x1, y1, x2, y2, dur)
                "OK: swipe"
            }
            "input_text" -> {
                val text = json.optString("text", "")
                inputTextToFocused(text)
            }
            "sequence" -> {
                val steps = json.optJSONArray("steps")
                val results = mutableListOf<String>()
                if (steps != null) {
                    for (i in 0 until steps.length()) {
                        val step = steps.optJSONObject(i) ?: continue
                        results.add(executeCommand(step))
                        Thread.sleep(600)
                    }
                }
                "OK: sequence -> ${results.joinToString("; ")}"
            }
            else -> "ERROR: unknown action '$action'"
        }
    }

    private fun performClick(x: Float, y: Float) {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 100)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        dispatchGesture(gesture, null, null)
    }

    private fun performSwipe(x1: Float, y1: Float, x2: Float, y2: Float, duration: Long) {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, duration)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        dispatchGesture(gesture, null, null)
    }

    private fun inputTextToFocused(text: String): String {
        val root = rootInActiveWindow ?: return "ERROR: no active window"
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: return "ERROR: no focused input field"
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        return "OK: text set"
    }
}
