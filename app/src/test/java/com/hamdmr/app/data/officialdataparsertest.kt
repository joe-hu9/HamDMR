package com.hamdmr.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class OfficialDataParserTest {
    @Test
    fun parsesBrandMeisterMasters() {
        val json = """
            [
              {"id":4602,"country":"CN","address":"43.129.83.124"},
              {"id":91,"country":"World-wide","address":"185.4.134.95"},
              {"id":0,"country":"bad","address":"1.2.3.4"},
              {"id":2022,"country":"GR","address":""}
            ]
        """.trimIndent()
        val masters = OfficialDataParser.parseMasters(json)
        assertEquals(2, masters.size)
        assertEquals(91, masters[0].id)
        assertEquals(4602, masters[1].id)
        assertEquals("CN", masters[1].country)
        assertEquals("43.129.83.124", masters[1].address)
    }

    @Test
    fun parsesBrandMeisterTalkgroups() {
        val json = """{"91":"World-wide","460":"China","46001":"National Multi mode","bad":"Ignored","0":"zero"}"""
        val talkgroups = OfficialDataParser.parseTalkgroups(json)
        assertEquals(listOf(91, 460, 46001), talkgroups.map { it.id })
        assertEquals("World-wide", talkgroups[0].name)
        assertEquals("National Multi mode", talkgroups[2].name)
    }

    @Test
    fun parsesRadioIdUser() {
        val json = """{"count":1,"page":1,"pages":1,"per_page":200,"results":[{"account_unvalidated":0,"account_validation_status":"validated","callsign":"N7HLN","city":"East Helena","country":"United States","fname":"Lyle","has_valid_callsign":"0","has_valid_email":0,"id":3100001,"lastheard":"Sat, 14 May 2022 15:05:36 GMT","lastmaster":null,"lastsource":null,"lasttg":"219","name":"Lyle","radio_id":3100001,"state":"Montana","surname":""}]}"""
        val user = OfficialDataParser.parseUser(json, 3100001)
        assertNotNull(user)
        assertEquals("N7HLN", user!!.callsign)
        assertEquals("Lyle", user.name)
        assertEquals("United States", user.country)
        assertNull(OfficialDataParser.parseUser("""{"count":0,"results":[]}""", 9999999))
        assertNull(OfficialDataParser.parseUser(json, 123))
    }

    @Test
    fun persistCodec_roundTripsLogAndCaches() {
        val entries = listOf(
            CallLogEntry("a", 1000L, 2000L, 3100001, "N7HLN", 91, "World-wide", CallDirection.RX),
            CallLogEntry("b", 3000L, null, 4601234, "", 460, "China", CallDirection.TX)
        )
        val restored = PersistCodec.decodeLog(PersistCodec.encodeLog(entries))
        assertEquals(entries, restored)

        val masters = listOf(MasterServer(91, "World-wide", "185.4.134.95"), MasterServer(4602, "CN", "43.129.83.124"))
        assertEquals(masters, PersistCodec.decodeMasters(PersistCodec.encodeMasters(masters)))

        val tgs = listOf(Talkgroup(91, "World-wide"), Talkgroup(460, "China"))
        assertEquals(tgs, PersistCodec.decodeTalkgroups(PersistCodec.encodeTalkgroups(tgs)))

        val calls = mapOf(3100001 to "N7HLN", 4601234 to "BG7ABC")
        assertEquals(calls, PersistCodec.decodeCallsigns(PersistCodec.encodeCallsigns(calls)))

        assertEquals(emptyList<CallLogEntry>(), PersistCodec.decodeLog("not json"))
        assertEquals(emptyMap<Int, String>(), PersistCodec.decodeCallsigns(null))
    }
}
