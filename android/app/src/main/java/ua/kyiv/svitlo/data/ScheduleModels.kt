package ua.kyiv.svitlo.data

import java.time.LocalDate

enum class PowerState {
    ON,
    OFF,
    MAYBE,
    UNKNOWN
}

enum class DaySource {
    FACT,
    PRESET,
    NONE
}

enum class MirrorStatus {
    IDLE,
    LOADING,
    OK,
    STALE,
    ERROR
}

enum class AppThemeMode(val id: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromId(id: String?): AppThemeMode = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

data class MirrorData(
    val lastUpdatedIso: String,
    val lastUpdatedEpochMs: Long,
    val lastUpdateOk: Boolean?,
    val attentionText: String?,
    val factUpdate: String,
    val factDays: Map<Long, Map<String, Map<Int, String>>>,
    val presetDays: Map<String, Map<Int, Map<Int, String>>>,
    val schNames: Map<String, String>,
    val directSource: Boolean = false
)

data class CachedMirror(
    val data: MirrorData,
    val rawJson: String,
    val fetchedAtMs: Long
)

data class GroupSchedule(
    val update: String,
    val daysByEpochSec: Map<Long, Map<Int, String>>,
    val presetByWeekday: Map<Int, Map<Int, String>>?
)

data class DaySchedule(
    val source: DaySource,
    val halves: List<PowerState>
)

data class PowerRun(
    val state: PowerState,
    val fromMin: Int,
    val toMin: Int
)

data class UpcomingEvent(
    val atMin: Int,
    val toMin: Int,
    val state: PowerState,
    val openEnd: Boolean
)

data class PeriodModel(
    val current: PowerState,
    val nowMin: Int,
    val startMin: Int,
    val nextMin: Int?,
    val nextState: PowerState?,
    val withTomorrow: Boolean,
    val events: List<UpcomingEvent>
)

data class OffSummary(
    val offRuns: List<PowerRun>,
    val offMinutes: Int
)

data class OffDiff(
    val added: List<String>,
    val removed: List<String>
)

data class HistoryVersion(
    val dateYmd: String,
    val recordedAtMs: Long,
    val update: String,
    val halvesEncoded: String
)

data class KyivNow(
    val date: LocalDate,
    val ymd: String,
    val minutes: Int,
    val epochMs: Long
)

data class MirrorUiState(
    val status: MirrorStatus = MirrorStatus.IDLE,
    val message: String = "",
    val checkedAtMs: Long = 0L,
    val lastUpdatedMs: Long = 0L,
    val directStatus: MirrorStatus = MirrorStatus.IDLE,
    val directMessage: String = ""
)
