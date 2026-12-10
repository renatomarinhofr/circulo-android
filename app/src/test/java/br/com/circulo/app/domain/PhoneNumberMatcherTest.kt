package br.com.circulo.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneNumberMatcherTest {
    private val contacts = PhoneNumberMatcher.buildIndex(
        listOf(
            entry("Maria SP", "+55 11 98765-4321"),
            entry("Joao Antigo SP", "11 8123-4567"),
            entry("Fixo SP", "(11) 3456-7890"),
            entry("Local Sem DDD", "99111-2222"),
            entry("Clinica CSP", "015 21 97777-8888"),
            entry("Banco 0800", "0800 729 0722"),
            entry("Central 4004", "4004-0001"),
            entry("Amigo EUA", "+1 650-555-0142"),
        ),
    )

    @Test fun `matches exact E164 Brazilian mobile`() {
        val hit = contacts.findMatch("+5511987654321")
        assertTrue(hit.matched)
        assertEquals("Maria SP", hit.contactName)
    }

    @Test fun `matches Brazilian mobile across formatting, +55, leading 0, and carrier selection code`() {
        listOf(
            "5511987654321",
            "011987654321",
            "11987654321",
            "01511987654321",
            "02111987654321",
            "04111987654321",
            "sip:+5511987654321@ims.mnc005.mcc724.3gppnetwork.org",
            "tel:+5511987654321;phone-context=+55",
        ).forEach { incoming ->
            val hit = contacts.findMatch(incoming)
            assertTrue("Expected $incoming to match Maria SP", hit.matched)
            assertEquals("Maria SP", hit.contactName)
        }
    }

    @Test fun `blocks spammer from DIFFERENT DDD sharing exact same last 7 and 9 digits`() {
        // The classic Brazil Android MIN_MATCH=7 loophole: Maria is DDD 11, caller is DDD 21 / 31 / 41.
        listOf(
            "+5521987654321",
            "21987654321",
            "021987654321",
            "01521987654321",
            "+5531987654321",
            "+5541987654321",
            "+5511997654321", // same last 7 digits, different 8th digit
        ).forEach { spammer ->
            assertFalse("Expected $spammer to be BLOCKED (not in contacts)", contacts.findMatch(spammer).matched)
        }
    }

    @Test fun `matches Brazilian mobile 9th-digit migration ONLY within same DDD`() {
        assertTrue(contacts.findMatch("+5511981234567").matched)
        assertEquals("Joao Antigo SP", contacts.findMatch("11981234567").contactName)
        // Different DDD with same 8 digits must NOT match!
        assertFalse(contacts.findMatch("+5521981234567").matched)
        assertFalse(contacts.findMatch("+552181234567").matched)
    }

    @Test fun `does not invent 9th digit for Brazilian landlines`() {
        assertTrue(contacts.findMatch("+551134567890").matched)
        assertFalse(contacts.findMatch("+5511934567890").matched)
        assertFalse(contacts.findMatch("+552134567890").matched)
    }

    @Test fun `matches contact saved with carrier CSP prefix when carrier delivers E164`() {
        val hit = contacts.findMatch("+5521977778888")
        assertTrue(hit.matched)
        assertEquals("Clinica CSP", hit.contactName)
        assertFalse(contacts.findMatch("+5511977778888").matched)
    }

    @Test fun `matches contact saved without DDD only on full subscriber digits, never 7-digit tail`() {
        assertTrue(contacts.findMatch("+5511991112222").matched)
        assertTrue(contacts.findMatch("991112222").matched)
        // 7-digit tail collision must NOT match
        assertFalse(contacts.findMatch("+5511981112222").matched)
    }

    @Test fun `matches 0800 and 4004 strictly and blocks unknown 0303 telemarketing`() {
        assertTrue(contacts.findMatch("08007290722").matched)
        assertTrue(contacts.findMatch("+5508007290722").matched)
        assertTrue(contacts.findMatch("40040001").matched)
        assertFalse(contacts.findMatch("03031234567").matched)
        assertFalse(contacts.findMatch("08007290723").matched)
    }

    @Test fun `matches international contacts strictly and never collides with Brazilian numbers`() {
        assertTrue(contacts.findMatch("+16505550142").matched)
        assertTrue(contacts.findMatch("0016505550142").matched)
        assertFalse(contacts.findMatch("+16505550143").matched)
        assertFalse(contacts.findMatch("+55655550142").matched)
    }

    @Test fun `matches Brazilian CSP contact even when device SIM reports non-BR country`() {
        val hit = contacts.findMatch("01511987654321", defaultCountryIso = "US")
        assertTrue(hit.matched)
        assertEquals("Maria SP", hit.contactName)
        assertFalse(contacts.findMatch("01521987654321", defaultCountryIso = "US").matched)
    }

    @Test fun `index size counts unique phone numbers without double counting`() {
        assertEquals(8, contacts.size)
    }

    private fun entry(name: String, raw: String) = ContactEntry(
        displayName = name,
        rawNumber = raw,
        parsed = PhoneNumberMatcher.parse(raw, "BR"),
    )
}
