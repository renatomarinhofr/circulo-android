package br.com.circulo.app.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.UserManager
import android.provider.ContactsContract
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import br.com.circulo.app.domain.ContactEntry
import br.com.circulo.app.domain.ContactIndex
import br.com.circulo.app.domain.ContactMatchResult
import br.com.circulo.app.domain.PhoneNumberMatcher
import java.util.Locale

/**
 * 100% local, memory-only index over the device's ContactsContract phone numbers.
 * Never persists contacts to disk or leaves the device.
 */
class ContactRepository(private val context: Context) {
    @Volatile
    private var cachedIndex: ContactIndex? = null

    @Volatile
    private var cachedAtMillis: Long = 0L

    @Volatile
    private var observerRegistered = false

    private val lock = Any()

    fun hasReadContactsPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    fun isUserUnlocked(): Boolean =
        context.getSystemService(UserManager::class.java)?.isUserUnlocked ?: true

    fun defaultCountryIso(): String {
        val tm = context.getSystemService(TelephonyManager::class.java)
        val sim = tm?.simCountryIso?.takeIf { it.length == 2 }
        val net = tm?.networkCountryIso?.takeIf { it.length == 2 }
        val loc = Locale.getDefault().country.takeIf { it.length == 2 }
        return (sim ?: net ?: loc ?: "BR").uppercase(Locale.ROOT)
    }

    fun invalidate() {
        cachedIndex = null
        cachedAtMillis = 0L
    }

    /**
     * Checks whether [rawNumber] matches an actual contact on the device using strict
     * Brazil-aware DDD & subscriber matching. Returns null if READ_CONTACTS is missing
     * or if the device is still locked in Direct Boot.
     */
    fun matchIfPermitted(rawNumber: String?): ContactMatchResult? {
        if (!hasReadContactsPermission() || !isUserUnlocked()) return null
        val index = loadOrGetIndex()
        return index.findMatch(rawNumber, defaultCountryIso())
    }

    fun contactEntryCount(): Int {
        if (!hasReadContactsPermission() || !isUserUnlocked()) return 0
        return loadOrGetIndex().size
    }

    private fun loadOrGetIndex(): ContactIndex {
        val now = System.currentTimeMillis()
        val existing = cachedIndex
        if (existing != null && now - cachedAtMillis < CACHE_TTL_MILLIS) {
            return existing
        }
        synchronized(lock) {
            val current = cachedIndex
            if (current != null && System.currentTimeMillis() - cachedAtMillis < CACHE_TTL_MILLIS) {
                return current
            }
            ensureObserverRegistered()
            val country = defaultCountryIso()
            val entries = queryAllPhoneEntries(country)
            val built = PhoneNumberMatcher.buildIndex(entries)
            cachedIndex = built
            cachedAtMillis = System.currentTimeMillis()
            return built
        }
    }

    private fun ensureObserverRegistered() {
        if (observerRegistered) return
        try {
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    invalidate()
                }
            }
            context.contentResolver.registerContentObserver(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                true,
                observer,
            )
            observerRegistered = true
        } catch (_: RuntimeException) {
            // Safe fallback: TTL refresh still keeps contacts fresh.
        }
    }

    private fun queryAllPhoneEntries(defaultCountryIso: String): List<ContactEntry> {
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER,
        )
        val result = ArrayList<ContactEntry>(256)
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                null,
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val normalizedCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER)
                while (cursor.moveToNext()) {
                    val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                    val raw = if (numberCol >= 0) cursor.getString(numberCol).orEmpty() else ""
                    val normalized = if (normalizedCol >= 0) cursor.getString(normalizedCol).orEmpty() else ""
                    if (raw.isNotBlank()) {
                        result.add(
                            ContactEntry(
                                displayName = name,
                                rawNumber = raw,
                                parsed = PhoneNumberMatcher.parse(raw, defaultCountryIso),
                            ),
                        )
                    }
                    if (normalized.isNotBlank() && normalized != raw) {
                        result.add(
                            ContactEntry(
                                displayName = name,
                                rawNumber = normalized,
                                parsed = PhoneNumberMatcher.parse(normalized, defaultCountryIso),
                            ),
                        )
                    }
                }
            }
        } catch (_: SecurityException) {
            return emptyList()
        } catch (_: RuntimeException) {
            return emptyList()
        }
        return result
    }

    private companion object {
        const val CACHE_TTL_MILLIS = 60_000L
    }
}
