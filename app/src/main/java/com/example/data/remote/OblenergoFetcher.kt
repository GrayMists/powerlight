package com.example.data.remote

import com.example.data.model.DaySchedule
import com.example.data.model.FetchResult
import com.example.data.model.OblenergoCatalog
import com.example.data.model.OblenergoRegion
import com.example.data.model.RegionSchedule
import com.example.data.model.ScheduleStatus
import com.example.data.model.SlotType
import com.example.data.model.TimeSlot
import com.example.domain.ScheduleCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class OblenergoAccessStatus(
    val region: OblenergoRegion,
    val isAvailable: Boolean,
    val sourceLabel: String,
    val detailText: String
)

class OblenergoFetcher(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    }

    private data class CandidateSchedule(
        val schedule: RegionSchedule,
        val updatedMillis: Long,
        val matchesToday: Boolean
    )

    suspend fun fetchSchedule(region: OblenergoRegion, queueId: String): FetchResult =
        withContext(Dispatchers.IO) {
            val errors = mutableListOf<String>()
            val todayIso = ScheduleCalculator.todayDateIso()
            var staleFallback: CandidateSchedule? = null

            fun considerCandidate(candidate: CandidateSchedule): FetchResult.Success? {
                if (candidate.matchesToday) {
                    return FetchResult.Success(candidate.schedule)
                }
                val prev = staleFallback
                if (prev == null || candidate.updatedMillis > prev.updatedMillis) {
                    staleFallback = candidate
                }
                return null
            }

            // 1. Direct YASNO Public Blackout API (Kyiv, Dnipro DTEK / CEK)
            if (region.yasnoRegionId != null && region.yasnoDsoId != null) {
                when (val res = fetchFromYasno(region, queueId)) {
                    is FetchResult.Success -> {
                        val cand = CandidateSchedule(
                            schedule = res.schedule,
                            updatedMillis = parseUpdatedTextToMillis(res.schedule.providerUpdatedText),
                            matchesToday = res.schedule.today.dateIso == todayIso
                        )
                        considerCandidate(cand)?.let { return@withContext it }
                    }
                    is FetchResult.Error -> errors.add("YASNO: ${res.messageUk}")
                }
            }

            // 2. Direct Lvivoblenergo API
            if (region.lvivApiUrl != null) {
                when (val res = fetchFromLvivApi(region, queueId)) {
                    is FetchResult.Success -> return@withContext res
                    is FetchResult.Error -> errors.add("Львівобленерго API: ${res.messageUk}")
                }
            }

            // 3. Direct Ternopiloblenergo official API (api-poweron.toe.com.ua — live, zero scraper lag!)
            if (region.toeApiUrl != null) {
                when (val res = fetchFromTernopilApi(region, queueId)) {
                    is FetchResult.Success -> {
                        val cand = CandidateSchedule(
                            schedule = res.schedule,
                            updatedMillis = parseUpdatedTextToMillis(res.schedule.providerUpdatedText),
                            matchesToday = res.schedule.today.dateIso == todayIso
                        )
                        considerCandidate(cand)?.let { return@withContext it }
                    }
                    is FetchResult.Error -> errors.add("Тернопільобленерго API: ${res.messageUk}")
                }
            }

            // 4. Structured Oblenergo JSON feeds — query mirrors in parallel and pick the freshest one for today!
            if (region.jsonFeedUrls.isNotEmpty()) {
                val feedResults = coroutineScope {
                    region.jsonFeedUrls.map { feedUrl ->
                        async { fetchCandidateFromStructuredJsonFeed(feedUrl, region, queueId, todayIso) }
                    }.awaitAll()
                }
                val candidates = mutableListOf<CandidateSchedule>()
                for (item in feedResults) {
                    item.first?.let { candidates.add(it) }
                    item.second?.let { errors.add(it) }
                }
                val bestToday = candidates
                    .filter { it.matchesToday }
                    .maxByOrNull { it.updatedMillis }
                if (bestToday != null) {
                    return@withContext FetchResult.Success(bestToday.schedule)
                }
                val bestStale = candidates.maxByOrNull { it.updatedMillis }
                if (bestStale != null) {
                    considerCandidate(bestStale)
                }
            }

            // 5. Direct official Oblenergo website HTML/JSON fallback
            when (val res = fetchFromOfficialWebsite(region, queueId)) {
                is FetchResult.Success -> {
                    val cand = CandidateSchedule(
                        schedule = res.schedule,
                        updatedMillis = parseUpdatedTextToMillis(res.schedule.providerUpdatedText),
                        matchesToday = res.schedule.today.dateIso == todayIso
                    )
                    considerCandidate(cand)?.let { return@withContext it }
                }
                is FetchResult.Error -> errors.add(res.messageUk)
            }

            // If every source only had a previous-day schedule, return the most recent one rather than hard-failing
            staleFallback?.let { return@withContext FetchResult.Success(it.schedule) }

            FetchResult.Error(
                messageUk = errors.lastOrNull()
                    ?: "Не вдалося отримати актуальний графік із ${region.providerNameUk}. Перевірте інтернет або відкрийте офіційний сайт.",
                isWafBlocked = errors.any { it.contains("захист", ignoreCase = true) || it.contains("403") }
            )
        }

    suspend fun checkAllRegionsAccess(queueId: String = "1.1"): List<OblenergoAccessStatus> =
        withContext(Dispatchers.IO) {
            coroutineScope {
                OblenergoCatalog.regions.map { region ->
                    async {
                        when (val res = fetchSchedule(region, queueId)) {
                            is FetchResult.Success -> {
                                val updated = res.schedule.providerUpdatedText
                                    ?: ScheduleCalculator.formatDateUk(res.schedule.today.dateIso)
                                val outagesCount = res.schedule.today.outageSlots(false).size
                                val info = if (outagesCount > 0) {
                                    "Графік активний ($outagesCount інтерв.) • $updated"
                                } else {
                                    "Доступно • $updated"
                                }
                                OblenergoAccessStatus(
                                    region = region,
                                    isAvailable = true,
                                    sourceLabel = res.schedule.sourceLabel,
                                    detailText = info
                                )
                            }
                            is FetchResult.Error -> OblenergoAccessStatus(
                                region = region,
                                isAvailable = false,
                                sourceLabel = region.providerNameUk,
                                detailText = res.messageUk
                            )
                        }
                    }
                }.awaitAll()
            }
        }

    private fun executeGet(url: String, extraHeaders: Map<String, String> = emptyMap()): Pair<Int, String?> {
        // Bust Fastly/GitHub CDN edge cache so mid-day oblenergo schedule updates appear immediately
        val finalUrl = if (url.contains("raw.githubusercontent.com")) {
            val sep = if (url.contains("?")) "&" else "?"
            "$url${sep}_t=${System.currentTimeMillis()}"
        } else {
            url
        }
        val builder = Request.Builder()
            .url(finalUrl)
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json, text/html, */*;q=0.8")
            .header("Accept-Language", "uk-UA,uk;q=0.9,en-US;q=0.5")
            .header("Cache-Control", "no-cache, no-store, must-revalidate")
            .header("Pragma", "no-cache")
        for ((k, v) in extraHeaders) {
            builder.header(k, v)
        }
        client.newCall(builder.build()).execute().use { response ->
            val body = response.body?.string()
            return response.code to body
        }
    }

    private fun fetchFromYasno(region: OblenergoRegion, queueId: String): FetchResult {
        val url =
            "https://app.yasno.ua/api/blackout-service/public/shutdowns/regions/${region.yasnoRegionId}/dsos/${region.yasnoDsoId}/planned-outages"
        return try {
            val (code, body) = executeGet(url)
            if (code !in 200..299 || body.isNullOrBlank()) {
                return FetchResult.Error("HTTP $code від API YASNO", httpCode = code)
            }
            val root = JSONObject(body)
            val parsed = parseYasnoJson(root, region, queueId, url)
            if (parsed != null) {
                FetchResult.Success(parsed)
            } else {
                FetchResult.Error("Чергу $queueId не знайдено у відповіді YASNO")
            }
        } catch (e: IOException) {
            FetchResult.Error("Немає з'єднання з сервером YASNO (${e.message ?: "мережа"})")
        } catch (e: Exception) {
            FetchResult.Error("Помилка розбору даних YASNO: ${e.message}")
        }
    }

    internal fun parseYasnoJson(
        root: JSONObject,
        region: OblenergoRegion,
        queueId: String,
        sourceUrl: String
    ): RegionSchedule? {
        val groupsObj = root.optJSONObject("groups") ?: root
        val queueObj = groupsObj.optJSONObject(queueId)
            ?: groupsObj.optJSONObject(queueId.substringBefore("."))
            ?: return null

        val topStatusStr = root.optString("status", "")
        val todayIso = ScheduleCalculator.todayDateIso()
        val tomorrowIso = ScheduleCalculator.tomorrowDateIso()

        val todayDay = parseYasnoDayObject(queueObj.opt("today"), todayIso, topStatusStr)
            ?: DaySchedule(todayIso, ScheduleStatus.WAITING_FOR_SCHEDULE, listOf(TimeSlot(0, 1440, SlotType.POWER_ON)))
        val tomorrowDay = parseYasnoDayObject(queueObj.opt("tomorrow"), tomorrowIso, topStatusStr)

        val updatedOn = queueObj.optString("updatedOn", root.optString("updatedOn", ""))
            .takeIf { it.isNotBlank() }

        return RegionSchedule(
            regionId = region.id,
            queueId = queueId,
            today = todayDay,
            tomorrow = tomorrowDay,
            fetchedAtMillis = System.currentTimeMillis(),
            providerUpdatedText = formatIsoTimestampOrRaw(updatedOn),
            sourceLabel = "YASNO / ${region.providerNameUk}",
            sourceUrl = region.officialUrl
        )
    }

    private fun parseYasnoDayObject(raw: Any?, fallbackDateIso: String, fallbackStatus: String): DaySchedule? {
        if (raw == null || raw == JSONObject.NULL) return null
        val slotsArray: JSONArray
        var dateIso = fallbackDateIso
        var statusStr = fallbackStatus

        when (raw) {
            is JSONObject -> {
                slotsArray = raw.optJSONArray("slots") ?: JSONArray()
                val rawDate = raw.optString("date", "")
                if (rawDate.length >= 10) {
                    dateIso = rawDate.substring(0, 10)
                }
                val dayStatus = raw.optString("status", "")
                if (dayStatus.isNotBlank()) statusStr = dayStatus
            }
            is JSONArray -> {
                slotsArray = raw
            }
            else -> return null
        }

        val parsedSlots = mutableListOf<TimeSlot>()
        for (i in 0 until slotsArray.length()) {
            val item = slotsArray.optJSONObject(i) ?: continue
            var start = item.optInt("start", -1)
            var end = item.optInt("end", -1)
            if (start < 0 || end <= start) continue
            if (end <= 24 && start <= 24) {
                start *= 60
                end *= 60
            }
            val typeStr = item.optString("type", "NotPlaned")
            val slotType = when {
                typeStr.equals("Definite", ignoreCase = true) -> SlotType.DEFINITE_OUTAGE
                typeStr.equals("Possible", ignoreCase = true) ||
                    typeStr.equals("Maybe", ignoreCase = true) -> SlotType.POSSIBLE_OUTAGE
                else -> SlotType.POWER_ON
            }
            parsedSlots.add(TimeSlot(start.coerceIn(0, 1440), end.coerceIn(0, 1440), slotType))
        }

        val normalized = ScheduleCalculator.normalizeSlots(parsedSlots)
        val hasOutages = normalized.any { it.type != SlotType.POWER_ON }
        val status = when {
            statusStr.equals("EmergencyShutdowns", ignoreCase = true) -> ScheduleStatus.EMERGENCY_SHUTDOWNS
            statusStr.equals("WaitingForSchedule", ignoreCase = true) && !hasOutages -> ScheduleStatus.WAITING_FOR_SCHEDULE
            hasOutages -> ScheduleStatus.SCHEDULE_APPLIES
            else -> ScheduleStatus.NO_OUTAGES
        }
        return DaySchedule(dateIso = dateIso, status = status, slots = normalized)
    }

    private fun fetchFromLvivApi(region: OblenergoRegion, queueId: String): FetchResult {
        val url = region.lvivApiUrl ?: return FetchResult.Error("Немає URL API Львівобленерго")
        return try {
            val (code, body) = executeGet(url)
            if (code !in 200..299 || body.isNullOrBlank()) {
                return FetchResult.Error("HTTP $code від poweron.loe.lviv.ua", httpCode = code)
            }
            val root = JSONObject(body)
            val members = root.optJSONArray("hydra:member") ?: return FetchResult.Error("Порожня відповідь Львівобленерго")
            var todayHtml: String? = null
            var tomorrowHtml: String? = null
            var fallbackHtml: String? = null
            for (i in 0 until members.length()) {
                val member = members.optJSONObject(i) ?: continue
                val items = member.optJSONArray("menuItems") ?: continue
                for (j in 0 until items.length()) {
                    val item = items.optJSONObject(j) ?: continue
                    val slug = item.optString("slug", "").lowercase()
                    val rawHtml = item.optString("rawHtml", "")
                    if (rawHtml.isBlank()) continue
                    when {
                        slug.contains("tomorrow") || slug.contains("zavtra") -> tomorrowHtml = rawHtml
                        slug.contains("today") || slug.contains("sogodni") -> todayHtml = rawHtml
                        fallbackHtml == null -> fallbackHtml = rawHtml
                    }
                }
            }
            if (todayHtml == null) todayHtml = fallbackHtml
            if (todayHtml == null) {
                return FetchResult.Error("На сайті Львівобленерго наразі немає текстового графіка")
            }
            val todayDay = parseUkrainianTextSchedule(todayHtml, queueId, ScheduleCalculator.todayDateIso())
            val tomorrowDay = tomorrowHtml?.let {
                parseUkrainianTextSchedule(it, queueId, ScheduleCalculator.tomorrowDateIso())
            }
            FetchResult.Success(
                RegionSchedule(
                    regionId = region.id,
                    queueId = queueId,
                    today = todayDay,
                    tomorrow = tomorrowDay,
                    fetchedAtMillis = System.currentTimeMillis(),
                    providerUpdatedText = null,
                    sourceLabel = "ПрАТ «Львівобленерго»",
                    sourceUrl = region.officialUrl
                )
            )
        } catch (e: IOException) {
            FetchResult.Error("Помилка мережі Львівобленерго: ${e.message}")
        } catch (e: Exception) {
            FetchResult.Error("Помилка розбору даних Львівобленерго: ${e.message}")
        }
    }

    private fun fetchFromTernopilApi(region: OblenergoRegion, queueId: String): FetchResult {
        val baseUrl = region.toeApiUrl ?: return FetchResult.Error("Немає URL API Тернопільобленерго")
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance(ScheduleCalculator.kyivTimeZone).apply { timeInMillis = now }
        val isoDateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = ScheduleCalculator.kyivTimeZone
        }
        cal.add(Calendar.DAY_OF_YEAR, -1)
        val yesterdayIso = isoDateFmt.format(cal.time)
        cal.timeInMillis = now
        cal.add(Calendar.DAY_OF_YEAR, 2)
        val dayAfterTomorrowIso = isoDateFmt.format(cal.time)

        val headers = mapOf(
            "Origin" to "https://poweron.toe.com.ua",
            "Referer" to "https://poweron.toe.com.ua/",
            "Accept" to "application/ld+json, application/json"
        )
        val urls = listOf(
            "$baseUrl?after=${yesterdayIso}T20:00:00Z&before=${dayAfterTomorrowIso}T23:59:59Z&group[]=$queueId&time=0",
            "$baseUrl?after=${yesterdayIso}T20:00:00Z&before=${dayAfterTomorrowIso}T23:59:59Z&group[]=$queueId",
            "$baseUrl?after=${yesterdayIso}T20:00:00Z&before=${dayAfterTomorrowIso}T23:59:59Z"
        )

        var lastError = "Порожня відповідь API Тернопільобленерго"
        for (url in urls) {
            try {
                val (code, body) = executeGet(url, headers)
                if (code !in 200..299 || body.isNullOrBlank()) {
                    lastError = "HTTP $code від api-poweron.toe.com.ua"
                    continue
                }
                val root = JSONObject(body)
                val parsed = parseTernopilApiJson(root, region, queueId)
                if (parsed != null) {
                    return FetchResult.Success(parsed)
                }
                lastError = "Чергу $queueId не знайдено у відповіді api-poweron.toe.com.ua"
            } catch (e: IOException) {
                lastError = "Помилка мережі api-poweron.toe.com.ua: ${e.message}"
                break
            } catch (e: Exception) {
                lastError = "Помилка розбору api-poweron.toe.com.ua: ${e.message}"
            }
        }
        return FetchResult.Error(lastError)
    }

    internal fun parseTernopilApiJson(
        root: JSONObject,
        region: OblenergoRegion,
        queueId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): RegionSchedule? {
        val members = root.optJSONArray("hydra:member")
            ?: root.optJSONArray("member")
            ?: return null
        if (members.length() == 0) return null

        val todayIso = ScheduleCalculator.todayDateIso(nowMillis)
        val tomorrowIso = ScheduleCalculator.tomorrowDateIso(nowMillis)

        data class DayCandidate(
            val day: DaySchedule,
            val versionMillis: Long,
            val versionId: Long,
            val updatedRaw: String?
        )

        val bestPerDay = mutableMapOf<String, DayCandidate>()

        for (i in 0 until members.length()) {
            val member = members.optJSONObject(i) ?: continue
            val rawDateGraph = member.optString("dateGraph", member.optString("date", ""))
            val dayIso = resolveIsoDateStringToKyivIso(rawDateGraph) ?: continue

            val rawDataJson = member.opt("dataJson") ?: continue
            val dataJsonObj = when (rawDataJson) {
                is JSONObject -> rawDataJson
                is String -> runCatching { JSONObject(rawDataJson) }.getOrNull()
                else -> null
            } ?: continue

            val queueObj = findTernopilQueueObject(dataJsonObj, queueId) ?: continue
            val timesObj = queueObj.optJSONObject("times") ?: queueObj
            val halfHours = parseTernopilTimesObject(timesObj) ?: continue

            val aligned = ScheduleCalculator.alignDetachedHalfHourTransitions(halfHours)
            val merged = ScheduleCalculator.mergeHalfHours(aligned)
            val hasOutages = merged.any { it.type != SlotType.POWER_ON }
            val daySchedule = DaySchedule(
                dateIso = dayIso,
                status = if (hasOutages) ScheduleStatus.SCHEDULE_APPLIES else ScheduleStatus.NO_OUTAGES,
                slots = merged
            )

            val updatedRaw = member.optString("dateUpdate", "")
                .ifBlank { member.optString("dateCreate", "") }
                .ifBlank { member.optString("updatedAt", "") }
                .takeIf { it.isNotBlank() }
            val versionMillis = parseIsoTimestampMillis(updatedRaw) ?: 0L
            val versionId = member.optLong("id", i.toLong())

            val existing = bestPerDay[dayIso]
            val isNewer = existing == null ||
                versionMillis > existing.versionMillis ||
                (versionMillis == existing.versionMillis && versionId >= existing.versionId)
            if (isNewer) {
                bestPerDay[dayIso] = DayCandidate(
                    day = daySchedule,
                    versionMillis = versionMillis,
                    versionId = versionId,
                    updatedRaw = updatedRaw
                )
            }
        }

        if (bestPerDay.isEmpty()) return null

        val sortedEntries = bestPerDay.entries.sortedBy { it.key }
        val todayEntry = bestPerDay[todayIso]
            ?: sortedEntries.lastOrNull { it.key <= todayIso }?.value
            ?: sortedEntries.first().value
        val tomorrowEntry = bestPerDay[tomorrowIso]
            ?: sortedEntries.firstOrNull { it.key > todayEntry.day.dateIso }?.value

        val latestUpdatedRaw = listOfNotNull(todayEntry.updatedRaw, tomorrowEntry?.updatedRaw)
            .maxByOrNull { parseIsoTimestampMillis(it) ?: 0L }

        return RegionSchedule(
            regionId = region.id,
            queueId = queueId,
            today = todayEntry.day,
            tomorrow = tomorrowEntry?.day,
            fetchedAtMillis = System.currentTimeMillis(),
            providerUpdatedText = formatIsoTimestampOrRaw(latestUpdatedRaw),
            sourceLabel = "${region.providerNameUk} (офіц. API)",
            sourceUrl = region.officialUrl
        )
    }

    private fun findTernopilQueueObject(dataJson: JSONObject, queueId: String): JSONObject? {
        val major = queueId.substringBefore(".")
        val candidates = listOf(
            queueId,
            "GPV$queueId",
            "gpv$queueId",
            queueId.replace(".", "_"),
            major
        )
        for (key in candidates) {
            dataJson.optJSONObject(key)?.let { return it }
        }
        return null
    }

    private fun parseTernopilTimesObject(timesObj: JSONObject): Array<SlotType>? {
        val keys = mutableListOf<String>()
        val iter = timesObj.keys()
        while (iter.hasNext()) {
            keys.add(iter.next())
        }
        if (keys.isEmpty()) return null

        val timeKeyRegex = Regex("""^(\d{1,2}):(\d{2})(?:\s*[-–—]\s*(\d{1,2}):(\d{2}))?$""")
        val hasHalfHourKeys = keys.any { k ->
            val m = timeKeyRegex.matchEntire(k.trim())
            m != null && m.groupValues[2] == "30"
        }
        val defaultStepMin = if (hasHalfHourKeys) 30 else 60

        val halfHours = Array(48) { SlotType.POWER_ON }
        var matchedAny = false

        for (rawKey in keys) {
            val match = timeKeyRegex.matchEntire(rawKey.trim()) ?: continue
            val sH = match.groupValues[1].toIntOrNull() ?: continue
            val sM = match.groupValues[2].toIntOrNull() ?: continue
            val startMin = (sH * 60 + sM).coerceIn(0, 1440)
            val endMin = if (match.groupValues[3].isNotEmpty() && match.groupValues[4].isNotEmpty()) {
                val eH = match.groupValues[3].toIntOrNull() ?: sH
                val eM = match.groupValues[4].toIntOrNull() ?: sM
                if (eH == 0 && eM == 0 && startMin > 0) 1440 else (eH * 60 + eM).coerceIn(0, 1440)
            } else {
                (startMin + defaultStepMin).coerceAtMost(1440)
            }
            if (endMin <= startMin) continue

            val rawVal = timesObj.optString(rawKey, "0").trim().lowercase()
            val slotType = when (rawVal) {
                "1", "no", "off", "outage", "definite", "true" -> SlotType.DEFINITE_OUTAGE
                "10", "2", "maybe", "possible", "m" -> SlotType.POSSIBLE_OUTAGE
                else -> SlotType.POWER_ON
            }
            val startIdx = (startMin / 30).coerceIn(0, 48)
            val endIdx = ((endMin + 29) / 30).coerceIn(0, 48)
            for (idx in startIdx until endIdx) {
                halfHours[idx] = slotType
            }
            matchedAny = true
        }
        return if (matchedAny) halfHours else null
    }

    private fun fetchCandidateFromStructuredJsonFeed(
        feedUrl: String,
        region: OblenergoRegion,
        queueId: String,
        todayIso: String
    ): Pair<CandidateSchedule?, String?> {
        return try {
            val (code, body) = executeGet(feedUrl)
            if (code !in 200..299 || body.isNullOrBlank()) {
                return null to "Джерело графіка недоступне (HTTP $code)"
            }
            val root = JSONObject(body)
            val rawUpdated = root.optString("lastUpdated", "")
                .ifBlank { root.optJSONObject("fact")?.optString("update", "").orEmpty() }
                .ifBlank { root.optJSONObject("fact")?.optString("updateFact", "").orEmpty() }
                .takeIf { it.isNotBlank() }
            val parsed = parseStandardizedOblenergoRoot(
                root = root,
                region = region,
                queueId = queueId,
                sourceLabel = "${region.providerNameUk} (неофіційна копія)",
                sourceUrl = region.officialUrl
            )
            if (parsed != null) {
                val updatedMillis = parseIsoTimestampMillis(rawUpdated)
                    ?: parseUpdatedTextToMillis(parsed.providerUpdatedText)
                CandidateSchedule(
                    schedule = parsed,
                    updatedMillis = updatedMillis,
                    matchesToday = parsed.today.dateIso == todayIso
                ) to null
            } else {
                null to "Чергу $queueId не знайдено у графіку ${region.providerNameUk}"
            }
        } catch (e: IOException) {
            null to "Помилка мережі під час завантаження даних ${region.providerNameUk}"
        } catch (e: Exception) {
            null to "Помилка розбору JSON ${region.providerNameUk}: ${e.message}"
        }
    }

    internal fun parseStandardizedOblenergoRoot(
        root: JSONObject,
        region: OblenergoRegion,
        queueId: String,
        sourceLabel: String,
        sourceUrl: String
    ): RegionSchedule? {
        val factObj = root.optJSONObject("fact")
        if (factObj != null) {
            val rootLastUpdated = root.optString("lastUpdated", "").takeIf { it.isNotBlank() }
            return parseDtekFactObject(
                factObj = factObj,
                region = region,
                queueId = queueId,
                sourceLabel = sourceLabel,
                sourceUrl = sourceUrl,
                fallbackUpdatedText = rootLastUpdated,
                presetObj = root.optJSONObject("preset")
            )
        }
        // Alternative Yasno-like root format
        if (root.has("groups") || root.has(queueId)) {
            return parseYasnoJson(root, region, queueId, sourceUrl)
        }
        return null
    }

    private fun fetchFromOfficialWebsite(region: OblenergoRegion, queueId: String): FetchResult {
        return try {
            val (code, html) = executeGet(region.officialUrl)
            if (code == 403 || code == 429 || code == 503) {
                return FetchResult.Error(
                    messageUk = "Сайт ${region.providerNameUk} обмежив автоматичний запит (захист HTTP $code).",
                    httpCode = code,
                    isWafBlocked = true
                )
            }
            if (code !in 200..299 || html.isNullOrBlank()) {
                return FetchResult.Error(
                    messageUk = "Сайт ${region.providerNameUk} повернув HTTP $code",
                    httpCode = code
                )
            }

            if (html.contains("_Incapsula_Resource", ignoreCase = true) ||
                html.contains("cf-browser-verification", ignoreCase = true) ||
                html.contains("Just a moment...", ignoreCase = true)
            ) {
                return FetchResult.Error(
                    messageUk = "Сайт ${region.providerNameUk} вимагає перевірку браузера (WAF захист).",
                    httpCode = code,
                    isWafBlocked = true
                )
            }

            val factJson = extractDisconScheduleFact(html)
            if (factJson != null) {
                val parsed = parseDtekFactObject(
                    factObj = factJson,
                    region = region,
                    queueId = queueId,
                    sourceLabel = region.providerNameUk,
                    sourceUrl = region.officialUrl
                )
                if (parsed != null) return FetchResult.Success(parsed)
            }

            val parsedText = parseUkrainianTextScheduleOrNull(html, queueId, ScheduleCalculator.todayDateIso())
            if (parsedText != null) {
                return FetchResult.Success(
                    RegionSchedule(
                        regionId = region.id,
                        queueId = queueId,
                        today = parsedText,
                        tomorrow = null,
                        fetchedAtMillis = System.currentTimeMillis(),
                        providerUpdatedText = null,
                        sourceLabel = region.providerNameUk,
                        sourceUrl = region.officialUrl
                    )
                )
            }

            FetchResult.Error(
                messageUk = "На сторінці ${region.providerNameUk} наразі немає розпізнаваного графіка для черги $queueId. Відкрийте офіційний сайт для перевірки."
            )
        } catch (e: IOException) {
            FetchResult.Error("Немає підключення до сайту ${region.providerNameUk} (${e.message ?: "мережа"})")
        } catch (e: Exception) {
            FetchResult.Error("Помилка обробки сторінки ${region.providerNameUk}: ${e.message}")
        }
    }

    private fun extractDisconScheduleFact(html: String): JSONObject? {
        val regex = Regex("""DisconSchedule\.fact\s*=\s*(\{[\s\S]*?\})\s*(?:;|</script>|\n\s*DisconSchedule\.)""")
        val match = regex.find(html) ?: return null
        return runCatching { JSONObject(match.groupValues[1]) }.getOrNull()
    }

    internal fun parseDtekFactObject(
        factObj: JSONObject,
        region: OblenergoRegion,
        queueId: String,
        sourceLabel: String,
        sourceUrl: String,
        fallbackUpdatedText: String? = null,
        presetObj: JSONObject? = null
    ): RegionSchedule? {
        val dataObj = factObj.optJSONObject("data") ?: return null
        val rawUpdateText = factObj.optString("update", factObj.optString("updateFact", ""))
            .takeIf { it.isNotBlank() } ?: fallbackUpdatedText
        val formattedUpdateText = formatIsoTimestampOrRaw(rawUpdateText)

        val timeTypeObj = presetObj?.optJSONObject("time_type")
        val invertDefiniteHalf = isHalfHourInvertedInLegend(timeTypeObj?.optString("first", ""))
        val invertPossibleHalf = isHalfHourInvertedInLegend(timeTypeObj?.optString("mfirst", ""))

        val todayIso = ScheduleCalculator.todayDateIso()
        val tomorrowIso = ScheduleCalculator.tomorrowDateIso()
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = ScheduleCalculator.kyivTimeZone
        }

        val factTodayEpoch = factObj.optLong("today", 0L)
        val factTodayIso = if (factTodayEpoch > 0L) {
            val millis = if (factTodayEpoch > 10_000_000_000L) factTodayEpoch else factTodayEpoch * 1000L
            // +2h guard absorbs DST 23:00 off-by-1h scraper bugs while keeping 00:00..03:00 on the same day
            sdf.format(Date(millis + 2 * 3_600_000L))
        } else {
            null
        }

        val daySchedules = mutableMapOf<String, DaySchedule>()
        val keys = dataObj.keys()
        while (keys.hasNext()) {
            val dateKey = keys.next()
            val dayIso = resolveDayKeyToIso(dateKey, sdf) ?: continue
            val groupsForDay = dataObj.optJSONObject(dateKey) ?: continue
            val hoursObj = findQueueHoursObject(groupsForDay, queueId) ?: continue

            val halfHours = Array(48) { SlotType.POWER_ON }
            val isZeroIndexed = hoursObj.has("0") && !hoursObj.has("24")
            for (idx in 0 until 24) {
                val hourKey = if (isZeroIndexed) idx.toString() else (idx + 1).toString()
                val state = hoursObj.optString(hourKey, "yes").trim().lowercase()
                val firstHalf = idx * 2
                val secondHalf = firstHalf + 1
                when (state) {
                    "no", "off", "0", "definite" -> {
                        halfHours[firstHalf] = SlotType.DEFINITE_OUTAGE
                        halfHours[secondHalf] = SlotType.DEFINITE_OUTAGE
                    }
                    "first", "no_first", "first_no", "no_yes" -> {
                        if (invertDefiniteHalf) {
                            halfHours[firstHalf] = SlotType.POWER_ON
                            halfHours[secondHalf] = SlotType.DEFINITE_OUTAGE
                        } else {
                            halfHours[firstHalf] = SlotType.DEFINITE_OUTAGE
                            halfHours[secondHalf] = SlotType.POWER_ON
                        }
                    }
                    "second", "no_second", "second_no", "yes_no" -> {
                        if (invertDefiniteHalf) {
                            halfHours[firstHalf] = SlotType.DEFINITE_OUTAGE
                            halfHours[secondHalf] = SlotType.POWER_ON
                        } else {
                            halfHours[firstHalf] = SlotType.POWER_ON
                            halfHours[secondHalf] = SlotType.DEFINITE_OUTAGE
                        }
                    }
                    "maybe", "possible" -> {
                        halfHours[firstHalf] = SlotType.POSSIBLE_OUTAGE
                        halfHours[secondHalf] = SlotType.POSSIBLE_OUTAGE
                    }
                    "mfirst", "maybe_first", "first_maybe", "maybe_yes" -> {
                        if (invertPossibleHalf) {
                            halfHours[firstHalf] = SlotType.POWER_ON
                            halfHours[secondHalf] = SlotType.POSSIBLE_OUTAGE
                        } else {
                            halfHours[firstHalf] = SlotType.POSSIBLE_OUTAGE
                            halfHours[secondHalf] = SlotType.POWER_ON
                        }
                    }
                    "msecond", "maybe_second", "second_maybe", "yes_maybe" -> {
                        if (invertPossibleHalf) {
                            halfHours[firstHalf] = SlotType.POSSIBLE_OUTAGE
                            halfHours[secondHalf] = SlotType.POWER_ON
                        } else {
                            halfHours[firstHalf] = SlotType.POWER_ON
                            halfHours[secondHalf] = SlotType.POSSIBLE_OUTAGE
                        }
                    }
                    "nfirst", "no_maybe" -> {
                        halfHours[firstHalf] = SlotType.DEFINITE_OUTAGE
                        halfHours[secondHalf] = SlotType.POSSIBLE_OUTAGE
                    }
                    "nsecond", "maybe_no" -> {
                        halfHours[firstHalf] = SlotType.POSSIBLE_OUTAGE
                        halfHours[secondHalf] = SlotType.DEFINITE_OUTAGE
                    }
                    else -> {
                        halfHours[firstHalf] = SlotType.POWER_ON
                        halfHours[secondHalf] = SlotType.POWER_ON
                    }
                }
            }
            val alignedHalfHours = ScheduleCalculator.alignDetachedHalfHourTransitions(halfHours)
            val merged = ScheduleCalculator.mergeHalfHours(alignedHalfHours)
            val hasOutages = merged.any { it.type != SlotType.POWER_ON }
            daySchedules[dayIso] = DaySchedule(
                dateIso = dayIso,
                status = if (hasOutages) ScheduleStatus.SCHEDULE_APPLIES else ScheduleStatus.NO_OUTAGES,
                slots = merged
            )
        }

        if (daySchedules.isEmpty()) return null

        val sortedDays = daySchedules.entries.sortedBy { it.key }
        val todaySchedule: DaySchedule
        val tomorrowSchedule: DaySchedule?

        when {
            daySchedules.containsKey(todayIso) -> {
                todaySchedule = daySchedules.getValue(todayIso)
                tomorrowSchedule = daySchedules[tomorrowIso]
                    ?: sortedDays.firstOrNull { it.key > todayIso }?.value
            }
            factTodayIso != null && daySchedules.containsKey(factTodayIso) -> {
                todaySchedule = daySchedules.getValue(factTodayIso)
                tomorrowSchedule = sortedDays.firstOrNull { it.key > factTodayIso }?.value
            }
            sortedDays.size >= 2 -> {
                todaySchedule = sortedDays[sortedDays.size - 2].value
                tomorrowSchedule = sortedDays.last().value
            }
            else -> {
                todaySchedule = sortedDays.last().value
                tomorrowSchedule = null
            }
        }

        return RegionSchedule(
            regionId = region.id,
            queueId = queueId,
            today = todaySchedule,
            tomorrow = tomorrowSchedule,
            fetchedAtMillis = System.currentTimeMillis(),
            providerUpdatedText = formattedUpdateText,
            sourceLabel = sourceLabel,
            sourceUrl = sourceUrl
        )
    }

    private fun isHalfHourInvertedInLegend(firstCodeDescription: String?): Boolean {
        val desc = firstCodeDescription?.trim()?.lowercase().orEmpty()
        if (desc.isEmpty()) return false
        // Standard DTEK meaning: "Світла (можливо) не буде перші 30 хв" -> false.
        // Inverted meaning: "Світло є перші 30 хв" or "не буде другі 30 хв" -> true.
        val indicatesPowerOnFirst = desc.contains("світло є перш") ||
            desc.contains("є світло перш") ||
            desc.contains("буде світло перш")
        val indicatesOutageSecond = (desc.contains("не буде") || desc.contains("відключ")) &&
            (desc.contains("друг") || desc.contains("2-"))
        return indicatesPowerOnFirst || indicatesOutageSecond
    }

    private fun resolveDayKeyToIso(key: String, kyivDateFmt: SimpleDateFormat): String? {
        val trimmed = key.trim()
        val epoch = trimmed.toLongOrNull()
        if (epoch != null) {
            val millis = if (epoch > 10_000_000_000L) epoch else epoch * 1000L
            // Adding +2h safely shifts DST off-by-1h midnight keys (23:00 Kyiv -> 01:00 next day)
            // without affecting real 00:00..03:00 Kyiv/UTC midnight timestamps.
            return kyivDateFmt.format(Date(millis + 2 * 3_600_000L))
        }
        if (Regex("""\d{4}-\d{2}-\d{2}""").matches(trimmed)) {
            return trimmed
        }
        val dmyMatch = Regex("""(\d{2})\.(\d{2})\.(\d{4})""").matchEntire(trimmed)
        if (dmyMatch != null) {
            return "${dmyMatch.groupValues[3]}-${dmyMatch.groupValues[2]}-${dmyMatch.groupValues[1]}"
        }
        return null
    }

    private fun resolveIsoDateStringToKyivIso(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        if (Regex("""\d{4}-\d{2}-\d{2}""").matches(trimmed)) return trimmed
        val parsedMillis = parseIsoTimestampMillis(trimmed)
        if (parsedMillis != null) {
            val kyivFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = ScheduleCalculator.kyivTimeZone
            }
            return kyivFmt.format(Date(parsedMillis + 2 * 3_600_000L))
        }
        return if (trimmed.length >= 10 && Regex("""\d{4}-\d{2}-\d{2}""").matches(trimmed.substring(0, 10))) {
            trimmed.substring(0, 10)
        } else {
            null
        }
    }

    private fun findQueueHoursObject(groupsForDay: JSONObject, queueId: String): JSONObject? {
        val major = queueId.substringBefore(".")
        val candidates = listOf(
            "GPV$queueId",
            queueId,
            "gpv$queueId",
            "GPV$major",
            major,
            "GPV${queueId.replace(".", "_")}"
        )
        for (key in candidates) {
            groupsForDay.optJSONObject(key)?.let { return it }
        }
        return null
    }

    private fun parseIsoTimestampMillis(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd HH:mm:ss"
        )
        for (pattern in patterns) {
            val parsed = runCatching {
                val parser = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = if (pattern.endsWith("'Z'")) {
                        TimeZone.getTimeZone("UTC")
                    } else {
                        ScheduleCalculator.kyivTimeZone
                    }
                }
                parser.parse(trimmed)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun parseUpdatedTextToMillis(formatted: String?): Long {
        if (formatted.isNullOrBlank()) return 0L
        parseIsoTimestampMillis(formatted)?.let { return it }
        val trimmed = formatted.trim()
        val fullPatterns = listOf("dd.MM.yyyy HH:mm", "dd.MM.yyyy HH:mm:ss")
        for (p in fullPatterns) {
            val ms = runCatching {
                SimpleDateFormat(p, Locale.US).apply {
                    timeZone = ScheduleCalculator.kyivTimeZone
                }.parse(trimmed)?.time
            }.getOrNull()
            if (ms != null) return ms
        }
        // Handle "dd.MM HH:mm" by attaching current Kyiv year
        val shortMatch = Regex("""(\d{2})\.(\d{2})\s+(\d{2}):(\d{2})""").find(trimmed)
        if (shortMatch != null) {
            val cal = Calendar.getInstance(ScheduleCalculator.kyivTimeZone)
            val year = cal.get(Calendar.YEAR)
            cal.set(
                year,
                (shortMatch.groupValues[2].toIntOrNull() ?: 1) - 1,
                shortMatch.groupValues[1].toIntOrNull() ?: 1,
                shortMatch.groupValues[3].toIntOrNull() ?: 0,
                shortMatch.groupValues[4].toIntOrNull() ?: 0,
                0
            )
            return cal.timeInMillis
        }
        return 0L
    }

    private fun formatIsoTimestampOrRaw(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val millis = parseIsoTimestampMillis(raw)
        if (millis != null) {
            val out = SimpleDateFormat("dd.MM HH:mm", Locale.US).apply {
                timeZone = ScheduleCalculator.kyivTimeZone
            }
            return out.format(Date(millis))
        }
        return raw
    }

    internal fun parseUkrainianTextSchedule(html: String, queueId: String, dateIso: String): DaySchedule {
        return parseUkrainianTextScheduleOrNull(html, queueId, dateIso)
            ?: DaySchedule(
                dateIso = dateIso,
                status = ScheduleStatus.NO_OUTAGES,
                slots = listOf(TimeSlot(0, 1440, SlotType.POWER_ON))
            )
    }

    internal fun parseUkrainianTextScheduleOrNull(html: String, queueId: String, dateIso: String): DaySchedule? {
        val plain = html
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</p>|</div>|</li>|</tr>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<style[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&ndash;", "-")
            .replace("&mdash;", "-")
            .replace("–", "-")
            .replace("—", "-")

        val lower = plain.lowercase()
        val isEmergency = lower.contains("аварійні відключення") ||
            lower.contains("екстрені відключення") ||
            lower.contains("графіки аварійних відключень")
        val noOutagesMentioned = lower.contains("відключень не заплановано") ||
            lower.contains("відключення не плануються") ||
            lower.contains("графіки не застосовуються") ||
            lower.contains("без відключень")

        val escapedQueue = Regex.escape(queueId)
        val majorQueue = Regex.escape(queueId.substringBefore("."))
        val lines = plain.lines().map { it.trim() }.filter { it.isNotBlank() }

        val queueLineRegex = Regex(
            """(?i)(група|черга|підчерга|гпв)\s*№?\s*$escapedQueue\b""",
            RegexOption.IGNORE_CASE
        )
        val majorLineRegex = Regex(
            """(?i)(група|черга)\s*№?\s*$majorQueue\b(?!\.\d)""",
            RegexOption.IGNORE_CASE
        )

        val matchedLine = lines.firstOrNull { queueLineRegex.containsMatchIn(it) }
            ?: lines.firstOrNull { majorLineRegex.containsMatchIn(it) }

        if (matchedLine != null) {
            val rangeRegex = Regex("""(?:з\s+)?(\d{1,2})[:.](\d{2})\s*(?:до|-)\s*(\d{1,2})[:.](\d{2})""")
            val slots = mutableListOf<TimeSlot>()
            val isPowerOnLine = matchedLine.lowercase().contains("електроенергія є") &&
                !matchedLine.lowercase().contains("немає")

            for (m in rangeRegex.findAll(matchedLine)) {
                val sH = m.groupValues[1].toIntOrNull() ?: continue
                val sM = m.groupValues[2].toIntOrNull() ?: continue
                val eH = m.groupValues[3].toIntOrNull() ?: continue
                val eM = m.groupValues[4].toIntOrNull() ?: continue
                val startMin = (sH * 60 + sM).coerceIn(0, 1440)
                val endMin = if (eH == 0 && eM == 0 && startMin > 0) 1440 else (eH * 60 + eM).coerceIn(0, 1440)
                if (endMin > startMin && !isPowerOnLine) {
                    slots.add(TimeSlot(startMin, endMin, SlotType.DEFINITE_OUTAGE))
                }
            }

            val normalized = ScheduleCalculator.normalizeSlots(slots)
            val hasOutages = normalized.any { it.type != SlotType.POWER_ON }
            return DaySchedule(
                dateIso = dateIso,
                status = when {
                    isEmergency && !hasOutages -> ScheduleStatus.EMERGENCY_SHUTDOWNS
                    hasOutages -> ScheduleStatus.SCHEDULE_APPLIES
                    else -> ScheduleStatus.NO_OUTAGES
                },
                slots = normalized
            )
        }

        if (isEmergency) {
            return DaySchedule(
                dateIso = dateIso,
                status = ScheduleStatus.EMERGENCY_SHUTDOWNS,
                slots = listOf(TimeSlot(0, 1440, SlotType.DEFINITE_OUTAGE))
            )
        }

        if (noOutagesMentioned) {
            return DaySchedule(
                dateIso = dateIso,
                status = ScheduleStatus.NO_OUTAGES,
                slots = listOf(TimeSlot(0, 1440, SlotType.POWER_ON))
            )
        }

        return null
    }
}
