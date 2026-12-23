package com.mitra.assistant

import com.mitra.assistant.ai.ActionSafetyPolicy
import com.mitra.assistant.data.CommandIntent
import com.mitra.assistant.data.Direction
import com.mitra.assistant.data.SafetyLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionSafetyPolicyTest {

    @Test
    fun blocksPaymentsAndPasswords() {
        assertEquals(SafetyLevel.BLOCKED, ActionSafetyPolicy.evaluate(CommandIntent.PaymentAction("Pay 100")))
        assertEquals(SafetyLevel.BLOCKED, ActionSafetyPolicy.evaluate(CommandIntent.EnterText("1234", "UPI PIN")))
        assertEquals(SafetyLevel.BLOCKED, ActionSafetyPolicy.evaluate(CommandIntent.TapElement("Enter OTP")))
    }

    @Test
    fun requiresConfirmationForSensitiveActions() {
        assertEquals(
            SafetyLevel.REQUIRES_CONFIRMATION,
            ActionSafetyPolicy.evaluate(CommandIntent.SendMessage("WhatsApp", "Ravi", "Hi"))
        )
        assertEquals(
            SafetyLevel.REQUIRES_CONFIRMATION,
            ActionSafetyPolicy.evaluate(CommandIntent.DeleteAction("Delete photo"))
        )
        assertEquals(
            SafetyLevel.REQUIRES_CONFIRMATION,
            ActionSafetyPolicy.evaluate(CommandIntent.MakeCall("Mom"))
        )
        assertEquals(
            SafetyLevel.REQUIRES_CONFIRMATION,
            ActionSafetyPolicy.evaluate(CommandIntent.TapElement("Confirm Payment"))
        )
    }

    @Test
    fun allowsSafeActionsDirectly() {
        assertEquals(SafetyLevel.SAFE, ActionSafetyPolicy.evaluate(CommandIntent.OpenApp("YouTube")))
        assertEquals(SafetyLevel.SAFE, ActionSafetyPolicy.evaluate(CommandIntent.AdjustVolume(Direction.UP)))
        assertEquals(SafetyLevel.SAFE, ActionSafetyPolicy.evaluate(CommandIntent.NavigateBack))
        assertTrue(ActionSafetyPolicy.isSensitiveUiLabel("Delete"))
    }
}
