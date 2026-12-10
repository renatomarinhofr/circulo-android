package br.com.circulo.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ScreeningPolicyTest {
    private val now = 1_800_000_000_000L

    @Test fun `new installation allows calls until explicitly activated`() {
        assertDecision(CallDecision.ALLOW, ProtectionSettings())
    }

    @Test fun `active protection rejects an incoming telephone call delivered by Telecom`() {
        assertDecision(CallDecision.BLOCK, ProtectionSettings(enabled = true))
    }

    @Test fun `temporary pause allows calls`() {
        assertDecision(CallDecision.ALLOW, ProtectionSettings(enabled = true, pauseUntilMillis = now + 1))
    }

    @Test fun `pause expires at the exact deadline without relying on an alarm or open app`() {
        assertDecision(CallDecision.BLOCK, ProtectionSettings(enabled = true, pauseUntilMillis = now))
    }

    @Test fun `expired pause still allows calls if user disabled protection`() {
        assertDecision(CallDecision.ALLOW, ProtectionSettings(enabled = false, pauseUntilMillis = now - 1))
    }

    @Test fun `outgoing calls are never rejected`() {
        assertEquals(CallDecision.ALLOW, ScreeningPolicy.decide(ProtectionSettings(enabled = true), now, false, "tel"))
    }

    @Test fun `emergency calls are never rejected even when protection is active`() {
        val result = ScreeningPolicy.evaluate(
            ScreeningInput(
                settings = ProtectionSettings(enabled = true),
                nowMillis = now,
                direction = CallDirection.INCOMING,
                scheme = "tel",
                rawNumber = "190",
                isEmergency = true,
            ),
        )
        assertEquals(CallDecision.ALLOW, result.decision)
        assertEquals(CallAllowReason.EMERGENCY, result.allowReason)
    }

    @Test fun `OEM DIRECTION_UNKNOWN incoming calls are still blocked when active`() {
        val result = ScreeningPolicy.evaluate(
            ScreeningInput(
                settings = ProtectionSettings(enabled = true),
                nowMillis = now,
                direction = CallDirection.UNKNOWN,
                scheme = "tel",
                rawNumber = "+5511999990000",
            ),
        )
        assertEquals(CallDecision.BLOCK, result.decision)
        assertEquals(CallBlockReason.OUTSIDE_CONTACTS, result.blockReason)
    }

    @Test fun `case-insensitive tel and VoLTE sip schemes are blocked when outside contacts`() {
        listOf("tel", "TEL", "sip", "sips", "SIP").forEach { scheme ->
            val result = ScreeningPolicy.evaluate(
                ScreeningInput(
                    settings = ProtectionSettings(enabled = true),
                    nowMillis = now,
                    direction = CallDirection.INCOMING,
                    scheme = scheme,
                    rawNumber = "+5511999990000",
                ),
            )
            assertEquals("Expected $scheme to block", CallDecision.BLOCK, result.decision)
        }
    }

    @Test fun `non-telephony schemes like https are not rejected`() {
        val result = ScreeningPolicy.evaluate(
            ScreeningInput(
                settings = ProtectionSettings(enabled = true),
                nowMillis = now,
                direction = CallDirection.INCOMING,
                scheme = "https",
                rawNumber = "example.com",
            ),
        )
        assertEquals(CallDecision.ALLOW, result.decision)
        assertEquals(CallAllowReason.UNSUPPORTED_SCHEME, result.allowReason)
    }

    @Test fun `hidden or restricted calls with null handle are blocked when blockHiddenNumbers is enabled`() {
        val result = ScreeningPolicy.evaluate(
            ScreeningInput(
                settings = ProtectionSettings(enabled = true, blockHiddenNumbers = true),
                nowMillis = now,
                direction = CallDirection.INCOMING,
                scheme = null,
                rawNumber = null,
                presentationAllowed = false,
            ),
        )
        assertEquals(CallDecision.BLOCK, result.decision)
        assertEquals(CallBlockReason.HIDDEN_NUMBER, result.blockReason)
    }

    @Test fun `hidden calls are allowed when user explicitly turns off blockHiddenNumbers`() {
        val result = ScreeningPolicy.evaluate(
            ScreeningInput(
                settings = ProtectionSettings(enabled = true, blockHiddenNumbers = false),
                nowMillis = now,
                direction = CallDirection.INCOMING,
                scheme = null,
                rawNumber = null,
                presentationAllowed = false,
            ),
        )
        assertEquals(CallDecision.ALLOW, result.decision)
        assertEquals(CallAllowReason.HIDDEN_ALLOWED, result.allowReason)
    }

    @Test fun `strict contacts mode allows saved contact and blocks unknown number`() {
        val allowed = ScreeningPolicy.evaluate(
            ScreeningInput(
                settings = ProtectionSettings(enabled = true),
                nowMillis = now,
                direction = CallDirection.INCOMING,
                scheme = "tel",
                rawNumber = "+5511987654321",
                strictContactsChecked = true,
                contactMatch = ContactMatchResult(matched = true, contactName = "Maria"),
            ),
        )
        assertEquals(CallDecision.ALLOW, allowed.decision)
        assertEquals("Maria", allowed.matchedContactName)

        val blocked = ScreeningPolicy.evaluate(
            ScreeningInput(
                settings = ProtectionSettings(enabled = true),
                nowMillis = now,
                direction = CallDirection.INCOMING,
                scheme = "tel",
                rawNumber = "+5521987654321",
                strictContactsChecked = true,
                contactMatch = ContactMatchResult(matched = false),
            ),
        )
        assertEquals(CallDecision.BLOCK, blocked.decision)
        assertEquals(CallBlockReason.OUTSIDE_CONTACTS, blocked.blockReason)
    }

    @Test fun `fallback layer never blocks a numbered call unless strict contacts were checked`() {
        val safeAllow = ScreeningPolicy.evaluate(
            ScreeningInput(
                settings = ProtectionSettings(enabled = true),
                nowMillis = now,
                direction = CallDirection.INCOMING,
                scheme = "tel",
                rawNumber = "+5511987654321",
                strictContactsChecked = false,
                fromFallbackLayer = true,
            ),
        )
        assertEquals(CallDecision.ALLOW, safeAllow.decision)

        val fallbackBlocked = ScreeningPolicy.evaluate(
            ScreeningInput(
                settings = ProtectionSettings(enabled = true),
                nowMillis = now,
                direction = CallDirection.INCOMING,
                scheme = "tel",
                rawNumber = "+5521987654321",
                strictContactsChecked = true,
                contactMatch = ContactMatchResult(matched = false),
                fromFallbackLayer = true,
            ),
        )
        assertEquals(CallDecision.BLOCK, fallbackBlocked.decision)
        assertEquals(CallBlockReason.FALLBACK_OUTSIDE_CONTACTS, fallbackBlocked.blockReason)
    }

    private fun assertDecision(expected: CallDecision, settings: ProtectionSettings) {
        assertEquals(expected, ScreeningPolicy.decide(settings, now, true, "tel"))
    }
}
