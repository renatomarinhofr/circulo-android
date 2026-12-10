package br.com.circulo.app.domain

data class ProtectionSettings(
    val enabled: Boolean = false,
    val pauseUntilMillis: Long = 0L,
    val keepHistory: Boolean = true,
    val haptics: Boolean = true,
    val appearance: Appearance = Appearance.SYSTEM,
    val blockHiddenNumbers: Boolean = true,
    val fallbackShieldEnabled: Boolean = true,
) {
    fun isBlockingAt(nowMillis: Long): Boolean = enabled && pauseUntilMillis <= nowMillis
    fun isPausedAt(nowMillis: Long): Boolean = enabled && pauseUntilMillis > nowMillis
}

enum class Appearance { SYSTEM, LIGHT, DARK }
enum class CallDecision { ALLOW, BLOCK }
enum class CallDirection { INCOMING, OUTGOING, UNKNOWN }

enum class CallBlockReason(val label: String) {
    OUTSIDE_CONTACTS("Fora da agenda"),
    HIDDEN_NUMBER("Número oculto ou restrito"),
    FALLBACK_OUTSIDE_CONTACTS("Escudo reforçado · fora da agenda"),
    FALLBACK_HIDDEN_NUMBER("Escudo reforçado · número oculto"),
}

enum class CallAllowReason(val label: String) {
    OUTGOING("Chamada de saída"),
    EMERGENCY("Número de emergência"),
    PROTECTION_OFF("Proteção desligada"),
    PROTECTION_PAUSED("Proteção em pausa"),
    IN_CONTACTS("Salvo na agenda"),
    HIDDEN_ALLOWED("Números ocultos liberados"),
    UNSUPPORTED_SCHEME("Canal fora da telefonia"),
}

data class ScreeningInput(
    val settings: ProtectionSettings,
    val nowMillis: Long,
    val direction: CallDirection,
    val scheme: String?,
    val rawNumber: String?,
    val presentationAllowed: Boolean = true,
    val isEmergency: Boolean = false,
    val strictContactsChecked: Boolean = false,
    val contactMatch: ContactMatchResult = ContactMatchResult(matched = false),
    val fromFallbackLayer: Boolean = false,
)

data class ScreeningResult(
    val decision: CallDecision,
    val blockReason: CallBlockReason? = null,
    val allowReason: CallAllowReason? = null,
    val matchedContactName: String? = null,
)

/**
 * Evaluates whether an incoming call delivered by CallScreeningService (Layer 1)
 * or FallbackCallReceiver (Layer 2) should be allowed or blocked.
 *
 * Key guarantees:
 * 1. Outgoing and emergency calls are NEVER blocked.
 * 2. Both INCOMING and OEM/VoLTE DIRECTION_UNKNOWN calls are evaluated.
 * 3. Supports tel, sip, sips (case-insensitive) and hidden/null handles on Telecom calls.
 * 4. When READ_CONTACTS is granted (strictContactsChecked=true), applies strict Brazil-aware
 *    contact verification so loose 7-digit/cross-DDD matches cannot slip through.
 */
object ScreeningPolicy {
    private val TELEPHONY_SCHEMES = setOf("tel", "sip", "sips")

    fun evaluate(input: ScreeningInput): ScreeningResult {
        if (input.direction == CallDirection.OUTGOING) {
            return ScreeningResult(CallDecision.ALLOW, allowReason = CallAllowReason.OUTGOING)
        }
        if (input.isEmergency) {
            return ScreeningResult(CallDecision.ALLOW, allowReason = CallAllowReason.EMERGENCY)
        }
        if (!input.settings.enabled) {
            return ScreeningResult(CallDecision.ALLOW, allowReason = CallAllowReason.PROTECTION_OFF)
        }
        if (input.settings.isPausedAt(input.nowMillis)) {
            return ScreeningResult(CallDecision.ALLOW, allowReason = CallAllowReason.PROTECTION_PAUSED)
        }

        val normalizedScheme = input.scheme?.trim()?.lowercase()
        val dialable = PhoneNumberMatcher.extractDialable(input.rawNumber)
        val isHiddenOrMissing = !input.presentationAllowed || dialable.isEmpty()

        // Explicitly reject unknown non-telephony schemes (e.g., https) only when a scheme was provided.
        if (normalizedScheme != null && normalizedScheme !in TELEPHONY_SCHEMES) {
            return ScreeningResult(CallDecision.ALLOW, allowReason = CallAllowReason.UNSUPPORTED_SCHEME)
        }

        if (isHiddenOrMissing) {
            return if (input.settings.blockHiddenNumbers) {
                val reason = if (input.fromFallbackLayer) {
                    CallBlockReason.FALLBACK_HIDDEN_NUMBER
                } else {
                    CallBlockReason.HIDDEN_NUMBER
                }
                ScreeningResult(CallDecision.BLOCK, blockReason = reason)
            } else {
                ScreeningResult(CallDecision.ALLOW, allowReason = CallAllowReason.HIDDEN_ALLOWED)
            }
        }

        // Strict local contact check when READ_CONTACTS is granted.
        if (input.strictContactsChecked) {
            if (input.contactMatch.matched) {
                return ScreeningResult(
                    decision = CallDecision.ALLOW,
                    allowReason = CallAllowReason.IN_CONTACTS,
                    matchedContactName = input.contactMatch.contactName,
                )
            }
            val reason = if (input.fromFallbackLayer) {
                CallBlockReason.FALLBACK_OUTSIDE_CONTACTS
            } else {
                CallBlockReason.OUTSIDE_CONTACTS
            }
            return ScreeningResult(CallDecision.BLOCK, blockReason = reason)
        }

        // Safety guard: Layer 2 (BroadcastReceiver) must NEVER reject a numbered call without READ_CONTACTS.
        if (input.fromFallbackLayer) {
            return ScreeningResult(CallDecision.ALLOW, allowReason = CallAllowReason.IN_CONTACTS)
        }

        // Layer 1 without READ_CONTACTS: Telecom only delivers calls it did not find in Contacts.
        return ScreeningResult(CallDecision.BLOCK, blockReason = CallBlockReason.OUTSIDE_CONTACTS)
    }

    /** Backwards-compatible convenience entry point used by existing call sites and tests. */
    fun decide(
        settings: ProtectionSettings,
        nowMillis: Long,
        incoming: Boolean,
        scheme: String?,
        rawNumber: String? = "5511999990000",
    ): CallDecision = evaluate(
        ScreeningInput(
            settings = settings,
            nowMillis = nowMillis,
            direction = if (incoming) CallDirection.INCOMING else CallDirection.OUTGOING,
            scheme = scheme,
            rawNumber = rawNumber,
        ),
    ).decision
}
