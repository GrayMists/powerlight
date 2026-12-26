package com.example

import com.example.data.model.DaySchedule
import com.example.data.model.OblenergoCatalog
import com.example.data.model.RegionSchedule
import com.example.data.model.ScheduleStatus
import com.example.data.model.SlotType
import com.example.data.model.TimeSlot
import com.example.data.remote.OblenergoFetcher
import com.example.domain.ScheduleCalculator
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScheduleCalculatorAndParserTest {

    @Test
    fun citySearchMatchesCorrectOblenergoRegion() {
        val irpin = OblenergoCatalog.search("Ірпінь")
        assertEquals(1, irpin.size)
        assertEquals("kyiv_region", irpin.first().id)

        val drohobych = OblenergoCatalog.search("Дрогобич")
        assertEquals(1, drohobych.size)
        assertEquals("lviv", drohobych.first().id)
    }

    @Test
    fun parseUkrainianTextScheduleExtractsOutageWindows() {
        val html = """
            <div>
              <p>Група 1.1. Електроенергії немає з 08:00 до 11:30, з 17:00 до 20:00.</p>
              <p>Група 1.2. Електроенергії немає з 12:00 до 15:00.</p>
            </div>
        """.trimIndent()
        val fetcher = OblenergoFetcher()
        val day = fetcher.parseUkrainianTextSchedule(html, "1.1", "2026-11-20")
        assertEquals(ScheduleStatus.SCHEDULE_APPLIES, day.status)
        val outages = day.outageSlots()
        assertEquals(2, outages.size)
        assertEquals(480, outages[0].startMinute)
        assertEquals(690, outages[0].endMinute)
        assertEquals(1020, outages[1].startMinute)
        assertEquals(1200, outages[1].endMinute)
    }

    @Test
    fun computeUpcomingAlertsRespectsCustomLeadMinutes() {
        val dateIso = "2026-11-20"
        val schedule = RegionSchedule(
            regionId = "kyiv",
            queueId = "1.1",
            today = DaySchedule(
                dateIso = dateIso,
                status = ScheduleStatus.SCHEDULE_APPLIES,
                slots = listOf(
                    TimeSlot(0, 600, SlotType.POWER_ON),
                    TimeSlot(600, 810, SlotType.DEFINITE_OUTAGE), // 10:00 - 13:30
                    TimeSlot(810, 1440, SlotType.POWER_ON)
                )
            ),
            tomorrow = null,
            fetchedAtMillis = 0L,
            providerUpdatedText = null,
            sourceLabel = "Test",
            sourceUrl = "https://example.com"
        )

        val nowAt8am = ScheduleCalculator.dateMinuteToEpochMillis(dateIso, 480)
        // Default 30 minutes -> 09:30 (570 min)
        val alerts30 = ScheduleCalculator.computeUpcomingAlerts(
            schedule = schedule,
            leadMinutes = 30,
            notifyPossible = false,
            nowMillis = nowAt8am
        )
        assertEquals(1, alerts30.size)
        assertEquals(
            ScheduleCalculator.dateMinuteToEpochMillis(dateIso, 570),
            alerts30.first().alertTriggerMillis
        )

        // Custom 45 minutes -> 09:15 (555 min)
        val alerts45 = ScheduleCalculator.computeUpcomingAlerts(
            schedule = schedule,
            leadMinutes = 45,
            notifyPossible = false,
            nowMillis = nowAt8am
        )
        assertEquals(1, alerts45.size)
        assertEquals(
            ScheduleCalculator.dateMinuteToEpochMillis(dateIso, 555),
            alerts45.first().alertTriggerMillis
        )
    }

    @Test
    fun extractCompletedOutagesOnlyCapturesFinishedWindows() {
        val dateIso = "2026-11-20"
        val day = DaySchedule(
            dateIso = dateIso,
            status = ScheduleStatus.SCHEDULE_APPLIES,
            slots = listOf(
                TimeSlot(120, 300, SlotType.DEFINITE_OUTAGE), // 02:00 - 05:00 (finished)
                TimeSlot(600, 840, SlotType.DEFINITE_OUTAGE)  // 10:00 - 14:00 (in future)
            )
        )
        val nowAt9am = ScheduleCalculator.dateMinuteToEpochMillis(dateIso, 540)
        val completed = ScheduleCalculator.extractCompletedOutages(day, nowAt9am)
        assertEquals(1, completed.size)
        assertEquals(120, completed.first().first.startMinute)
        assertEquals(180, completed.first().first.durationMinutes)
    }

    @Test
    fun parseYasnoJsonParsesTodayAndTomorrow() {
        val raw = """
            {
              "status": "ScheduleApplies",
              "groups": {
                "2.1": {
                  "today": {
                    "date": "2026-11-20T00:00:00+02:00",
                    "status": "ScheduleApplies",
                    "slots": [
                      {"start": 0, "end": 480, "type": "NotPlaned"},
                      {"start": 480, "end": 690, "type": "Definite"},
                      {"start": 690, "end": 1440, "type": "NotPlaned"}
                    ]
                  }
                }
              }
            }
        """.trimIndent()
        val fetcher = OblenergoFetcher()
        val kyiv = OblenergoCatalog.findById("kyiv")
        val parsed = fetcher.parseYasnoJson(JSONObject(raw), kyiv, "2.1", kyiv.officialUrl)
        assertNotNull(parsed)
        val outages = parsed!!.today.outageSlots()
        assertEquals(1, outages.size)
        assertEquals(480, outages.first().startMinute)
        assertEquals(690, outages.first().endMinute)
        assertTrue(parsed.today.status == ScheduleStatus.SCHEDULE_APPLIES)
    }

    @Test
    fun parseTernopilOblenerhoJsonParsesGpvAndHalfHours() {
        val raw = """
            {
              "regionId": "Ternopil",
              "lastUpdated": "2026-10-17T15:54:09.817Z",
              "fact": {
                "data": {
                  "1792184400": {
                    "GPV1.1": {
                      "1": "yes", "2": "yes", "3": "yes", "4": "yes",
                      "5": "yes", "6": "yes", "7": "yes", "8": "yes",
                      "9": "yes", "10": "msecond", "11": "no", "12": "first",
                      "13": "yes", "14": "yes", "15": "yes", "16": "yes",
                      "17": "yes", "18": "yes", "19": "second", "20": "no",
                      "21": "yes", "22": "yes", "23": "yes", "24": "yes"
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val fetcher = OblenergoFetcher()
        val ternopil = OblenergoCatalog.findById("ternopil")
        val parsed = fetcher.parseStandardizedOblenergoRoot(
            root = JSONObject(raw),
            region = ternopil,
            queueId = "1.1",
            sourceLabel = "${ternopil.providerNameUk} (синхр.)",
            sourceUrl = ternopil.officialUrl
        )
        assertNotNull(parsed)
        assertEquals("ternopil", parsed!!.regionId)
        assertEquals("1.1", parsed.queueId)
        assertEquals(ScheduleStatus.SCHEDULE_APPLIES, parsed.today.status)
        assertNotNull(parsed.providerUpdatedText)

        // Definite outages: hour 11 (10:00-11:00) + hour 12 first (11:00-11:30) => 600..690
        // and hour 19 second (18:30-19:00) + hour 20 (19:00-20:00) => 1110..1200
        val definite = parsed.today.outageSlots(includePossible = false)
        assertEquals(2, definite.size)
        assertEquals(600, definite[0].startMinute)
        assertEquals(690, definite[0].endMinute)
        assertEquals(1110, definite[1].startMinute)
        assertEquals(1200, definite[1].endMinute)

        // Including possible outage: hour 10 msecond => 09:30-10:00 (570..600)
        val allOutages = parsed.today.outageSlots(includePossible = true)
        assertEquals(3, allOutages.size)
        assertEquals(570, allOutages[0].startMinute)
        assertEquals(600, allOutages[0].endMinute)
        assertEquals(SlotType.POSSIBLE_OUTAGE, allOutages[0].type)
    }

    @Test
    fun all24OblenergosHaveDirectApiOrStructuredJsonFeedConfigured() {
        assertEquals(24, OblenergoCatalog.regions.size)
        for (region in OblenergoCatalog.regions) {
            val hasFastSource = (region.yasnoRegionId != null && region.yasnoDsoId != null) ||
                region.lvivApiUrl != null ||
                region.jsonFeedUrls.isNotEmpty()
            assertTrue("Region ${region.id} missing structured feed/API", hasFastSource)
        }

        val ternopil = OblenergoCatalog.findById("ternopil")
        assertEquals("https://poweron.toe.com.ua/", ternopil.officialUrl)
        assertTrue(ternopil.jsonFeedUrls.any { it.contains("Ternopiloblenerho.json") })
        assertTrue(OblenergoCatalog.search("Тернопіль").any { it.id == "ternopil" })
        assertTrue(OblenergoCatalog.search("Чортків").any { it.id == "ternopil" })
    }

    @Test
    fun classicClockDialAnglesMatchStandardAnalogClock() {
        // 12 o'clock (top) = -90°, 3 o'clock (right) = 0°, 6 o'clock (bottom) = 90°, 9 o'clock (left) = 180°
        assertEquals(-90.0, com.example.widget.WidgetClockBitmapRenderer.minuteToClassicClockAngleDeg(0), 0.01)
        assertEquals(0.0, com.example.widget.WidgetClockBitmapRenderer.minuteToClassicClockAngleDeg(180), 0.01)
        assertEquals(90.0, com.example.widget.WidgetClockBitmapRenderer.minuteToClassicClockAngleDeg(360), 0.01)
        assertEquals(180.0, com.example.widget.WidgetClockBitmapRenderer.minuteToClassicClockAngleDeg(540), 0.01)
        // 11:30 = halfway between 11 (-120° / 240°) and 12 (-90° / 270°) => 255°
        assertEquals(255.0, com.example.widget.WidgetClockBitmapRenderer.minuteToClassicClockAngleDeg(690), 0.01)
        // PM repeats the exact classic 12-hour dial
        assertEquals(-90.0, com.example.widget.WidgetClockBitmapRenderer.minuteToClassicClockAngleDeg(720), 0.01)
        assertEquals(0.0, com.example.widget.WidgetClockBitmapRenderer.minuteToClassicClockAngleDeg(900), 0.01)
        assertEquals(90.0, com.example.widget.WidgetClockBitmapRenderer.minuteToClassicClockAngleDeg(1080), 0.01)
        assertEquals(180.0, com.example.widget.WidgetClockBitmapRenderer.minuteToClassicClockAngleDeg(1260), 0.01)

        val slots = listOf(
            TimeSlot(0, 690, SlotType.POWER_ON),
            TimeSlot(690, 900, SlotType.DEFINITE_OUTAGE),
            TimeSlot(900, 1440, SlotType.POWER_ON)
        )
        val bmpAm = com.example.widget.WidgetClockBitmapRenderer.render(slots, null, 615, isDark = true)
        val bmpPm = com.example.widget.WidgetClockBitmapRenderer.render(slots, null, 930, isDark = false)
        assertEquals(640, bmpAm.width)
        assertEquals(640, bmpPm.height)
    }

    @Test
    fun ternopilQueue51DetachedYellowHalfHoursAlignDirectlyAdjacentToRedOutages() {
        // Exact upstream Ternopiloblenerho.json pattern reported by user for Queue 5.1:
        // "11": msecond, "12"-"13": no, "14": msecond, "18": mfirst, "19"-"21": no, "22": msecond
        val raw = """
            {
              "regionId": "Ternopil",
              "lastUpdated": "2026-11-21T08:02:00.000Z",
              "fact": {
                "data": {
                  "1795212000": {
                    "GPV5.1": {
                      "1": "yes", "2": "yes", "3": "yes", "4": "yes",
                      "5": "yes", "6": "yes", "7": "yes", "8": "yes",
                      "9": "yes", "10": "yes", "11": "msecond",
                      "12": "no", "13": "no", "14": "msecond",
                      "15": "yes", "16": "yes", "17": "yes", "18": "mfirst",
                      "19": "no", "20": "no", "21": "no", "22": "msecond",
                      "23": "yes", "24": "yes"
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val fetcher = OblenergoFetcher()
        val ternopil = OblenergoCatalog.findById("ternopil")
        val parsed = fetcher.parseStandardizedOblenergoRoot(
            root = JSONObject(raw),
            region = ternopil,
            queueId = "5.1",
            sourceLabel = "${ternopil.providerNameUk} (синхр.)",
            sourceUrl = ternopil.officialUrl
        )
        assertNotNull(parsed)
        val halfHours = ScheduleCalculator.toHalfHourArray(parsed!!.today.slots)

        // 10:00-10:30 GREEN, 10:30-11:00 YELLOW -> 11:00-13:00 RED -> 13:00-13:30 YELLOW -> 13:30-14:00 GREEN
        assertEquals(SlotType.POWER_ON, halfHours[20])          // 10:00-10:30
        assertEquals(SlotType.POSSIBLE_OUTAGE, halfHours[21])   // 10:30-11:00
        assertEquals(SlotType.DEFINITE_OUTAGE, halfHours[22])   // 11:00-11:30
        assertEquals(SlotType.DEFINITE_OUTAGE, halfHours[25])   // 12:30-13:00
        assertEquals(SlotType.POSSIBLE_OUTAGE, halfHours[26])   // 13:00-13:30 (adjacent to 13:00 RED!)
        assertEquals(SlotType.POWER_ON, halfHours[27])          // 13:30-14:00

        // 17:00-17:30 GREEN -> 17:30-18:00 YELLOW -> 18:00-21:00 RED -> 21:00-21:30 YELLOW -> 21:30-22:00 GREEN
        assertEquals(SlotType.POWER_ON, halfHours[34])          // 17:00-17:30
        assertEquals(SlotType.POSSIBLE_OUTAGE, halfHours[35])   // 17:30-18:00 (adjacent to 18:00 RED!)
        assertEquals(SlotType.DEFINITE_OUTAGE, halfHours[36])   // 18:00-18:30
        assertEquals(SlotType.DEFINITE_OUTAGE, halfHours[41])   // 20:30-21:00
        assertEquals(SlotType.POSSIBLE_OUTAGE, halfHours[42])   // 21:00-21:30 (adjacent to 21:00 RED!)
        assertEquals(SlotType.POWER_ON, halfHours[43])          // 21:30-22:00

        // Verify nextChangeSlotType distinguishes POSSIBLE_OUTAGE vs DEFINITE_OUTAGE vs POWER_ON
        val dateIso = parsed.today.dateIso
        val stateAt1009 = ScheduleCalculator.computeLiveState(
            schedule = parsed,
            leadMinutes = 30,
            notifyPossible = false,
            notificationsEnabled = true,
            nowMillis = ScheduleCalculator.dateMinuteToEpochMillis(dateIso, 10 * 60 + 9)
        )
        assertEquals(SlotType.POWER_ON, stateAt1009.currentSlotType)
        assertEquals(10 * 60 + 30, stateAt1009.nextChangeMinute)
        assertEquals(SlotType.POSSIBLE_OUTAGE, stateAt1009.nextChangeSlotType)
        assertEquals(120, stateAt1009.totalPossibleMinutesToday)
        assertEquals(300, stateAt1009.totalOutageMinutesToday)

        val stateAt1045 = ScheduleCalculator.computeLiveState(
            schedule = parsed,
            leadMinutes = 30,
            notifyPossible = false,
            notificationsEnabled = true,
            nowMillis = ScheduleCalculator.dateMinuteToEpochMillis(dateIso, 10 * 60 + 45)
        )
        assertEquals(SlotType.POSSIBLE_OUTAGE, stateAt1045.currentSlotType)
        assertEquals(11 * 60, stateAt1045.nextChangeMinute)
        assertEquals(SlotType.DEFINITE_OUTAGE, stateAt1045.nextChangeSlotType)

        val stateAt1315 = ScheduleCalculator.computeLiveState(
            schedule = parsed,
            leadMinutes = 30,
            notifyPossible = false,
            notificationsEnabled = true,
            nowMillis = ScheduleCalculator.dateMinuteToEpochMillis(dateIso, 13 * 60 + 15)
        )
        assertEquals(SlotType.POSSIBLE_OUTAGE, stateAt1315.currentSlotType)
        assertEquals(13 * 60 + 30, stateAt1315.nextChangeMinute)
        assertEquals(SlotType.POWER_ON, stateAt1315.nextChangeSlotType)

        // Verify both linear timeline & circular clock render cleanly with all 8 transitions
        val barBmp = com.example.widget.WidgetTimelineBitmapRenderer.render(
            slots = parsed.today.slots,
            currentMinuteOfDay = 10 * 60 + 9,
            isDark = true
        )
        val clockBmp = com.example.widget.WidgetClockBitmapRenderer.render(
            slots = parsed.today.slots,
            liveState = stateAt1009,
            currentMinuteOfDay = 10 * 60 + 9,
            isDark = true
        )
        assertEquals(960, barBmp.width)
        assertEquals(188, barBmp.height)
        assertEquals(640, clockBmp.width)
        assertEquals(640, clockBmp.height)
    }

    @Test
    fun invertedPresetTimeTypeLegendHonoredAutomatically() {
        val raw = """
            {
              "preset": {
                "time_type": {
                  "mfirst": "Світло є перші 30 хв, можливе відключення другі 30 хв",
                  "msecond": "Можливе відключення перші 30 хв, світло є другі 30 хв"
                }
              },
              "fact": {
                "data": {
                  "2026-11-21": {
                    "GPV1.1": {
                      "1": "yes", "2": "yes", "3": "yes", "4": "yes",
                      "5": "yes", "6": "yes", "7": "yes", "8": "yes",
                      "9": "yes", "10": "mfirst", "11": "yes", "12": "yes",
                      "13": "yes", "14": "yes", "15": "yes", "16": "yes",
                      "17": "yes", "18": "yes", "19": "yes", "20": "yes",
                      "21": "yes", "22": "yes", "23": "yes", "24": "yes"
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val fetcher = OblenergoFetcher()
        val ternopil = OblenergoCatalog.findById("ternopil")
        val parsed = fetcher.parseStandardizedOblenergoRoot(
            root = JSONObject(raw),
            region = ternopil,
            queueId = "1.1",
            sourceLabel = "Test",
            sourceUrl = ternopil.officialUrl
        )
        assertNotNull(parsed)
        val halfHours = ScheduleCalculator.toHalfHourArray(parsed!!.today.slots)
        // Hour "10" (09:00-10:00): inverted legend means 09:00-09:30 POWER_ON, 09:30-10:00 POSSIBLE_OUTAGE
        assertEquals(SlotType.POWER_ON, halfHours[18])
        assertEquals(SlotType.POSSIBLE_OUTAGE, halfHours[19])
    }

    @Test
    fun parseStandardizedRootExtractsBothTodayAndTomorrowSchedules() {
        val todayIso = ScheduleCalculator.todayDateIso()
        val tomorrowIso = ScheduleCalculator.tomorrowDateIso()
        // Convert tomorrowIso yyyy-MM-dd into dd.MM.yyyy to also test dd.MM.yyyy date key parsing
        val tomParts = tomorrowIso.split("-")
        val tomorrowDotKey = "${tomParts[2]}.${tomParts[1]}.${tomParts[0]}"

        val raw = """
            {
              "regionId": "Ternopil",
              "lastUpdated": "2026-11-21T16:30:00.000Z",
              "fact": {
                "data": {
                  "$todayIso": {
                    "GPV5.1": {
                      "1": "yes", "2": "yes", "3": "yes", "4": "yes",
                      "5": "yes", "6": "yes", "7": "yes", "8": "yes",
                      "9": "yes", "10": "yes", "11": "no", "12": "no",
                      "13": "yes", "14": "yes", "15": "yes", "16": "yes",
                      "17": "yes", "18": "yes", "19": "yes", "20": "yes",
                      "21": "yes", "22": "yes", "23": "yes", "24": "yes"
                    }
                  },
                  "$tomorrowDotKey": {
                    "GPV5.1": {
                      "1": "yes", "2": "yes", "3": "yes", "4": "yes",
                      "5": "yes", "6": "yes", "7": "yes", "8": "mfirst",
                      "9": "no", "10": "no", "11": "yes", "12": "yes",
                      "13": "yes", "14": "yes", "15": "yes", "16": "yes",
                      "17": "yes", "18": "no", "19": "no", "20": "yes",
                      "21": "yes", "22": "yes", "23": "yes", "24": "yes"
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val fetcher = OblenergoFetcher()
        val ternopil = OblenergoCatalog.findById("ternopil")
        val parsed = fetcher.parseStandardizedOblenergoRoot(
            root = JSONObject(raw),
            region = ternopil,
            queueId = "5.1",
            sourceLabel = "Тернопільобленерго",
            sourceUrl = ternopil.officialUrl
        )
        assertNotNull(parsed)
        val parsedSchedule = parsed!!
        assertEquals(todayIso, parsedSchedule.today.dateIso)
        assertNotNull("Tomorrow schedule must be parsed", parsedSchedule.tomorrow)
        val tomorrowDay = parsedSchedule.tomorrow!!
        assertEquals(tomorrowIso, tomorrowDay.dateIso)
        assertEquals(ScheduleStatus.SCHEDULE_APPLIES, tomorrowDay.status)

        // Verify tomorrow's half-hour alignment: hour "8" (07:00-08:00) mfirst before "9" (08:00-09:00) no
        // must align to 07:30-08:00 POSSIBLE_OUTAGE directly adjacent to 08:00-10:00 DEFINITE_OUTAGE
        val tomorrowHalfHours = ScheduleCalculator.toHalfHourArray(tomorrowDay.slots)
        assertEquals(SlotType.POWER_ON, tomorrowHalfHours[14])          // 07:00-07:30
        assertEquals(SlotType.POSSIBLE_OUTAGE, tomorrowHalfHours[15])   // 07:30-08:00
        assertEquals(SlotType.DEFINITE_OUTAGE, tomorrowHalfHours[16])   // 08:00-08:30
        assertEquals(SlotType.DEFINITE_OUTAGE, tomorrowHalfHours[19])   // 09:30-10:00

        // Verify tomorrow definite outages: 08:00-10:00 (480..600) and 17:00-19:00 (1020..1140)
        val tomorrowOutages = tomorrowDay.outageSlots(includePossible = false)
        assertEquals(2, tomorrowOutages.size)
        assertEquals(480, tomorrowOutages[0].startMinute)
        assertEquals(600, tomorrowOutages[0].endMinute)
        assertEquals(1020, tomorrowOutages[1].startMinute)
        assertEquals(1140, tomorrowOutages[1].endMinute)
    }

    @Test
    fun weekdayShortDateFormattingAndTomorrowClockRenderWorkCorrectly() {
        assertEquals("Сб, 21.11", ScheduleCalculator.formatWeekdayShortDateUk("2026-11-21"))
        assertEquals("Нд, 22.11", ScheduleCalculator.formatWeekdayShortDateUk("2026-11-22"))
        assertEquals("Пн, 23.11", ScheduleCalculator.formatWeekdayShortDateUk("2026-11-23"))

        val tomorrowSlots = listOf(
            TimeSlot(0, 480, SlotType.POWER_ON),
            TimeSlot(480, 660, SlotType.DEFINITE_OUTAGE),
            TimeSlot(660, 1080, SlotType.POWER_ON),
            TimeSlot(1080, 1260, SlotType.DEFINITE_OUTAGE),
            TimeSlot(1260, 1440, SlotType.POWER_ON)
        )
        val tomorrowClock = com.example.widget.WidgetClockBitmapRenderer.render(
            slots = tomorrowSlots,
            liveState = null,
            currentMinuteOfDay = 0,
            isDark = true,
            showCurrentTimeHand = false,
            centerTitleOverride = "Завтра",
            centerSubtitleOverride = "Нд, 22.11"
        )
        assertEquals(640, tomorrowClock.width)
        assertEquals(640, tomorrowClock.height)
    }

    @Test
    fun waitingForScheduleTomorrowDoesNotProduceFalseTransitionsOrAlerts() {
        val todayIso = "2026-11-21"
        val tomorrowIso = "2026-11-22"
        val schedule = RegionSchedule(
            regionId = "kyiv",
            queueId = "1.1",
            today = DaySchedule(
                dateIso = todayIso,
                status = ScheduleStatus.SCHEDULE_APPLIES,
                slots = listOf(
                    TimeSlot(0, 1320, SlotType.POWER_ON),
                    TimeSlot(1320, 1440, SlotType.DEFINITE_OUTAGE) // 22:00-24:00
                )
            ),
            tomorrow = DaySchedule(
                dateIso = tomorrowIso,
                status = ScheduleStatus.WAITING_FOR_SCHEDULE,
                slots = listOf(TimeSlot(0, 1440, SlotType.POWER_ON))
            ),
            fetchedAtMillis = 0L,
            providerUpdatedText = null,
            sourceLabel = "YASNO",
            sourceUrl = "https://yasno.com.ua"
        )
        val liveAt2230 = ScheduleCalculator.computeLiveState(
            schedule = schedule,
            leadMinutes = 30,
            notifyPossible = false,
            notificationsEnabled = true,
            nowMillis = ScheduleCalculator.dateMinuteToEpochMillis(todayIso, 22 * 60 + 30)
        )
        assertEquals(SlotType.DEFINITE_OUTAGE, liveAt2230.currentSlotType)
        assertEquals(null, liveAt2230.nextChangeMinute)
    }

    @Test
    fun compactWidgetStripRendererAndRemoteViewsBuildCleanly() {
        val slots = listOf(
            TimeSlot(0, 660, SlotType.POWER_ON),
            TimeSlot(660, 840, SlotType.DEFINITE_OUTAGE),
            TimeSlot(840, 1440, SlotType.POWER_ON)
        )
        val labeledStrip = com.example.widget.WidgetTimelineBitmapRenderer.renderCompactStrip(
            slots = slots,
            currentMinuteOfDay = 615,
            isDark = true,
            showHourLabels = true,
            widthPx = 420,
            heightPx = 56
        )
        assertEquals(420, labeledStrip.width)
        assertEquals(56, labeledStrip.height)

        val slimStrip = com.example.widget.WidgetTimelineBitmapRenderer.renderCompactStrip(
            slots = slots,
            currentMinuteOfDay = 615,
            isDark = false,
            showHourLabels = false,
            widthPx = 320,
            heightPx = 22
        )
        assertEquals(320, slimStrip.width)
        assertEquals(22, slimStrip.height)

        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val settings = com.example.data.model.UserSettings(regionId = "ternopil", queueId = "5.1")
        val schedule = RegionSchedule(
            regionId = "ternopil",
            queueId = "5.1",
            today = DaySchedule(
                dateIso = ScheduleCalculator.todayDateIso(),
                status = ScheduleStatus.SCHEDULE_APPLIES,
                slots = slots
            ),
            tomorrow = null,
            fetchedAtMillis = System.currentTimeMillis(),
            providerUpdatedText = null,
            sourceLabel = "Тернопільобленерго",
            sourceUrl = "https://poweron.toe.com.ua/"
        )

        val sqViews = com.example.widget.CompactWidgetsUpdater.buildCompactSquareViews(context, 11, settings, schedule)
        val stripViews = com.example.widget.CompactWidgetsUpdater.buildStripViews(context, 12, settings, schedule)
        val badgeViews = com.example.widget.CompactWidgetsUpdater.buildMiniBadgeViews(context, 13, settings, schedule)
        assertNotNull(sqViews)
        assertNotNull(stripViews)
        assertNotNull(badgeViews)
    }

    @Test
    fun parseTernopilOfficialApiSelectsLatestRevisionForGroup62AndTomorrow() {
        val nowMillis = ScheduleCalculator.dateMinuteToEpochMillis("2026-12-11", 20 * 60 + 15)
        // Simulates api-poweron.toe.com.ua/api/a_gpv_g returning:
        // 1) Older morning revision for 2026-12-11 where 20:00 is "0" (power on)
        // 2) Newer evening revision for 2026-12-11 (UTC midnight 2026-12-10T22:00:00Z = 2026-12-11 Kyiv)
        //    where 19:30-21:00 is "1" (definite outage) and 19:00-19:30 is "10" (possible)
        // 3) Tomorrow 2026-12-12 schedule
        val raw = """
            {
              "hydra:member": [
                {
                  "id": 101,
                  "dateGraph": "2026-12-11T00:00:00+02:00",
                  "dateCreate": "2026-12-11T07:00:00+02:00",
                  "dataJson": {
                    "6.2": {
                      "times": {
                        "19:00": "0",
                        "19:30": "0",
                        "20:00": "0",
                        "20:30": "0"
                      }
                    }
                  }
                },
                {
                  "id": 105,
                  "dateGraph": "2026-12-10T22:00:00Z",
                  "dateCreate": "2026-12-11T17:45:00+02:00",
                  "dataJson": {
                    "6.2": {
                      "times": {
                        "19:00": "10",
                        "19:30": "1",
                        "20:00": "1",
                        "20:30": "1"
                      }
                    }
                  }
                },
                {
                  "id": 106,
                  "dateGraph": "2026-12-12T00:00:00+02:00",
                  "dateCreate": "2026-12-11T18:00:00+02:00",
                  "dataJson": {
                    "6.2": {
                      "times": {
                        "08:00": "1",
                        "09:00": "1"
                      }
                    }
                  }
                }
              ]
            }
        """.trimIndent()

        val fetcher = OblenergoFetcher()
        val ternopil = OblenergoCatalog.findById("ternopil")
        val parsed = fetcher.parseTernopilApiJson(
            root = JSONObject(raw),
            region = ternopil,
            queueId = "6.2",
            nowMillis = nowMillis
        )
        assertNotNull(parsed)
        val schedule = parsed!!
        assertEquals("2026-12-11", schedule.today.dateIso)
        assertTrue(schedule.sourceLabel.contains("офіц. API"))

        // At 20:15 on 2026-12-11, the newer revision says DEFINITE_OUTAGE (19:30-21:00)
        val live = ScheduleCalculator.computeLiveState(
            schedule = schedule,
            leadMinutes = 30,
            notifyPossible = false,
            notificationsEnabled = true,
            nowMillis = nowMillis
        )
        assertEquals(SlotType.DEFINITE_OUTAGE, live.currentSlotType)
        assertEquals(19 * 60 + 30, live.currentSlotStartMinute)
        assertEquals(21 * 60, live.currentSlotEndMinute)

        // Verify tomorrow parsed with 60-min slots (08:00-10:00)
        assertNotNull(schedule.tomorrow)
        val tomorrow = schedule.tomorrow!!
        assertEquals("2026-12-12", tomorrow.dateIso)
        val tomorrowOutages = tomorrow.outageSlots(includePossible = false)
        assertEquals(1, tomorrowOutages.size)
        assertEquals(8 * 60, tomorrowOutages[0].startMinute)
        assertEquals(10 * 60, tomorrowOutages[0].endMinute)
    }
}
