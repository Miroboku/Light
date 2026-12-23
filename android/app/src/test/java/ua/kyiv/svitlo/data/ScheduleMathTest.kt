package ua.kyiv.svitlo.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ScheduleMathTest {

    @Test
    fun toHalves_decodesAllDtekCodes() {
        val hours = mapOf(
            1 to "yes",
            2 to "no",
            3 to "first",
            4 to "second",
            5 to "maybe",
            6 to "mfirst",
            7 to "msecond"
        )
        val halves = ScheduleMath.toHalves(hours)
        assertEquals(48, halves.size)
        assertEquals(listOf(PowerState.ON, PowerState.ON), halves.subList(0, 2))
        assertEquals(listOf(PowerState.OFF, PowerState.OFF), halves.subList(2, 4))
        assertEquals(listOf(PowerState.OFF, PowerState.ON), halves.subList(4, 6))
        assertEquals(listOf(PowerState.ON, PowerState.OFF), halves.subList(6, 8))
        assertEquals(listOf(PowerState.MAYBE, PowerState.MAYBE), halves.subList(8, 10))
        assertEquals(listOf(PowerState.MAYBE, PowerState.ON), halves.subList(10, 12))
        assertEquals(listOf(PowerState.ON, PowerState.MAYBE), halves.subList(12, 14))
        assertEquals(listOf(PowerState.UNKNOWN, PowerState.UNKNOWN), halves.subList(14, 16))
    }

    @Test
    fun parseKyivJson_extractsGpv11AndGroups() {
        val sampleJson = """
            {
              "lastUpdated": "2026-12-23T06:15:57.118Z",
              "lastUpdateStatus": {"ok": true},
              "attention": {"text": "Екстрені відключення"},
              "fact": {
                "update": "23.12.2026 06:46",
                "data": {
                  "1797976800": {
                    "GPV1.1": {
                      "1": "second", "2": "no", "3": "no", "4": "no", "5": "no",
                      "6": "yes", "7": "yes", "8": "yes", "9": "no", "10": "no",
                      "11": "no", "12": "no", "13": "no", "14": "no", "15": "no",
                      "16": "first", "17": "yes", "18": "second", "19": "no", "20": "no",
                      "21": "no", "22": "no", "23": "no", "24": "no"
                    },
                    "GPV10.1": {"1": "yes"},
                    "GPV2.1": {"1": "yes"}
                  }
                }
              },
              "preset": {
                "data": {
                  "GPV1.1": {
                    "1": {"1": "yes", "2": "yes", "3": "yes", "4": "yes", "5": "yes", "6": "yes", "7": "yes", "8": "yes", "9": "yes", "10": "yes", "11": "yes", "12": "yes", "13": "yes", "14": "yes", "15": "yes", "16": "yes", "17": "yes", "18": "yes", "19": "yes", "20": "yes", "21": "yes", "22": "yes", "23": "yes", "24": "yes"}
                  }
                },
                "sch_names": {
                  "GPV1.1": "Черга 1.1",
                  "GPV1.2": "Черга 1.2"
                }
              }
            }
        """.trimIndent()

        val parsed = MirrorParser.parse(sampleJson)
        assertEquals("23.12.2026 06:46", parsed.factUpdate)
        assertEquals("Екстрені відключення", parsed.attentionText)
        assertEquals(listOf("GPV1.1", "GPV2.1", "GPV10.1"), ScheduleMath.groupList(parsed))

        val sched = ScheduleMath.groupSchedule(parsed, Config.DEFAULT_GROUP)
        val date = LocalDate.of(2026, 12, 23)
        val today = ScheduleMath.daySchedule(sched, date)
        assertEquals(DaySource.FACT, today.source)
        val summary = ScheduleMath.offSummary(today.halves)
        assertEquals(3, summary.offRuns.size)
        assertEquals("00:30–05:00", ScheduleMath.rangeText(summary.offRuns[0]))
        assertEquals("08:00–15:30", ScheduleMath.rangeText(summary.offRuns[1]))
        assertEquals("17:30–24:00", ScheduleMath.rangeText(summary.offRuns[2]))
    }

    @Test
    fun periodModel_computesNextTransitionAndEvents() {
        val halves = MutableList(48) { PowerState.ON }
        // Outage 10:00-13:00 (indices 20..25)
        for (i in 20..25) halves[i] = PowerState.OFF
        // Outage 18:00-21:00 (indices 36..41)
        for (i in 36..41) halves[i] = PowerState.OFF

        val today = DaySchedule(DaySource.FACT, halves)
        val tomorrow = DaySchedule(DaySource.NONE, List(48) { PowerState.UNKNOWN })

        // At 09:15 (555 min) -> ON, next OFF at 10:00 (600 min)
        val model = ScheduleMath.periodModel(today, tomorrow, 9 * 60 + 15)
        assertEquals(PowerState.ON, model.current)
        assertEquals(600, model.nextMin)
        assertEquals(PowerState.OFF, model.nextState)
        assertEquals("Вимкнення о 10:00", ScheduleMath.nextText(model))
        assertTrue(model.events.isNotEmpty())
        assertEquals(13 * 60, model.events[0].atMin)
        assertEquals(PowerState.ON, model.events[0].state)
    }

    @Test
    fun offDiff_reportsAddedAndRemovedRanges() {
        val oldH = MutableList(48) { PowerState.ON }.apply {
            for (i in 4..7) this[i] = PowerState.OFF // 02:00-04:00
        }
        val newH = MutableList(48) { PowerState.ON }.apply {
            for (i in 10..13) this[i] = PowerState.OFF // 05:00-07:00
        }
        val diff = ScheduleMath.offDiff(oldH, newH)
        assertEquals(listOf("05:00–07:00"), diff.added)
        assertEquals(listOf("02:00–04:00"), diff.removed)
    }

    @Test
    fun encodeDecode_roundTrips() {
        val sample = List(48) { i ->
            when (i % 4) {
                0 -> PowerState.ON
                1 -> PowerState.OFF
                2 -> PowerState.MAYBE
                else -> PowerState.UNKNOWN
            }
        }
        val encoded = ScheduleMath.encodeHalves(sample)
        assertEquals(48, encoded.length)
        assertEquals(sample, ScheduleMath.decodeHalves(encoded))
    }

    @Test
    fun updateRank_and_shortStamp_formatProperly() {
        assertEquals(202612230646L, ScheduleMath.updateRank("23.12.2026 06:46"))
        assertEquals("23.12, 06:46", ScheduleMath.shortStamp("23.12.2026 06:46"))
        assertNotNull(ScheduleMath.kyivNow())
    }

    @Test
    fun appUpdater_comparesVersionsCorrectly() {
        assertTrue(AppUpdater.isNewerVersion("v1.0.1", "1.0.0"))
        assertTrue(AppUpdater.isNewerVersion("1.2.0", "1.1.9"))
        assertTrue(AppUpdater.isNewerVersion("2.0.0", "1.9.9"))
        assertTrue(!AppUpdater.isNewerVersion("v1.0.0", "1.0.0"))
        assertTrue(!AppUpdater.isNewerVersion("1.0.0", "1.0.1"))
    }

    @Test
    fun appUpdater_parsesAssetAndBodyFallbackUrls() {
        val withAsset = """
            {
              "tag_name": "v1.1.0",
              "name": "v1.1.0",
              "body": "Нові можливості",
              "assets": [
                {"name": "svitlo-kyiv-v1.1.0.apk", "browser_download_url": "https://github.com/Miroboku/Light/releases/download/v1.1.0/svitlo-kyiv-v1.1.0.apk"}
              ]
            }
        """.trimIndent()
        val parsedAsset = AppUpdater.parseLatestRelease(withAsset)
        assertNotNull(parsedAsset)
        assertEquals("1.1.0", parsedAsset!!.versionName)
        assertEquals(
            "https://github.com/Miroboku/Light/releases/download/v1.1.0/svitlo-kyiv-v1.1.0.apk",
            parsedAsset.apkUrl
        )

        val withBodyUrl = """
            {
              "tag_name": "v1.0.1",
              "name": "v1.0.1",
              "body": "Завантажити: https://github.com/Miroboku/Light/raw/main/apk/svitlo-kyiv-v1.0.1.apk",
              "assets": []
            }
        """.trimIndent()
        val parsedBody = AppUpdater.parseLatestRelease(withBodyUrl)
        assertNotNull(parsedBody)
        assertEquals(
            "https://github.com/Miroboku/Light/raw/main/apk/svitlo-kyiv-v1.0.1.apk",
            parsedBody!!.apkUrl
        )
    }

    @Test
    fun yasnoApi_parsesScheduleAppliesAndHalfHours() {
        val sample = """
            {
              "1.1": {
                "today": {
                  "slots": [
                    {"start": 0, "end": 30, "type": "NotPlanned"},
                    {"start": 30, "end": 300, "type": "Definite"},
                    {"start": 300, "end": 1350, "type": "NotPlanned"},
                    {"start": 1350, "end": 1440, "type": "Definite"}
                  ],
                  "date": "2026-12-23T00:00:00+02:00",
                  "status": "ScheduleApplies"
                },
                "tomorrow": {
                  "slots": [],
                  "date": "2026-12-24T00:00:00+02:00",
                  "status": "WaitingForSchedule"
                },
                "updatedOn": "2026-12-23T11:30:00+00:00"
              }
            }
        """.trimIndent()
        val payload = YasnoApi.parsePlannedOutages(sample, fetchedAtMs = 1798025400000L)
        assertTrue(!payload.emergencyShutdowns)
        assertEquals(1, payload.factDays.size)
        val hours = payload.factDays.values.first()["GPV1.1"]
        assertNotNull(hours)
        assertEquals("second", hours!![1])
        assertEquals("no", hours[2])
        assertEquals("yes", hours[6])
        assertEquals("second", hours[23])
        assertEquals("no", hours[24])
    }

    @Test
    fun yasnoApi_detectsEmergencyShutdowns() {
        val sample = """
            {
              "1.1": {
                "today": {"slots": [], "date": "2026-12-23T00:00:00+02:00", "status": "EmergencyShutdowns"},
                "tomorrow": {"slots": [], "date": "2026-12-24T00:00:00+02:00", "status": "EmergencyShutdowns"},
                "updatedOn": "2026-12-23T06:00:00+00:00"
              }
            }
        """.trimIndent()
        val payload = YasnoApi.parsePlannedOutages(sample)
        assertTrue(payload.emergencyShutdowns)
        assertTrue(payload.factDays.isEmpty())
    }

    @Test
    fun mirrorParser_serializeRoundTripsDirectSource() {
        val original = MirrorData(
            lastUpdatedIso = "2026-12-23T12:00:00Z",
            lastUpdatedEpochMs = 1798027200000L,
            lastUpdateOk = true,
            attentionText = "Тестове повідомлення",
            factUpdate = "23.12.2026 14:00",
            factDays = mapOf(1797976800L to mapOf("GPV1.1" to mapOf(1 to "yes", 2 to "no"))),
            presetDays = mapOf("GPV1.1" to mapOf(1 to mapOf(1 to "yes"))),
            schNames = mapOf("GPV1.1" to "Черга 1.1"),
            directSource = true
        )
        val parsed = MirrorParser.parse(MirrorParser.serialize(original))
        assertEquals(original.factUpdate, parsed.factUpdate)
        assertEquals(original.attentionText, parsed.attentionText)
        assertEquals(true, parsed.directSource)
        assertEquals("no", parsed.factDays[1797976800L]?.get("GPV1.1")?.get(2))
    }
}
