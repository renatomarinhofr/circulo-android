package br.com.circulo.app.screening

import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import android.util.Log
import br.com.circulo.app.CirculoApplication
import br.com.circulo.app.domain.CallBlockReason
import br.com.circulo.app.domain.CallDecision
import br.com.circulo.app.domain.CallDirection
import br.com.circulo.app.domain.ContactMatchResult
import br.com.circulo.app.domain.PhoneNumberMatcher
import br.com.circulo.app.domain.ScreeningInput
import br.com.circulo.app.domain.ScreeningPolicy
import kotlinx.coroutines.launch

/**
 * Layer 1 call blocker using Android's official CallScreeningService API.
 *
 * Key hardening fixes over v1.1.0:
 * - Evaluates both DIRECTION_INCOMING and OEM/VoLTE DIRECTION_UNKNOWN calls (only skips OUTGOING).
 * - Always calls respondToCall() promptly (including for outgoing/allowed calls).
 * - Handles tel/sip/sips (case-insensitive), gatewayInfo fallback, and hidden/restricted handles.
 * - Explicitly protects emergency callbacks and emergency numbers.
 * - Uses strict local ContactRepository verification when READ_CONTACTS is granted so Android's
 *   loose 7-digit / synced-directory matching cannot let spam numbers slip through.
 * - Runs under Direct Boot via Device-Protected ProtectionPreferences.
 */
class CirculoScreeningService : CallScreeningService() {
    override fun onScreenCall(callDetails: Call.Details) {
        val direction = when (callDetails.callDirection) {
            Call.Details.DIRECTION_OUTGOING -> CallDirection.OUTGOING
            Call.Details.DIRECTION_INCOMING -> CallDirection.INCOMING
            else -> CallDirection.UNKNOWN
        }

        if (direction == CallDirection.OUTGOING) {
            respondToCall(callDetails, allowResponse())
            return
        }

        val app = application as CirculoApplication
        val now = System.currentTimeMillis()
        val settings = app.preferences.current()

        val primaryHandle = callDetails.handle ?: callDetails.gatewayInfo?.originalAddress
        val rawNumber = primaryHandle?.schemeSpecificPart
        val scheme = primaryHandle?.scheme
        val presentationAllowed = callDetails.handlePresentation == TelecomManager.PRESENTATION_ALLOWED
        val isEmergency = isEmergencyCall(callDetails, rawNumber)

        val contactMatch = if (!isEmergency && presentationAllowed && !rawNumber.isNullOrBlank()) {
            app.contacts.matchIfPermitted(rawNumber)
        } else {
            null
        }

        val result = ScreeningPolicy.evaluate(
            ScreeningInput(
                settings = settings,
                nowMillis = now,
                direction = direction,
                scheme = scheme,
                rawNumber = rawNumber,
                presentationAllowed = presentationAllowed,
                isEmergency = isEmergency,
                strictContactsChecked = contactMatch != null,
                contactMatch = contactMatch ?: ContactMatchResult(matched = false),
                fromFallbackLayer = false,
            ),
        )

        val blocked = result.decision == CallDecision.BLOCK

        // Respond immediately before any SQLite I/O. Telecom enforces a 5-second timeout.
        respondToCall(callDetails, if (blocked) blockResponse() else allowResponse())

        val displayNumber = if (presentationAllowed) {
            PhoneNumberMatcher.extractDialable(rawNumber).ifBlank { rawNumber.orEmpty() }
        } else {
            ""
        }
        val blockReason = result.blockReason ?: CallBlockReason.OUTSIDE_CONTACTS
        val eventDetail = when {
            blocked -> blockReason.label
            result.matchedContactName?.isNotBlank() == true -> "Permitida · ${result.matchedContactName}"
            else -> result.allowReason?.label ?: "Permitida"
        }

        app.historyScope.launch {
            try {
                if (blocked && settings.keepHistory) {
                    app.history.record(displayNumber, now, blockReason)
                }
                if (settings.keepHistory) {
                    app.history.recordEvent(displayNumber, now, blocked, eventDetail)
                }
            } catch (_: RuntimeException) {
                // Never log phone numbers. Process death or Direct Boot can skip best-effort history.
                Log.w("Circulo", "Não foi possível guardar o registro local da chamada.")
            }
        }
    }

    private fun isEmergencyCall(callDetails: Call.Details, rawNumber: String?): Boolean {
        if (callDetails.hasProperty(Call.Details.PROPERTY_EMERGENCY_CALLBACK_MODE) ||
            callDetails.hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL)
        ) {
            return true
        }
        val dialable = PhoneNumberMatcher.extractDialable(rawNumber)
        if (dialable.isEmpty()) return false
        return try {
            getSystemService(TelephonyManager::class.java)?.isEmergencyNumber(dialable) == true
        } catch (_: RuntimeException) {
            false
        }
    }

    private fun blockResponse(): CallResponse = CallResponse.Builder()
        .setDisallowCall(true)
        .setRejectCall(true)
        .setSkipCallLog(false)
        .setSkipNotification(true)
        .build()

    private fun allowResponse(): CallResponse = CallResponse.Builder()
        .setDisallowCall(false)
        .build()
}
