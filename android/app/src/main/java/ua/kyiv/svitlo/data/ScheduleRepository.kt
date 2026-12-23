package ua.kyiv.svitlo.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

sealed class FetchResult {
    data class Success(
        val cached: CachedMirror,
        val updatedSchedule: Boolean
    ) : FetchResult()

    data class Failure(
        val message: String
    ) : FetchResult()
}

class ScheduleRepository(
    val store: ScheduleStore
) {
    suspend fun fetchLatest(): FetchResult = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        try {
            val url = URL("${Config.MIRROR_URL}?t=$nowMs")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = Config.FETCH_TIMEOUT_MS
                readTimeout = Config.FETCH_TIMEOUT_MS
                useCaches = false
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("User-Agent", "SvitloKyiv/1.0")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    return@withContext FetchResult.Failure("GitHub відповів HTTP $code")
                }
                val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val fresh = MirrorParser.parse(raw)
                val existing = store.readCache()
                val chosen = chooseNewer(existing, CachedMirror(fresh, raw, nowMs))
                val updated = existing == null ||
                    ScheduleMath.updateRank(chosen.data.factUpdate) > ScheduleMath.updateRank(existing.data.factUpdate) ||
                    chosen.data.lastUpdatedEpochMs > existing.data.lastUpdatedEpochMs

                store.writeCache(chosen.rawJson, chosen.fetchedAtMs)
                store.setLastCheckedAt(nowMs)
                store.recordHistory(chosen.data, chosen.fetchedAtMs)

                FetchResult.Success(cached = chosen, updatedSchedule = updated)
            } finally {
                conn.disconnect()
            }
        } catch (_: SocketTimeoutException) {
            FetchResult.Failure("Час очікування вичерпано")
        } catch (_: UnknownHostException) {
            FetchResult.Failure("Немає зв’язку з GitHub")
        } catch (_: IOException) {
            FetchResult.Failure("Немає зв’язку з GitHub")
        } catch (e: Exception) {
            FetchResult.Failure(ScheduleMath.capitalizeUk(e.message ?: "Помилка"))
        }
    }

    private fun chooseNewer(existing: CachedMirror?, incoming: CachedMirror): CachedMirror {
        if (existing == null) return incoming
        val ra = ScheduleMath.updateRank(existing.data.factUpdate)
        val rb = ScheduleMath.updateRank(incoming.data.factUpdate)
        return when {
            ra != rb -> if (ra > rb) existing else incoming
            existing.fetchedAtMs > incoming.fetchedAtMs -> existing
            else -> incoming
        }
    }
}
