package ua.kyiv.svitlo.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

data class YasnoStreet(
    val id: Long,
    val name: String
)

data class YasnoHouse(
    val id: Long,
    val name: String
)

data class YasnoDirectPayload(
    val fetchedAtMs: Long,
    val updatedOnIso: String,
    val updatedOnEpochMs: Long,
    val factUpdateText: String,
    val emergencyShutdowns: Boolean,
    val factDays: Map<Long, Map<String, Map<Int, String>>>
)

/**
 * Direct client for the official public YASNO / DTEK Kyiv shutdowns JSON API
 * (regionId = 25 Kyiv, dsoId = 902 PrJSC "DTEK Kyiv Electric Grids").
 */
object YasnoApi {

    const val PLANNED_OUTAGES_URL =
        "https://app.yasno.ua/api/blackout-service/public/shutdowns/regions/25/dsos/902/planned-outages"
    private const val ADDRESS_BASE_URL =
        "https://app.yasno.ua/api/blackout-service/public/shutdowns/addresses/v2"
    private const val REGION_ID = 25
    private const val DSO_ID = 902

    private val FACT_UPDATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")

    suspend fun fetchPlannedOutages(): Result<YasnoDirectPayload> = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        try {
            val raw = getJson("$PLANNED_OUTAGES_URL?t=$nowMs")
            Result.success(parsePlannedOutages(raw, nowMs))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun searchStreets(query: String): Result<List<YasnoStreet>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext Result.success(emptyList())
        try {
            val q = URLEncoder.encode(trimmed, "UTF-8")
            val raw = getJson("$ADDRESS_BASE_URL/streets?regionId=$REGION_ID&dsoId=$DSO_ID&query=$q")
            val arr = JSONArray(raw)
            val list = ArrayList<YasnoStreet>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optLong("id", -1L)
                val value = obj.optString("value", "").trim()
                if (id > 0L && value.isNotEmpty()) {
                    list.add(YasnoStreet(id = id, name = value))
                }
            }
            Result.success(list)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun searchHouses(streetId: Long, query: String): Result<List<YasnoHouse>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (streetId <= 0L || trimmed.isEmpty()) return@withContext Result.success(emptyList())
        try {
            val q = URLEncoder.encode(trimmed, "UTF-8")
            val raw = getJson("$ADDRESS_BASE_URL/houses?regionId=$REGION_ID&dsoId=$DSO_ID&streetId=$streetId&query=$q")
            val arr = JSONArray(raw)
            val list = ArrayList<YasnoHouse>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optLong("id", -1L)
                val value = obj.optString("value", "").trim()
                if (id > 0L && value.isNotEmpty()) {
                    list.add(YasnoHouse(id = id, name = value))
                }
            }
            Result.success(list)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun lookupGroup(streetId: Long, houseId: Long): Result<String?> = withContext(Dispatchers.IO) {
        try {
            val raw = getJson("$ADDRESS_BASE_URL/group?regionId=$REGION_ID&dsoId=$DSO_ID&streetId=$streetId&houseId=$houseId")
            val obj = JSONObject(raw)
            val group = obj.optInt("group", -1)
            val subgroup = obj.optInt("subgroup", -1)
            if (group > 0 && subgroup > 0) {
                Result.success("GPV$group.$subgroup")
            } else {
                Result.success(null)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun parsePlannedOutages(rawJson: String, fetchedAtMs: Long = System.currentTimeMillis()): YasnoDirectPayload {
        val root = JSONObject(rawJson)
        val daysAccumulator = LinkedHashMap<Long, MutableMap<String, Map<Int, String>>>()
        var newestUpdatedMs = 0L
        var newestUpdatedIso = ""
        var emergencyCount = 0
        var totalTodayGroups = 0

        val keys = root.keys()
        while (keys.hasNext()) {
            val rawKey = keys.next()
            val groupObj = root.optJSONObject(rawKey) ?: continue
            val gpvKey = if (rawKey.startsWith("GPV", ignoreCase = true)) rawKey.uppercase() else "GPV$rawKey"

            val updatedIso = groupObj.optString("updatedOn", "")
            val updatedMs = parseIsoMillis(updatedIso)
            if (updatedMs > newestUpdatedMs) {
                newestUpdatedMs = updatedMs
                newestUpdatedIso = updatedIso
            }

            val todayObj = groupObj.optJSONObject("today")
            if (todayObj != null) {
                totalTodayGroups++
                val status = todayObj.optString("status", "")
                if (status.equals("EmergencyShutdowns", ignoreCase = true)) {
                    emergencyCount++
                }
                if (status.equals("ScheduleApplies", ignoreCase = true)) {
                    parseDayInto(todayObj, gpvKey, daysAccumulator)
                }
            }

            val tomorrowObj = groupObj.optJSONObject("tomorrow")
            if (tomorrowObj != null) {
                val status = tomorrowObj.optString("status", "")
                if (status.equals("ScheduleApplies", ignoreCase = true)) {
                    parseDayInto(tomorrowObj, gpvKey, daysAccumulator)
                }
            }
        }

        val effectiveUpdatedMs = if (newestUpdatedMs > 0L) newestUpdatedMs else fetchedAtMs
        val factUpdateText = Instant.ofEpochMilli(effectiveUpdatedMs)
            .atZone(ScheduleMath.KYIV_ZONE)
            .format(FACT_UPDATE_FMT)

        val isEmergency = totalTodayGroups > 0 && emergencyCount * 2 >= totalTodayGroups

        return YasnoDirectPayload(
            fetchedAtMs = fetchedAtMs,
            updatedOnIso = newestUpdatedIso.ifBlank { Instant.ofEpochMilli(fetchedAtMs).toString() },
            updatedOnEpochMs = effectiveUpdatedMs,
            factUpdateText = factUpdateText,
            emergencyShutdowns = isEmergency,
            factDays = daysAccumulator
        )
    }

    private fun parseDayInto(
        dayObj: JSONObject,
        gpvKey: String,
        target: MutableMap<Long, MutableMap<String, Map<Int, String>>>
    ) {
        val dateStr = dayObj.optString("date", "")
        val epochSec = parseKyivMidnightEpochSec(dateStr) ?: return
        val slots = dayObj.optJSONArray("slots") ?: return
        if (slots.length() == 0) return

        val halves = MutableList(48) { PowerState.ON }
        for (i in 0 until slots.length()) {
            val slot = slots.optJSONObject(i) ?: continue
            val startMin = slot.optInt("start", -1)
            val endMin = slot.optInt("end", -1)
            if (startMin < 0 || endMin <= startMin) continue
            val state = when (slot.optString("type", "")) {
                "Definite" -> PowerState.OFF
                "Possible", "Probable" -> PowerState.MAYBE
                "NotPlanned" -> PowerState.ON
                else -> PowerState.UNKNOWN
            }
            val startIdx = (startMin / 30).coerceIn(0, 48)
            val endIdx = ((endMin + 29) / 30).coerceIn(0, 48)
            for (idx in startIdx until endIdx) {
                halves[idx] = state
            }
        }

        val hoursMap = halvesToDtekHourMap(halves)
        val groupMap = target.getOrPut(epochSec) { LinkedHashMap() }
        groupMap[gpvKey] = hoursMap
    }

    fun halvesToDtekHourMap(halves: List<PowerState>): Map<Int, String> {
        val map = HashMap<Int, String>(24)
        for (h in 1..24) {
            val first = halves.getOrElse((h - 1) * 2) { PowerState.UNKNOWN }
            val second = halves.getOrElse((h - 1) * 2 + 1) { PowerState.UNKNOWN }
            val code = when {
                first == PowerState.ON && second == PowerState.ON -> "yes"
                first == PowerState.OFF && second == PowerState.OFF -> "no"
                first == PowerState.OFF && second == PowerState.ON -> "first"
                first == PowerState.ON && second == PowerState.OFF -> "second"
                first == PowerState.MAYBE && second == PowerState.MAYBE -> "maybe"
                first == PowerState.MAYBE && second == PowerState.ON -> "mfirst"
                first == PowerState.ON && second == PowerState.MAYBE -> "msecond"
                first == PowerState.OFF || second == PowerState.OFF -> "no"
                first == PowerState.MAYBE || second == PowerState.MAYBE -> "maybe"
                else -> "yes"
            }
            map[h] = code
        }
        return map
    }

    private fun parseKyivMidnightEpochSec(isoDate: String): Long? {
        if (isoDate.isBlank()) return null
        return try {
            val localDate = try {
                OffsetDateTime.parse(isoDate).atZoneSameInstant(ScheduleMath.KYIV_ZONE).toLocalDate()
            } catch (_: Exception) {
                LocalDate.parse(isoDate.take(10))
            }
            localDate.atStartOfDay(ScheduleMath.KYIV_ZONE).toEpochSecond()
        } catch (_: Exception) {
            null
        }
    }

    private fun parseIsoMillis(iso: String): Long {
        if (iso.isBlank()) return 0L
        return try {
            Instant.parse(iso).toEpochMilli()
        } catch (_: Exception) {
            try {
                OffsetDateTime.parse(iso).toInstant().toEpochMilli()
            } catch (_: Exception) {
                0L
            }
        }
    }

    private fun getJson(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = Config.FETCH_TIMEOUT_MS
            readTimeout = Config.FETCH_TIMEOUT_MS
            useCaches = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("User-Agent", "SvitloKyiv/1.1")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("YASNO/ДТЕК відповів HTTP $code")
            }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
