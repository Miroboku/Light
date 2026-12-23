package ua.kyiv.svitlo.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.time.Instant

sealed class FetchResult {
    data class Success(
        val cached: CachedMirror,
        val updatedSchedule: Boolean,
        val directOk: Boolean,
        val directError: String = "",
        val mirrorOk: Boolean,
        val mirrorError: String = "",
        val mirrorLastUpdatedMs: Long = 0L
    ) : FetchResult()

    data class Failure(
        val message: String
    ) : FetchResult()
}

class ScheduleRepository(
    val store: ScheduleStore
) {
    /**
     * Fetches live schedule directly from official YASNO / DTEK Kyiv API first,
     * in parallel with the GitHub mirror (used for weekly presets and fallback).
     */
    suspend fun fetchLatest(): FetchResult = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        val existing = store.readCache()

        val (directResult, mirrorResult) = coroutineScope {
            val directDeferred = async { YasnoApi.fetchPlannedOutages() }
            val mirrorDeferred = async { fetchMirrorRaw(nowMs) }
            directDeferred.await() to mirrorDeferred.await()
        }

        val direct = directResult.getOrNull()
        val mirror = mirrorResult.getOrNull()

        if (direct == null && mirror == null) {
            val msg = friendlyError(directResult.exceptionOrNull() ?: mirrorResult.exceptionOrNull())
            return@withContext FetchResult.Failure(msg)
        }

        val mergedData = mergeSources(
            direct = direct,
            mirror = mirror,
            existing = existing?.data,
            nowMs = nowMs
        )

        val serialized = MirrorParser.serialize(mergedData)
        val chosen = CachedMirror(data = mergedData, rawJson = serialized, fetchedAtMs = nowMs)

        val updated = existing == null ||
            ScheduleMath.updateRank(mergedData.factUpdate) > ScheduleMath.updateRank(existing.data.factUpdate) ||
            mergedData.factDays != existing.data.factDays ||
            mergedData.attentionText != existing.data.attentionText

        store.writeCache(chosen.rawJson, chosen.fetchedAtMs)
        store.setLastCheckedAt(nowMs)
        store.recordHistory(chosen.data, chosen.fetchedAtMs)

        FetchResult.Success(
            cached = chosen,
            updatedSchedule = updated,
            directOk = direct != null,
            directError = directResult.exceptionOrNull()?.let { friendlyError(it) }.orEmpty(),
            mirrorOk = mirror != null,
            mirrorError = mirrorResult.exceptionOrNull()?.let { friendlyError(it) }.orEmpty(),
            mirrorLastUpdatedMs = mirror?.lastUpdatedEpochMs ?: existing?.data?.lastUpdatedEpochMs ?: 0L
        )
    }

    fun mergeSources(
        direct: YasnoDirectPayload?,
        mirror: MirrorData?,
        existing: MirrorData?,
        nowMs: Long
    ): MirrorData {
        val base = mirror ?: existing

        val mergedFactDays = LinkedHashMap<Long, Map<String, Map<Int, String>>>()
        if (base != null) {
            for ((ts, groupMap) in base.factDays) {
                mergedFactDays[ts] = LinkedHashMap(groupMap)
            }
        }
        if (direct != null) {
            for ((ts, groupMap) in direct.factDays) {
                val existingDay = mergedFactDays[ts]?.toMutableMap() ?: LinkedHashMap()
                existingDay.putAll(groupMap)
                mergedFactDays[ts] = existingDay
            }
        }

        val mirrorUpdate = mirror?.factUpdate.orEmpty()
        val directUpdate = direct?.factUpdateText.orEmpty()
        val existingUpdate = existing?.factUpdate.orEmpty()
        val chosenFactUpdate = listOf(directUpdate, mirrorUpdate, existingUpdate)
            .maxByOrNull { ScheduleMath.updateRank(it) }
            .orEmpty()

        val attentionText = when {
            direct != null && direct.emergencyShutdowns -> {
                mirror?.attentionText?.takeIf { it.isNotBlank() }
                    ?: "За наказом НЕК Укренерго у Києві введені екстрені відключення електроенергії.\nГрафіки відключень тимчасово не діють."
            }
            direct != null && direct.factDays.isNotEmpty() -> {
                // Direct official API confirmed active planned schedule; ignore stale emergency notice.
                null
            }
            else -> mirror?.attentionText ?: existing?.attentionText
        }

        val lastUpdatedMs = when {
            direct != null -> nowMs
            mirror != null -> mirror.lastUpdatedEpochMs
            else -> existing?.lastUpdatedEpochMs ?: nowMs
        }
        val lastUpdatedIso = when {
            direct != null -> Instant.ofEpochMilli(nowMs).toString()
            mirror != null -> mirror.lastUpdatedIso
            else -> existing?.lastUpdatedIso ?: Instant.ofEpochMilli(nowMs).toString()
        }

        return MirrorData(
            lastUpdatedIso = lastUpdatedIso,
            lastUpdatedEpochMs = lastUpdatedMs,
            lastUpdateOk = if (direct != null) true else mirror?.lastUpdateOk,
            attentionText = attentionText,
            factUpdate = chosenFactUpdate,
            factDays = mergedFactDays,
            presetDays = mirror?.presetDays ?: existing?.presetDays ?: emptyMap(),
            schNames = mirror?.schNames ?: existing?.schNames ?: emptyMap(),
            directSource = direct != null
        )
    }

    private fun fetchMirrorRaw(nowMs: Long): Result<MirrorData> {
        return try {
            val url = URL("${Config.MIRROR_URL}?t=$nowMs")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = Config.FETCH_TIMEOUT_MS
                readTimeout = Config.FETCH_TIMEOUT_MS
                useCaches = false
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("User-Agent", "SvitloKyiv/1.1")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    return Result.failure(IllegalStateException("GitHub відповів HTTP $code"))
                }
                val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                Result.success(MirrorParser.parse(raw))
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun friendlyError(e: Throwable?): String = when (e) {
        is SocketTimeoutException -> "Час очікування вичерпано"
        is UnknownHostException, is IOException -> "Немає зв’язку з сервером"
        else -> ScheduleMath.capitalizeUk(e?.message ?: "Помилка")
    }
}
