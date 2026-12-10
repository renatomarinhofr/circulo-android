package br.com.circulo.app.screening

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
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
 * Layer 2 safety net ("Escudo Reforçado").
 *
 * Catches incoming calls that Android Telecom or OEM dialers do not deliver to CallScreeningService:
 * - Restricted / private / hidden caller IDs (AOSP suppresses them from third-party screening services).
 * - OEM Dual-SIM slot 2 or VoLTE race conditions where the phone starts ringing despite active protection.
 *
 * Safety invariant: only rejects numbered calls when READ_CONTACTS is granted and the device is unlocked,
 * so saved contacts are never disconnected accidentally.
 */
class FallbackCallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
        if (state != TelephonyManager.EXTRA_STATE_RINGING) return

        // On Android 9+, PHONE_STATE fires twice: first without EXTRA_INCOMING_NUMBER, then with it.
        // Ignore the first broadcast so we never confuse a normal call for a hidden number.
        @Suppress("DEPRECATION")
        if (!intent.hasExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)) return

        val app = context.applicationContext as? CirculoApplication ?: return
        val settings = app.preferences.current()
        val now = System.currentTimeMillis()
        if (!settings.fallbackShieldEnabled || !settings.isBlockingAt(now)) return

        if (!hasRequiredFallbackPermissions(context)) return

        @Suppress("DEPRECATION")
        val rawNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
        val dialable = PhoneNumberMatcher.extractDialable(rawNumber)
        val presentationAllowed = dialable.isNotEmpty()
        val isEmergency = dialable.isNotEmpty() && isEmergencyNumber(context, dialable)

        val contactMatch = if (!isEmergency && presentationAllowed) {
            app.contacts.matchIfPermitted(rawNumber)
        } else {
            null
        }

        // If a number is present but we could not verify contacts (e.g., locked), never risk blocking a contact.
        if (presentationAllowed && contactMatch == null) return

        val result = ScreeningPolicy.evaluate(
            ScreeningInput(
                settings = settings,
                nowMillis = now,
                direction = CallDirection.INCOMING,
                scheme = if (presentationAllowed) "tel" else null,
                rawNumber = rawNumber,
                presentationAllowed = presentationAllowed,
                isEmergency = isEmergency,
                strictContactsChecked = contactMatch != null,
                contactMatch = contactMatch ?: ContactMatchResult(matched = false),
                fromFallbackLayer = true,
            ),
        )

        if (result.decision != CallDecision.BLOCK) return

        val ended = endRingingCall(context)
        if (!ended) return

        val reason = result.blockReason ?: CallBlockReason.FALLBACK_OUTSIDE_CONTACTS
        val displayNumber = if (presentationAllowed) dialable else ""

        app.historyScope.launch {
            try {
                if (settings.keepHistory) {
                    app.history.record(displayNumber, now, reason)
                    app.history.recordEvent(displayNumber, now, true, reason.label)
                }
            } catch (_: RuntimeException) {
                Log.w("Circulo", "Não foi possível guardar o bloqueio do escudo reforçado.")
            }
        }
    }

    private fun hasRequiredFallbackPermissions(context: Context): Boolean {
        val required = arrayOf(
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.ANSWER_PHONE_CALLS,
            Manifest.permission.READ_CONTACTS,
        )
        return required.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun isEmergencyNumber(context: Context, dialable: String): Boolean = try {
        context.getSystemService(TelephonyManager::class.java)?.isEmergencyNumber(dialable) == true
    } catch (_: RuntimeException) {
        false
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun endRingingCall(context: Context): Boolean {
        return try {
            context.getSystemService(TelecomManager::class.java)?.endCall() == true
        } catch (_: SecurityException) {
            false
        } catch (_: RuntimeException) {
            false
        }
    }
}
