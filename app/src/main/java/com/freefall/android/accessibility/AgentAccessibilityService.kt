package com.freefall.android.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.util.DisplayMetrics
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.freefall.android.agent.ScreenElement
import com.freefall.android.agent.ScreenSnapshot

class AgentAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: AgentAccessibilityService? = null
            private set

        fun isEnabled(): Boolean = instance != null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Snapshots are pulled on demand by the agent loop.
    }

    override fun onInterrupt() {
        // No continuous audio/gesture state to tear down.
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    fun captureSnapshot(): ScreenSnapshot {
        val dm: DisplayMetrics = resources.displayMetrics
        val root = rootInActiveWindow ?: return ScreenSnapshot(
            packageName = "unknown",
            width = dm.widthPixels,
            height = dm.heightPixels,
            elements = emptyList()
        )
        val pkg = root.packageName?.toString() ?: "unknown"
        val items = mutableListOf<ScreenElement>()
        var nextId = 0

        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 25 || items.size >= 160) return
            val text = node.text?.toString().orEmpty().trim()
            val desc = node.contentDescription?.toString().orEmpty().trim()
            val clickable = node.isClickable
            val editable = node.isEditable
            if (text.isNotEmpty() || desc.isNotEmpty() || clickable || editable) {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (rect.width() > 0 && rect.height() > 0 && node.isVisibleToUser) {
                    items.add(
                        ScreenElement(
                            id = nextId++,
                            text = text,
                            contentDesc = desc,
                            className = node.className?.toString().orEmpty(),
                            clickable = clickable,
                            editable = editable,
                            centerX = rect.centerX(),
                            centerY = rect.centerY(),
                            bounds = "${rect.left},${rect.top},${rect.right},${rect.bottom}"
                        )
                    )
                }
            }
            for (i in 0 until node.childCount) {
                walk(node.getChild(i), depth + 1)
            }
        }

        walk(root, 0)
        return ScreenSnapshot(pkg, dm.widthPixels, dm.heightPixels, items)
    }

    fun performTap(x: Int, y: Int): Boolean {
        val path = Path().apply { moveTo(x.toFloat(), y.toFloat()) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 90)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    fun performScroll(direction: String): Boolean {
        val dm = resources.displayMetrics
        val cx = dm.widthPixels / 2f
        val startY = if (direction == "up") dm.heightPixels * 0.30f else dm.heightPixels * 0.75f
        val endY = if (direction == "up") dm.heightPixels * 0.75f else dm.heightPixels * 0.30f
        val path = Path().apply {
            moveTo(cx, startY)
            lineTo(cx, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, 280)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun performType(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: findFirstEditable(root, 0)
            ?: return false

        target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
        if (node == null || depth > 25) return null
        if (node.isEditable && node.isVisibleToUser) return node
        for (i in 0 until node.childCount) {
            val found = findFirstEditable(node.getChild(i), depth + 1)
            if (found != null) return found
        }
        return null
    }

    fun pressBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun pressHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    fun openAppByHint(hint: String): Boolean {
        val cleanHint = hint.lowercase().trim()
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val matches = pm.queryIntentActivities(intent, 0)
        val target = matches.firstOrNull {
            val label = it.loadLabel(pm).toString().lowercase()
            val pkg = it.activityInfo.packageName.lowercase()
            label == cleanHint || pkg.contains(cleanHint) || label.contains(cleanHint)
        } ?: return false
        val launch = pm.getLaunchIntentForPackage(target.activityInfo.packageName) ?: return false
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(launch)
        return true
    }
}
