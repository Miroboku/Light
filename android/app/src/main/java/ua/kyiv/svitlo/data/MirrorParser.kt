package ua.kyiv.svitlo.data

import org.json.JSONObject
import java.time.Instant

object MirrorParser {

    fun parse(rawJson: String): MirrorData {
        val root = JSONObject(rawJson)
        val lastUpdatedIso = root.optString("lastUpdated", "")
        val lastUpdatedMs = parseIsoMillis(lastUpdatedIso)

        val statusObj = root.optJSONObject("lastUpdateStatus")
        val lastUpdateOk = if (statusObj != null && statusObj.has("ok") && !statusObj.isNull("ok")) {
            statusObj.optBoolean("ok")
        } else {
            null
        }

        val attentionObj = root.optJSONObject("attention")
        val attentionText = attentionObj
            ?.optString("text", "")
            ?.takeIf { it.isNotBlank() && it != "null" }

        val factObj = root.optJSONObject("fact")
            ?: throw IllegalArgumentException("Відповідь не містить поля fact")
        val factUpdate = factObj.optString("update", "")
        val factDataObj = factObj.optJSONObject("data")
            ?: throw IllegalArgumentException("Відповідь не містить поля fact.data")

        val factDays = LinkedHashMap<Long, Map<String, Map<Int, String>>>()
        val tsKeys = factDataObj.keys()
        while (tsKeys.hasNext()) {
            val tsKey = tsKeys.next()
            val ts = tsKey.toLongOrNull() ?: continue
            val dayObj = factDataObj.optJSONObject(tsKey) ?: continue
            val groupMap = LinkedHashMap<String, Map<Int, String>>()
            val gKeys = dayObj.keys()
            while (gKeys.hasNext()) {
                val gKey = gKeys.next()
                val slotsObj = dayObj.optJSONObject(gKey) ?: continue
                groupMap[gKey] = parseHourMap(slotsObj)
            }
            factDays[ts] = groupMap
        }

        val presetObj = root.optJSONObject("preset")
            ?: throw IllegalArgumentException("Відповідь не містить поля preset")

        val presetDays = LinkedHashMap<String, Map<Int, Map<Int, String>>>()
        val presetDataObj = presetObj.optJSONObject("data")
        if (presetDataObj != null) {
            val gKeys = presetDataObj.keys()
            while (gKeys.hasNext()) {
                val gKey = gKeys.next()
                val weekObj = presetDataObj.optJSONObject(gKey) ?: continue
                val weekMap = LinkedHashMap<Int, Map<Int, String>>()
                for (dayNum in 1..7) {
                    val hoursObj = weekObj.optJSONObject(dayNum.toString()) ?: continue
                    weekMap[dayNum] = parseHourMap(hoursObj)
                }
                presetDays[gKey] = weekMap
            }
        }

        val schNames = LinkedHashMap<String, String>()
        val schNamesObj = presetObj.optJSONObject("sch_names")
        if (schNamesObj != null) {
            val keys = schNamesObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                schNames[k] = schNamesObj.optString(k, "")
            }
        }

        return MirrorData(
            lastUpdatedIso = lastUpdatedIso,
            lastUpdatedEpochMs = lastUpdatedMs,
            lastUpdateOk = lastUpdateOk,
            attentionText = attentionText,
            factUpdate = factUpdate,
            factDays = factDays,
            presetDays = presetDays,
            schNames = schNames
        )
    }

    private fun parseHourMap(obj: JSONObject): Map<Int, String> {
        val map = HashMap<Int, String>(24)
        for (h in 1..24) {
            val value = obj.optString(h.toString(), "")
            if (value.isNotEmpty()) {
                map[h] = value
            }
        }
        return map
    }

    private fun parseIsoMillis(iso: String): Long {
        if (iso.isBlank()) return 0L
        return try {
            Instant.parse(iso).toEpochMilli()
        } catch (_: Exception) {
            0L
        }
    }
}
