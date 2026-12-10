package br.com.circulo.app.domain

/**
 * Pure, Brazil-aware phone number normalizer and strict contact matcher.
 *
 * Why this exists: Android's default PhoneLookup uses right-to-left MIN_MATCH=7 suffix
 * matching and searches auto-synced directories. In Brazil (DDD + 8/9-digit subscriber),
 * that can let numbers from different DDDs or unrelated local collisions slip past Telecom.
 * This matcher requires strict DDD agreement (while still handling +55, carrier selection
 * codes 015/021/031/041, leading trunk 0, VoLTE SIP URIs, and the Brazilian mobile 9th digit).
 */
data class ContactEntry(
    val displayName: String,
    val rawNumber: String,
    val parsed: ParsedPhoneNumber,
)

data class ContactMatchResult(
    val matched: Boolean,
    val contactName: String? = null,
    val matchedNumber: String? = null,
)

sealed interface ParsedPhoneNumber {
    /** Empty, hidden, private, or non-dialable input. */
    data object Empty : ParsedPhoneNumber

    /** Short codes and special service numbers (0303, 0800, 4004, 190, etc.): exact digits only. */
    data class Special(val digits: String) : ParsedPhoneNumber

    /** Brazilian phone number with optional 2-digit DDD and 8- or 9-digit subscriber number. */
    data class Brazil(
        val ddd: String?,
        val subscriber: String,
    ) : ParsedPhoneNumber {
        /** Canonical key for exact DDD + subscriber (or local-only if ddd == null). */
        val key: String get() = if (ddd != null) "$ddd$subscriber" else subscriber

        /** Returns the alternate 8/9-digit mobile variant (same DDD), or null for landlines. */
        fun mobileNineVariant(): String? {
            return when {
                subscriber.length == 9 && subscriber.startsWith('9') && subscriber[1] in '5'..'9' ->
                    subscriber.substring(1)
                subscriber.length == 8 && subscriber[0] in '5'..'9' ->
                    "9$subscriber"
                else -> null
            }
        }
    }

    /** Non-Brazilian international number in normalized E.164 digit form (without leading +). */
    data class International(val digits: String) : ParsedPhoneNumber
}

object PhoneNumberMatcher {
    private val SPECIAL_BR_PREFIXES = listOf("0300", "0303", "0500", "0800", "0900")
    private val NATIONAL_SHORT_PREFIXES = listOf("3003", "3004", "4003", "4004", "4000", "4002")

    /** Extracts a clean dialable string from a raw phone number or SIP/tel URI part. */
    fun extractDialable(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val withoutScheme = raw.trim()
            .removePrefix("tel:").removePrefix("TEL:")
            .removePrefix("sip:").removePrefix("SIP:")
            .removePrefix("sips:").removePrefix("SIPS:")
        val userPart = withoutScheme.substringBefore('@').substringBefore(';').trim()
        val hasPlus = userPart.startsWith('+')
        val digits = buildString(userPart.length) {
            for (ch in userPart) {
                if (ch in '0'..'9') append(ch)
            }
        }
        if (digits.isEmpty()) return ""
        return when {
            hasPlus -> "+$digits"
            digits.startsWith("00") && digits.length >= 10 -> "+${digits.substring(2)}"
            else -> digits
        }
    }

    fun parse(raw: String?, defaultCountryIso: String = "BR"): ParsedPhoneNumber {
        val dialable = extractDialable(raw)
        if (dialable.isEmpty()) return ParsedPhoneNumber.Empty

        val isInternational = dialable.startsWith('+')
        val digits = if (isInternational) dialable.substring(1) else dialable
        if (digits.isEmpty()) return ParsedPhoneNumber.Empty

        // Explicit international number with country code != 55
        if (isInternational && !digits.startsWith("55")) {
            return ParsedPhoneNumber.International(digits)
        }

        val isBrContext = defaultCountryIso.equals("BR", ignoreCase = true) ||
            (isInternational && digits.startsWith("55"))

        if (!isBrContext) {
            return if (digits.length < 7) {
                ParsedPhoneNumber.Special(digits)
            } else {
                ParsedPhoneNumber.International(digits)
            }
        }

        // Brazilian special / non-geographic service numbers (0800, 0303, 0300, 0500, 0900)
        if (!isInternational && SPECIAL_BR_PREFIXES.any { digits.startsWith(it) }) {
            return ParsedPhoneNumber.Special(digits)
        }
        if (digits.startsWith("55") && digits.length >= 12) {
            val afterCountry = digits.substring(2)
            if (SPECIAL_BR_PREFIXES.any { afterCountry.startsWith(it) }) {
                return ParsedPhoneNumber.Special(afterCountry)
            }
        }

        // National 8-digit short codes like 4004-XXXX / 3003-XXXX
        if (!isInternational && digits.length == 8 && NATIONAL_SHORT_PREFIXES.any { digits.startsWith(it) }) {
            return ParsedPhoneNumber.Special(digits)
        }

        // Short service/emergency numbers (< 8 digits)
        if (digits.length < 8) {
            return ParsedPhoneNumber.Special(digits)
        }

        // Strip +55 or 55 prefix when remaining length is valid Brazilian DDD + subscriber (10 or 11 digits)
        if (digits.startsWith("55") && digits.length in 12..13) {
            val national = digits.substring(2)
            if (isValidBrDdd(national.substring(0, 2))) {
                return ParsedPhoneNumber.Brazil(
                    ddd = national.substring(0, 2),
                    subscriber = national.substring(2),
                )
            }
        }

        // Handle Brazilian long-distance with carrier selection code (CSP): 0 + CSP(2) + DDD(2) + 8..9 digits (13..14 total)
        if (!isInternational && digits.startsWith('0') && digits.length in 13..14) {
            val candidateDdd = digits.substring(3, 5)
            val candidateSubscriber = digits.substring(5)
            if (isValidBrDdd(candidateDdd) && candidateSubscriber.length in 8..9) {
                return ParsedPhoneNumber.Brazil(ddd = candidateDdd, subscriber = candidateSubscriber)
            }
        }

        // Handle leading trunk 0 + DDD(2) + 8..9 digits (11..12 total)
        if (!isInternational && digits.startsWith('0') && digits.length in 11..12) {
            val candidateDdd = digits.substring(1, 3)
            val candidateSubscriber = digits.substring(3)
            if (isValidBrDdd(candidateDdd) && candidateSubscriber.length in 8..9) {
                return ParsedPhoneNumber.Brazil(ddd = candidateDdd, subscriber = candidateSubscriber)
            }
        }

        // Standard DDD(2) + 8..9 digits (10..11 total)
        if (!isInternational && digits.length in 10..11 && isValidBrDdd(digits.substring(0, 2))) {
            return ParsedPhoneNumber.Brazil(
                ddd = digits.substring(0, 2),
                subscriber = digits.substring(2),
            )
        }

        // Local Brazilian number saved without DDD (8 or 9 digits)
        if (!isInternational && digits.length in 8..9) {
            return ParsedPhoneNumber.Brazil(ddd = null, subscriber = digits)
        }

        // Fallback: preserve exact normalized digits (e.g., unusual foreign or non-standard number)
        return ParsedPhoneNumber.International(digits)
    }

    fun matches(
        incoming: ParsedPhoneNumber,
        contact: ParsedPhoneNumber,
    ): Boolean {
        if (incoming is ParsedPhoneNumber.Empty || contact is ParsedPhoneNumber.Empty) return false

        return when {
            incoming is ParsedPhoneNumber.Special && contact is ParsedPhoneNumber.Special ->
                incoming.digits == contact.digits

            incoming is ParsedPhoneNumber.International && contact is ParsedPhoneNumber.International ->
                incoming.digits == contact.digits

            incoming is ParsedPhoneNumber.Brazil && contact is ParsedPhoneNumber.Brazil ->
                matchesBrazil(incoming, contact)

            else -> false
        }
    }

    private fun matchesBrazil(incoming: ParsedPhoneNumber.Brazil, contact: ParsedPhoneNumber.Brazil): Boolean {
        // Strict DDD check whenever both sides specify a DDD (eliminates cross-DDD 7-digit collisions!)
        if (incoming.ddd != null && contact.ddd != null && incoming.ddd != contact.ddd) {
            return false
        }
        if (incoming.subscriber == contact.subscriber) return true
        val altIncoming = incoming.mobileNineVariant()
        if (altIncoming != null && altIncoming == contact.subscriber) return true
        return false
    }

    fun isValidBrDdd(ddd: String): Boolean {
        if (ddd.length != 2) return false
        val first = ddd[0]
        val second = ddd[1]
        return first in '1'..'9' && second in '1'..'9'
    }

    /** Fast lookup against an indexed map built by [ContactIndex]. */
    fun buildIndex(entries: List<ContactEntry>): ContactIndex = ContactIndex.from(entries)
}

/**
 * O(1) lookup index over normalized user contacts so screening completes in < 1 ms.
 */
class ContactIndex private constructor(
    private val byExactKey: Map<String, ContactEntry>,
    private val byLocalSubscriber: Map<String, ContactEntry>,
    private val hasBrazilEntries: Boolean,
    val size: Int,
) {

    fun findMatch(rawNumber: String?, defaultCountryIso: String = "BR"): ContactMatchResult {
        val primary = findMatch(PhoneNumberMatcher.parse(rawNumber, defaultCountryIso))
        if (primary.matched) return primary
        if (hasBrazilEntries && !defaultCountryIso.equals("BR", ignoreCase = true)) {
            val brParsed = PhoneNumberMatcher.parse(rawNumber, "BR")
            if (brParsed is ParsedPhoneNumber.Brazil) {
                return findMatch(brParsed)
            }
        }
        return primary
    }

    fun findMatch(parsed: ParsedPhoneNumber): ContactMatchResult {
        when (parsed) {
            ParsedPhoneNumber.Empty -> return ContactMatchResult(matched = false)
            is ParsedPhoneNumber.Special -> {
                val hit = byExactKey["S:${parsed.digits}"]
                return if (hit != null) ContactMatchResult(true, hit.displayName, hit.rawNumber)
                else ContactMatchResult(false)
            }
            is ParsedPhoneNumber.International -> {
                val hit = byExactKey["I:${parsed.digits}"]
                return if (hit != null) ContactMatchResult(true, hit.displayName, hit.rawNumber)
                else ContactMatchResult(false)
            }
            is ParsedPhoneNumber.Brazil -> {
                // 1. Exact DDD + subscriber (and same-DDD mobile 9th-digit variant)
                if (parsed.ddd != null) {
                    val exact = byExactKey["B:${parsed.ddd}:${parsed.subscriber}"]
                        ?: parsed.mobileNineVariant()?.let { byExactKey["B:${parsed.ddd}:$it"] }
                    if (exact != null) {
                        return ContactMatchResult(true, exact.displayName, exact.rawNumber)
                    }
                    // 2. Contact saved locally without DDD: require full 8/9-digit subscriber match (never 7-digit tail!)
                    val localHit = byLocalSubscriber[parsed.subscriber]
                        ?: parsed.mobileNineVariant()?.let { byLocalSubscriber[it] }
                    if (localHit != null) {
                        return ContactMatchResult(true, localHit.displayName, localHit.rawNumber)
                    }
                    return ContactMatchResult(false)
                } else {
                    // Incoming has no DDD: match against local contacts OR exact subscriber match
                    val localHit = byLocalSubscriber[parsed.subscriber]
                        ?: parsed.mobileNineVariant()?.let { byLocalSubscriber[it] }
                    if (localHit != null) {
                        return ContactMatchResult(true, localHit.displayName, localHit.rawNumber)
                    }
                    // Also check if any DDD contact has exact full 8/9-digit subscriber when incoming omitted DDD
                    val dddHit = byExactKey["L:${parsed.subscriber}"]
                        ?: parsed.mobileNineVariant()?.let { byExactKey["L:$it"] }
                    return if (dddHit != null) ContactMatchResult(true, dddHit.displayName, dddHit.rawNumber)
                    else ContactMatchResult(false)
                }
            }
        }
    }

    companion object {
        val EMPTY = ContactIndex(emptyMap(), emptyMap(), hasBrazilEntries = false, size = 0)

        fun from(entries: List<ContactEntry>): ContactIndex {
            val exact = HashMap<String, ContactEntry>(entries.size * 2)
            val local = HashMap<String, ContactEntry>(entries.size)
            val uniqueNumbers = HashSet<String>(entries.size)
            var hasBrazil = false
            for (entry in entries) {
                when (val p = entry.parsed) {
                    ParsedPhoneNumber.Empty -> Unit
                    is ParsedPhoneNumber.Special -> {
                        exact.putIfAbsent("S:${p.digits}", entry)
                        uniqueNumbers.add("S:${p.digits}")
                    }
                    is ParsedPhoneNumber.International -> {
                        exact.putIfAbsent("I:${p.digits}", entry)
                        uniqueNumbers.add("I:${p.digits}")
                    }
                    is ParsedPhoneNumber.Brazil -> {
                        hasBrazil = true
                        if (p.ddd != null) {
                            exact.putIfAbsent("B:${p.ddd}:${p.subscriber}", entry)
                            // Secondary index ONLY used when an incoming call itself has no DDD
                            exact.putIfAbsent("L:${p.subscriber}", entry)
                            uniqueNumbers.add("B:${p.ddd}:${p.subscriber}")
                        } else {
                            local.putIfAbsent(p.subscriber, entry)
                            uniqueNumbers.add("N:${p.subscriber}")
                        }
                    }
                }
            }
            return ContactIndex(exact, local, hasBrazilEntries = hasBrazil, size = uniqueNumbers.size)
        }
    }
}
