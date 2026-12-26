package com.example.data.remote

import com.example.data.model.DaySchedule
import com.example.data.model.OblenergoRegion
import com.example.data.model.RegionSchedule
import com.example.data.model.ScheduleStatus
import com.example.data.model.SlotType
import com.example.data.model.TimeSlot
import com.example.domain.ScheduleCalculator
import org.json.JSONObject

/**
 * What the Ternopiloblenergo page (poweron.toe.com.ua) currently shows, as read by [READ_SCRIPT].
 *
 * Queues there can carry a zone suffix ("6.1#Пд"), and the schedule of such a queue differs from plain "6.1".
 * That is why the schedule is read for the user's address and not just for a queue number.
 */
class ToeOfficialPage private constructor(
    val address: String,
    val savedAddressCount: Int,
    private val saysNoSchedule: Boolean,
    private val cards: List<Card>
) {
    private class Card(
        val dateIso: String,
        val queueKey: String,
        val updatedText: String,
        val slots: List<TimeSlot>
    ) {
        val queueId: String get() = queueKey.substringBefore("#")
    }

    val hasSchedule: Boolean get() = cards.isNotEmpty()

    /**
     * The site also shows its "no schedules" text for a street that has several queues. So the text counts only
     * for an exact house, or for [knownAddress], which already produced a schedule of one queue before.
     */
    fun confirmsNoSchedule(knownAddress: String? = null): Boolean =
        cards.isEmpty() && saysNoSchedule && (hasExactAddress || address == knownAddress)

    /** A street is enough when all of its houses share one queue: the site then shows that queue's schedule. */
    val canBeSaved: Boolean
        get() = address.isNotEmpty() &&
            (cards.map { it.queueKey }.distinct().size == 1 || confirmsNoSchedule())

    private val hasExactAddress: Boolean get() = address.contains("буд.") || address.contains("ОР:")

    /** Queue number of the first schedule on the page, for example "6.1". */
    val queueId: String? get() = cards.firstOrNull()?.queueId

    fun toSchedule(
        region: OblenergoRegion,
        queueId: String,
        knownAddress: String? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): RegionSchedule? {
        val todayIso = ScheduleCalculator.todayDateIso(nowMillis)
        val tomorrowIso = ScheduleCalculator.tomorrowDateIso(nowMillis)
        val own = cards.filter { it.queueId == queueId }
        val todayCard = own.firstOrNull { it.dateIso == todayIso }
        val tomorrowCard = own.firstOrNull { it.dateIso == tomorrowIso }

        val today = when {
            todayCard != null -> todayCard.toDay()
            confirmsNoSchedule(knownAddress) -> DaySchedule(
                dateIso = todayIso,
                status = ScheduleStatus.NO_OUTAGES,
                slots = listOf(TimeSlot(0, 1440, SlotType.POWER_ON))
            )
            else -> return null
        }
        return RegionSchedule(
            regionId = region.id,
            queueId = queueId,
            today = today,
            tomorrow = tomorrowCard?.toDay(),
            fetchedAtMillis = nowMillis,
            providerUpdatedText = (todayCard ?: tomorrowCard)?.updatedText?.takeIf { it.isNotBlank() },
            sourceLabel = SOURCE_LABEL,
            sourceUrl = region.officialUrl
        )
    }

    private fun Card.toDay() = DaySchedule(
        dateIso = dateIso,
        status = if (slots.any { it.type != SlotType.POWER_ON }) {
            ScheduleStatus.SCHEDULE_APPLIES
        } else {
            ScheduleStatus.NO_OUTAGES
        },
        slots = slots
    )

    companion object {
        const val SOURCE_LABEL = "Тернопільобленерго, офіційний сайт"

        private val CELL = Regex("""^(\d{2}):00 - (\d+)/(\d+)$""")
        private val DATE = Regex("""^(\d{2})\.(\d{2})\.(\d{4})$""")
        private val QUEUE = Regex("""\d+\.\d+(?:#\S+)?""")

        /** Returns the page contents as a JSON string. Only reads what the page displays. */
        val READ_SCRIPT = """
            (function () {
              var txt = function (e) { return e ? e.textContent.trim() : ''; };
              var cards = [].map.call(document.querySelectorAll('.queue-card'), function (c) {
                var grid = c.querySelector('.queue-grid');
                return {
                  date: txt(c.querySelector('.queue-card__title:not(.sub) .queue-card__date')),
                  updated: txt(c.querySelector('.queue-card__title.sub .queue-card__cherg')),
                  queue: grid ? (grid.getAttribute('aria-label') || '') : '',
                  cells: [].map.call(c.querySelectorAll('.queue-hour.color'), function (h) {
                    return h.getAttribute('title') || '';
                  })
                };
              });
              return JSON.stringify({
                address: txt(document.querySelector('.search-off__selected i')),
                none: txt(document.querySelector('.show-outer')).indexOf('не застосовуються графіки') >= 0,
                history: document.querySelectorAll('.history-item').length,
                cards: cards
              });
            })()
        """.trimIndent()

        /** Opens the address that the site itself remembered from an earlier search. */
        fun openSavedAddressScript(address: String): String = """
            (function () {
              var wanted = ${JSONObject.quote(address)};
              var norm = function (s) { return s.replace(/\s+/g, ' ').trim(); };
              var items = [].slice.call(document.querySelectorAll('.history-item'));
              var hit = items.filter(function (i) { return norm(i.textContent) === norm(wanted); })[0];
              if (hit) { hit.click(); }
              return hit ? 'ok' : 'missing';
            })()
        """.trimIndent()

        fun parse(json: String): ToeOfficialPage? = runCatching {
            val root = JSONObject(json)
            val array = root.getJSONArray("cards")
            val cards = (0 until array.length()).mapNotNull { parseCard(array.getJSONObject(it)) }
            // An unreadable card means the page layout changed: do not mistake that for "no outages".
            if (cards.size != array.length()) return null
            ToeOfficialPage(
                address = root.optString("address").trim(),
                savedAddressCount = root.optInt("history"),
                saysNoSchedule = root.optBoolean("none"),
                cards = cards
            )
        }.getOrNull()

        private fun parseCard(card: JSONObject): Card? {
            val (day, month, year) = DATE.matchEntire(card.optString("date"))?.destructured ?: return null
            val queueKey = QUEUE.find(card.optString("queue"))?.value ?: return null
            val cells = card.optJSONArray("cells") ?: return null
            if (cells.length() != 24) return null

            val halfHours = Array(48) { SlotType.POWER_ON }
            for (hour in 0 until 24) {
                val (h, first, second) = CELL.matchEntire(cells.optString(hour))?.destructured ?: return null
                if (h.toInt() != hour) return null
                halfHours[hour * 2] = slotType(first) ?: return null
                halfHours[hour * 2 + 1] = slotType(second) ?: return null
            }
            return Card(
                dateIso = "$year-$month-$day",
                queueKey = queueKey,
                updatedText = card.optString("updated").trim().substringBeforeLast(":"),
                slots = ScheduleCalculator.mergeHalfHours(halfHours)
            )
        }

        private fun slotType(code: String): SlotType? = when (code) {
            "0" -> SlotType.POWER_ON
            "1" -> SlotType.DEFINITE_OUTAGE
            "10" -> SlotType.POSSIBLE_OUTAGE
            else -> null
        }
    }
}
