package com.example

import com.example.data.model.OblenergoCatalog
import com.example.data.model.ScheduleStatus
import com.example.data.model.SlotType
import com.example.data.model.TimeSlot
import com.example.data.remote.ToeOfficialPage
import com.example.domain.ScheduleCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ToeOfficialPageTest {

    private val region = OblenergoCatalog.findById("ternopil")
    private val noon = ScheduleCalculator.dateMinuteToEpochMillis("2026-12-26", 720)

    /** Taken from the live page on 26.12.2026 for a Chortkiv address in queue 6.1#Пд. */
    private fun card(date: String = "26.12.2026", changed: Map<Int, String> = OUTAGE): String {
        val cells = (0 until 24).joinToString(",") { h ->
            "\"${h.toString().padStart(2, '0')}:00 - ${changed[h] ?: "0/0"}\""
        }
        return """{"date":"$date","queue":"Графік для черги 6.1#Пд","updated":"25.12.2026 22:55:14","cells":[$cells]}"""
    }

    private fun page(cards: String, none: Boolean = false, address: String = ADDRESS) =
        ToeOfficialPage.parse("""{"address":"$address","none":$none,"history":1,"cards":[$cards]}""")

    @Test
    fun readsOutageOfZonedQueue() {
        val page = page(card())!!
        assertEquals("6.1", page.queueId)
        val schedule = page.toSchedule(region, "6.1", nowMillis = noon)!!
        assertEquals(ScheduleStatus.SCHEDULE_APPLIES, schedule.today.status)
        assertEquals(
            listOf(
                TimeSlot(0, 870, SlotType.POWER_ON),
                TimeSlot(870, 900, SlotType.POSSIBLE_OUTAGE),
                TimeSlot(900, 1050, SlotType.DEFINITE_OUTAGE),
                TimeSlot(1050, 1080, SlotType.POSSIBLE_OUTAGE),
                TimeSlot(1080, 1440, SlotType.POWER_ON)
            ),
            schedule.today.slots
        )
        assertEquals("25.12.2026 22:55", schedule.providerUpdatedText)
        assertNull(schedule.tomorrow)
    }

    @Test
    fun readsTomorrowWhenPublished() {
        val schedule = page(card() + "," + card("27.12.2026", emptyMap()))!!.toSchedule(region, "6.1", nowMillis = noon)!!
        assertEquals("2026-12-27", schedule.tomorrow!!.dateIso)
        assertEquals(ScheduleStatus.NO_OUTAGES, schedule.tomorrow.status)
    }

    @Test
    fun doesNotPassOffAnotherDayOrQueueAsToday() {
        assertNull(page(card("25.12.2026"))!!.toSchedule(region, "6.1", nowMillis = noon))
        assertNull(page(card())!!.toSchedule(region, "5.1", nowMillis = noon))
    }

    @Test
    fun rejectsChangedPageLayout() {
        assertNull(page(card(changed = mapOf(15 to "7/7"))))
        assertNull(page(card().replace("\"23:00 - 0/0\"", "\"\"")))
    }

    @Test
    fun noScheduleTextCountsOnlyWithExactHouse() {
        val exact = page("", none = true)!!
        assertTrue(exact.confirmsNoSchedule())
        assertEquals(ScheduleStatus.NO_OUTAGES, exact.toSchedule(region, "6.1", nowMillis = noon)!!.today.status)

        val streetOnly = page("", none = true, address = "Тернопіль (Тернопільська ОТГ), вул. Руська")!!
        assertFalse(streetOnly.confirmsNoSchedule())
        assertNull(streetOnly.toSchedule(region, "6.1", nowMillis = noon))
    }

    @Test
    fun streetWithOneQueueCanBeSavedWithoutHouse() {
        val street = "Чортків (Чортківська ОТГ), вул. Антонича"
        assertTrue(page(card(), address = street)!!.canBeSaved)
        assertFalse(page("", none = true, address = street)!!.canBeSaved)
        // Two different queues: the user has to pick a house
        assertFalse(page(card() + "," + card().replace("6.1#Пд", "3.2"), address = street)!!.canBeSaved)

        // Once saved, the "no schedules" text can be trusted for this street
        val quietDay = page("", none = true, address = street)!!
        assertEquals(ScheduleStatus.NO_OUTAGES, quietDay.toSchedule(region, "6.1", street, noon)!!.today.status)
    }

    private companion object {
        const val ADDRESS = "Чортків (Чортківська ОТГ), вул. Антонича, буд. 1-Б"
        val OUTAGE = mapOf(14 to "0/10", 15 to "1/1", 16 to "1/1", 17 to "1/10")
    }
}
