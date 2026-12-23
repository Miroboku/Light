package ua.kyiv.svitlo.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class ScheduleStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val cacheFile = File(context.applicationContext.filesDir, "mirror_cache.json")
    private val historyFile = File(context.applicationContext.filesDir, "schedule_history.json")

    fun getGroup(): String = prefs.getString(KEY_GROUP, Config.DEFAULT_GROUP) ?: Config.DEFAULT_GROUP

    fun setGroup(group: String) {
        prefs.edit().putString(KEY_GROUP, group).apply()
    }

    fun getAddress(): String = prefs.getString(KEY_ADDRESS, "").orEmpty()

    fun setAddress(address: String) {
        prefs.edit().putString(KEY_ADDRESS, address.trim()).apply()
    }

    fun getTheme(): AppThemeMode = AppThemeMode.fromId(prefs.getString(KEY_THEME, AppThemeMode.SYSTEM.id))

    fun setTheme(theme: AppThemeMode) {
        prefs.edit().putString(KEY_THEME, theme.id).apply()
    }

    fun getLastCheckedAt(): Long = prefs.getLong(KEY_CHECKED_AT, 0L)

    fun setLastCheckedAt(epochMs: Long) {
        prefs.edit().putLong(KEY_CHECKED_AT, epochMs).apply()
    }

    fun readCache(): CachedMirror? {
        if (!cacheFile.exists()) return null
        return try {
            val raw = cacheFile.readText(Charsets.UTF_8)
            val fetchedAt = prefs.getLong(KEY_FETCHED_AT, 0L)
            CachedMirror(
                data = MirrorParser.parse(raw),
                rawJson = raw,
                fetchedAtMs = fetchedAt
            )
        } catch (_: Exception) {
            null
        }
    }

    fun writeCache(rawJson: String, fetchedAtMs: Long) {
        val tmp = File(cacheFile.parentFile, "mirror_cache.tmp")
        tmp.writeText(rawJson, Charsets.UTF_8)
        if (!tmp.renameTo(cacheFile)) {
            cacheFile.writeText(rawJson, Charsets.UTF_8)
            tmp.delete()
        }
        prefs.edit().putLong(KEY_FETCHED_AT, fetchedAtMs).apply()
    }

    fun readHistoryForGroup(group: String): List<HistoryVersion> {
        val all = readAllHistory()
        return all[group].orEmpty()
    }

    fun recordHistory(data: MirrorData, fetchedAtMs: Long) {
        val all = readAllHistory().toMutableMap()
        val nowDate = ScheduleMath.kyivNow(fetchedAtMs).date
        val oldestYmd = nowDate.minusDays(Config.HISTORY_DAYS.toLong()).toString()
        var changed = false

        val groupsToTrack = LinkedHashSet<String>()
        groupsToTrack.add(getGroup())
        groupsToTrack.add(Config.DEFAULT_GROUP)
        groupsToTrack.addAll(ScheduleMath.groupList(data))

        for (group in groupsToTrack) {
            val sched = ScheduleMath.groupSchedule(data, group)
            val list = all[group].orEmpty().toMutableList()
            val latestByDate = HashMap<String, HistoryVersion>()
            for (entry in list) {
                val prev = latestByDate[entry.dateYmd]
                if (prev == null || entry.recordedAtMs >= prev.recordedAtMs) {
                    latestByDate[entry.dateYmd] = entry
                }
            }
            val byDate = ScheduleMath.daysByYmd(sched)
            for (ymd in byDate.keys.sorted()) {
                val encoded = ScheduleMath.encodeHalves(ScheduleMath.toHalves(byDate[ymd]))
                if (latestByDate[ymd]?.halvesEncoded == encoded) continue
                list.add(
                    HistoryVersion(
                        dateYmd = ymd,
                        recordedAtMs = fetchedAtMs,
                        update = sched.update,
                        halvesEncoded = encoded
                    )
                )
                changed = true
            }
            val kept = list.filter { it.dateYmd >= oldestYmd && it.halvesEncoded.length == 48 }
            if (kept.size != list.size) changed = true
            all[group] = kept
        }

        if (changed) {
            writeAllHistory(all)
        }
    }

    private fun readAllHistory(): Map<String, List<HistoryVersion>> {
        if (!historyFile.exists()) return emptyMap()
        return try {
            val root = JSONObject(historyFile.readText(Charsets.UTF_8))
            val result = LinkedHashMap<String, List<HistoryVersion>>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val group = keys.next()
                val arr = root.optJSONArray(group) ?: continue
                val list = ArrayList<HistoryVersion>(arr.length())
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val date = o.optString("date", "")
                    val halves = o.optString("halves", "")
                    if (date.isNotEmpty() && halves.length == 48) {
                        list.add(
                            HistoryVersion(
                                dateYmd = date,
                                recordedAtMs = o.optLong("recordedAt", 0L),
                                update = o.optString("update", ""),
                                halvesEncoded = halves
                            )
                        )
                    }
                }
                result[group] = list
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun writeAllHistory(all: Map<String, List<HistoryVersion>>) {
        val root = JSONObject()
        for ((group, list) in all) {
            if (list.isEmpty()) continue
            val arr = JSONArray()
            for (e in list) {
                val obj = JSONObject()
                obj.put("date", e.dateYmd)
                obj.put("recordedAt", e.recordedAtMs)
                obj.put("update", e.update)
                obj.put("halves", e.halvesEncoded)
                arr.put(obj)
            }
            root.put(group, arr)
        }
        val tmp = File(historyFile.parentFile, "schedule_history.tmp")
        tmp.writeText(root.toString(), Charsets.UTF_8)
        if (!tmp.renameTo(historyFile)) {
            historyFile.writeText(root.toString(), Charsets.UTF_8)
            tmp.delete()
        }
    }

    companion object {
        private const val PREFS_NAME = "svitlo_kyiv_prefs"
        private const val KEY_GROUP = "group"
        private const val KEY_ADDRESS = "address"
        private const val KEY_THEME = "theme"
        private const val KEY_FETCHED_AT = "fetched_at"
        private const val KEY_CHECKED_AT = "checked_at"
    }
}
