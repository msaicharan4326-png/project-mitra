package com.mitra.assistant.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.graphics.Path
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.mitra.assistant.data.RuntimeState
import com.mitra.assistant.data.ScrollDirection
import java.util.Locale

data class ScreenActionResult(
    val ok: Boolean,
    val message: String
)

/**
 * User-enabled Accessibility Service providing permitted Android screen control:
 * - Navigate back, home, recents, notifications
 * - System screenshot (Android 9+, respects FLAG_SECURE automatically)
 * - Scroll up/down (action first, gesture swipe fallback)
 * - Tap accessible UI elements by text/content description
 * - Enter text into non-password editable fields
 *
 * Security:
 * - Never interacts with lock screens, password fields, or payment/auth packages.
 */
class MitraAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        RuntimeState.refreshPermissions(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally minimal: we only inspect the screen on explicit user command.
    }

    override fun onInterrupt() {
        // No continuous queued actions to interrupt.
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        RuntimeState.refreshPermissions(this)
        super.onDestroy()
    }

    fun performBack(): ScreenActionResult =
        if (performGlobalAction(GLOBAL_ACTION_BACK)) {
            ScreenActionResult(true, "Went back.")
        } else {
            ScreenActionResult(false, "Could not perform back action.")
        }

    fun performHome(): ScreenActionResult =
        if (performGlobalAction(GLOBAL_ACTION_HOME)) {
            ScreenActionResult(true, "Returned to home screen.")
        } else {
            ScreenActionResult(false, "Could not go home.")
        }

    fun performRecents(): ScreenActionResult =
        if (performGlobalAction(GLOBAL_ACTION_RECENTS)) {
            ScreenActionResult(true, "Opened recent apps.")
        } else {
            ScreenActionResult(false, "Could not open recent apps.")
        }

    fun openNotifications(): ScreenActionResult =
        if (performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)) {
            ScreenActionResult(true, "Opened notifications.")
        } else {
            ScreenActionResult(false, "Could not open notifications.")
        }

    fun takeSystemScreenshot(): ScreenActionResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return ScreenActionResult(false, "System screenshot via Accessibility requires Android 9 or newer.")
        }
        val ok = performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
        return if (ok) {
            ScreenActionResult(true, "Screenshot triggered.")
        } else {
            ScreenActionResult(false, "Screenshot was blocked by the system or this screen is secure.")
        }
    }

    fun scroll(direction: ScrollDirection): ScreenActionResult {
        if (ScreenSecurityGuard.isDeviceLocked(this)) {
            return ScreenActionResult(false, "Device is locked. Unlock your phone first.")
        }
        val root = rootInActiveWindow
        if (root != null && ScreenSecurityGuard.isProtectedPackage(root.packageName?.toString())) {
            return ScreenActionResult(false, "Blocked on protected banking or authentication app.")
        }

        // 1. Try native accessibility scroll on scrollable node
        val action = if (direction == ScrollDirection.DOWN) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        val scrollable = root?.let { findScrollableNode(it) }
        if (scrollable != null && scrollable.performAction(action)) {
            return ScreenActionResult(
                true,
                if (direction == ScrollDirection.DOWN) "Scrolled down." else "Scrolled up."
            )
        }

        // 2. Fallback to smooth gesture swipe
        val dm = resources.displayMetrics
        val x = dm.widthPixels * 0.5f
        val startY = if (direction == ScrollDirection.DOWN) dm.heightPixels * 0.72f else dm.heightPixels * 0.30f
        val endY = if (direction == ScrollDirection.DOWN) dm.heightPixels * 0.28f else dm.heightPixels * 0.75f

        val path = Path().apply {
            moveTo(x, startY)
            lineTo(x, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 280L))
            .build()

        val dispatched = dispatchGesture(gesture, null, null)
        return if (dispatched) {
            ScreenActionResult(
                true,
                if (direction == ScrollDirection.DOWN) "Scrolled down." else "Scrolled up."
            )
        } else {
            ScreenActionResult(false, "Unable to scroll on this screen.")
        }
    }

    fun tapElementByText(targetText: String): ScreenActionResult {
        if (ScreenSecurityGuard.isDeviceLocked(this)) {
            return ScreenActionResult(false, "Device is locked. Unlock your phone first.")
        }
        val root = rootInActiveWindow
            ?: return ScreenActionResult(false, "No active window available to inspect.")

        if (ScreenSecurityGuard.isProtectedPackage(root.packageName?.toString()) ||
            ScreenSecurityGuard.hasProtectedScreenText(root)
        ) {
            return ScreenActionResult(
                false,
                "For your security, Mitra does not interact with payment, password, or authentication screens."
            )
        }

        val query = targetText.trim().lowercase(Locale.ROOT)
        val match = findNodeByText(root, query, exact = true)
            ?: findNodeByText(root, query, exact = false)
            ?: return ScreenActionResult(false, "Could not find \"$targetText\" on screen.")

        // Walk up to nearest clickable ancestor
        var clickable: AccessibilityNodeInfo? = match
        while (clickable != null && !clickable.isClickable) {
            clickable = clickable.parent
        }
        val targetNode = clickable ?: match
        val clicked = targetNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        return if (clicked) {
            ScreenActionResult(true, "Tapped \"$targetText\".")
        } else {
            ScreenActionResult(false, "Found \"$targetText\", but it could not be tapped.")
        }
    }

    fun enterText(text: String, targetHint: String? = null): ScreenActionResult {
        if (ScreenSecurityGuard.isDeviceLocked(this)) {
            return ScreenActionResult(false, "Device is locked. Unlock your phone first.")
        }
        val root = rootInActiveWindow
            ?: return ScreenActionResult(false, "No active window available.")

        if (ScreenSecurityGuard.isProtectedPackage(root.packageName?.toString())) {
            return ScreenActionResult(
                false,
                "For your security, Mitra does not type into banking or authentication apps."
            )
        }

        val targetNode = if (!targetHint.isNullOrBlank()) {
            findEditableNodeByHint(root, targetHint.lowercase(Locale.ROOT))
        } else {
            root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                ?.takeIf { it.isEditable }
                ?: findFirstEditableNode(root)
        } ?: return ScreenActionResult(false, "No text input field found on screen.")

        if (ScreenSecurityGuard.isPasswordNode(targetNode)) {
            return ScreenActionResult(
                false,
                "For your security, Mitra never enters text into password, PIN, or OTP fields."
            )
        }

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = targetNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        return if (ok) {
            ScreenActionResult(true, "Entered text into field.")
        } else {
            ScreenActionResult(false, "Could not enter text into this field.")
        }
    }

    private fun findScrollableNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 200) {
            val node = queue.removeFirst()
            visited++
            if (node.isScrollable) return node
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun findNodeByText(
        root: AccessibilityNodeInfo,
        queryLower: String,
        exact: Boolean
    ): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 300) {
            val node = queue.removeFirst()
            visited++
            val text = node.text?.toString().orEmpty().trim().lowercase(Locale.ROOT)
            val desc = node.contentDescription?.toString().orEmpty().trim().lowercase(Locale.ROOT)
            val matched = if (exact) {
                text == queryLower || desc == queryLower
            } else {
                (text.isNotEmpty() && text.contains(queryLower)) ||
                    (desc.isNotEmpty() && desc.contains(queryLower))
            }
            if (matched) return node
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun findEditableNodeByHint(
        root: AccessibilityNodeInfo,
        hintLower: String
    ): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 200) {
            val node = queue.removeFirst()
            visited++
            if (node.isEditable) {
                val hint = node.hintText?.toString().orEmpty().lowercase(Locale.ROOT)
                val desc = node.contentDescription?.toString().orEmpty().lowercase(Locale.ROOT)
                if (hint.contains(hintLower) || desc.contains(hintLower)) return node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun findFirstEditableNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 200) {
            val node = queue.removeFirst()
            visited++
            if (node.isEditable) return node
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    companion object {
        @Volatile
        var instance: MitraAccessibilityService? = null
            private set

        fun isEnabled(context: Context): Boolean {
            if (instance != null) return true
            val expected = ComponentName(context, MitraAccessibilityService::class.java).flattenToString()
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabledServices.split(':')
                .any { it.equals(expected, ignoreCase = true) }
        }
    }
}
