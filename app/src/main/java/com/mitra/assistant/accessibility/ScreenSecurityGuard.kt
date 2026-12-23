package com.mitra.assistant.accessibility

import android.app.KeyguardManager
import android.content.Context
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Blocks automated screen actions on lock screens, password fields,
 * authentication dialogs, and payment/banking flows.
 */
object ScreenSecurityGuard {

    private val protectedPackageHints = listOf(
        "phonepe", "gpay", "paisa", "paytm", "bhim", "cred",
        "hdfc", "icici", "sbi", "axis", "kotak", "yono",
        "paypal", "stripe", "authenticator", "bitwarden", "1password", "keepass",
        "biometric", "lockscreen", "keyguard"
    )

    private val protectedTextHints = listOf(
        "enter pin", "upi pin", "enter password", "verify it's you",
        "confirm payment", "fingerprint", "face unlock", "one-time password", "enter otp"
    )

    fun isDeviceLocked(context: Context): Boolean {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return km?.isKeyguardLocked ?: false
    }

    fun isProtectedPackage(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        val lower = packageName.lowercase()
        return protectedPackageHints.any { lower.contains(it) }
    }

    fun isPasswordNode(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        if (node.isPassword) return true
        val hint = node.hintText?.toString().orEmpty().lowercase()
        val desc = node.contentDescription?.toString().orEmpty().lowercase()
        val viewId = node.viewIdResourceName.orEmpty().lowercase()
        val indicators = listOf("password", "passcode", "pin", "otp", "cvv")
        return indicators.any { hint.contains(it) || desc.contains(it) || viewId.contains(it) }
    }

    fun hasProtectedScreenText(root: AccessibilityNodeInfo?): Boolean {
        if (root == null) return false
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 120) {
            val node = queue.removeFirst()
            visited++
            val text = node.text?.toString().orEmpty().lowercase()
            val desc = node.contentDescription?.toString().orEmpty().lowercase()
            if (protectedTextHints.any { text.contains(it) || desc.contains(it) }) {
                return true
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return false
    }
}
