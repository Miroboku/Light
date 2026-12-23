package ua.kyiv.svitlo.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object ScheduleMath {

    private val UK_LOCALE: Locale = Locale.forLanguageTag("uk-UA")

    val KYIV_ZONE: ZoneId = try {
        ZoneId.of("Europe/Kyiv")
    } catch (_: Exception) {
        ZoneId.of("Europe/Kiev")
    }

    val DAYS_MINI: List<String> = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Нд")

    private val CLOCK_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", UK_LOCALE)
    private val DAY_FULL_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM", UK_LOCALE)
    private val RECEIVED_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", UK_LOCALE)

    private val UPDATE_REGEX = Regex("""^(\d{2})\.(\d{2})\.(\d{4})\s+(\d{2}):(\d{2})$""")
    private val SHORT_STAMP_REGEX = Regex("""^(\d{2}\.\d{2})\.\d{4}\s+(\d{2}:\d{2})$""")

    fun kyivNow(epochMs: Long = System.currentTimeMillis()): KyivNow {
        val zdt = Instant.ofEpochMilli(epochMs).atZone(KYIV_ZONE)
        val date = zdt.toLocalDate()
        return KyivNow(
            date = date,
            ymd = date.toString(),
            minutes = zdt.hour * 60 + zdt.minute,
            epochMs = epochMs
        )
    }

    fun epochSecToKyivYmd(epochSec: Long): String {
        return Instant.ofEpochSecond(epochSec).atZone(KYIV_ZONE).toLocalDate().toString()
    }

    fun groupLabel(group: String): String = group.replace(Regex("^GPV", RegexOption.IGNORE_CASE), "")

    fun stateText(state: PowerState): String = when (state) {
        PowerState.ON -> "Світло є"
        PowerState.OFF -> "Світла немає"
        PowerState.MAYBE -> "Можливе відключення"
        PowerState.UNKNOWN -> "Немає даних"
    }

    fun fmtTime(minutes: Int): String {
        val safe = minutes.coerceAtLeast(0)
        val h = safe / 60
        val m = safe % 60
        return "%02d:%02d".format(Locale.US, h, m)
    }

    fun fmtDuration(minutes: Int): String {
        val safe = minutes.coerceAtLeast(0)
        val h = safe / 60
        val m = safe % 60
        if (h == 0) return "$m\u00A0хв"
        return if (m > 0) "$h\u00A0год $m\u00A0хв" else "$h\u00A0год"
    }

    fun fmtClock(epochMs: Long): String {
        if (epochMs <= 0L) return "—"
        return Instant.ofEpochMilli(epochMs).atZone(KYIV_ZONE).format(CLOCK_FMT)
    }

    fun fmtReceived(epochMs: Long): String {
        if (epochMs <= 0L) return "—"
        val zdt: ZonedDateTime = Instant.ofEpochMilli(epochMs).atZone(KYIV_ZONE)
        return "${zdt.format(RECEIVED_FMT)}, ${zdt.format(CLOCK_FMT)}"
    }

    fun dateLabel(date: LocalDate): String = date.format(DAY_FULL_FMT)

    fun capitalizeUk(text: String): String {
        if (text.isEmpty()) return text
        return text.replaceFirstChar { if (it.isLowerCase()) it.titlecase(UK_LOCALE) else it.toString() }
    }

    fun toHalves(hours: Map<Int, String>?): List<PowerState> {
        val out = ArrayList<PowerState>(48)
        for (h in 1..24) {
            when (hours?.get(h)) {
                "yes" -> {
                    out.add(PowerState.ON)
                    out.add(PowerState.ON)
                }
                "no" -> {
                    out.add(PowerState.OFF)
                    out.add(PowerState.OFF)
                }
                "first" -> {
                    out.add(PowerState.OFF)
                    out.add(PowerState.ON)
                }
                "second" -> {
                    out.add(PowerState.ON)
                    out.add(PowerState.OFF)
                }
                "maybe" -> {
                    out.add(PowerState.MAYBE)
                    out.add(PowerState.MAYBE)
                }
                "mfirst" -> {
                    out.add(PowerState.MAYBE)
                    out.add(PowerState.ON)
                }
                "msecond" -> {
                    out.add(PowerState.ON)
                    out.add(PowerState.MAYBE)
                }
                else -> {
                    out.add(PowerState.UNKNOWN)
                    out.add(PowerState.UNKNOWN)
                }
            }
        }
        return out
    }

    fun encodeHalves(halves: List<PowerState>): String {
        val sb = StringBuilder(halves.size)
        for (state in halves) {
            sb.append(
                when (state) {
                    PowerState.ON -> '+'
                    PowerState.OFF -> '-'
                    PowerState.MAYBE -> '?'
                    PowerState.UNKNOWN -> '.'
                }
            )
        }
        return sb.toString()
    }

    fun decodeHalves(encoded: String): List<PowerState> {
        return encoded.map { ch ->
            when (ch) {
                '+' -> PowerState.ON
                '-' -> PowerState.OFF
                '?' -> PowerState.MAYBE
                else -> PowerState.UNKNOWN
            }
        }
    }

    fun runs(halves: List<PowerState>): List<PowerRun> {
        if (halves.isEmpty()) return emptyList()
        val res = mutableListOf<PowerRun>()
        var start = 0
        for (i in 1..halves.size) {
            if (i == halves.size || halves[i] != halves[start]) {
                res.add(PowerRun(state = halves[start], fromMin = start * 30, toMin = i * 30))
                start = i
            }
        }
        return res
    }

    fun rangeText(run: PowerRun): String = "${fmtTime(run.fromMin)}–${fmtTime(run.toMin)}"

    fun outagesWord(n: Int): String {
        val mod10 = n % 10
        val mod100 = n % 100
        return if (mod10 in 1..4 && mod100 !in 11..14) "відключення" else "відключень"
    }

    fun versionsWord(n: Int): String {
        val mod10 = n % 10
        val mod100 = n % 100
        return when {
            mod10 == 1 && mod100 != 11 -> "версія"
            mod10 in 2..4 && mod100 !in 12..14 -> "версії"
            else -> "версій"
        }
    }

    fun groupSchedule(data: MirrorData, group: String): GroupSchedule {
        val days = LinkedHashMap<Long, Map<Int, String>>()
        for ((ts, groupMap) in data.factDays) {
            val slots = groupMap[group]
            if (slots != null) {
                days[ts] = slots
            }
        }
        return GroupSchedule(
            update = data.factUpdate,
            daysByEpochSec = days,
            presetByWeekday = data.presetDays[group]
        )
    }

    fun groupList(data: MirrorData): List<String> {
        val factKeys = linkedSetOf<String>()
        for (groupMap in data.factDays.values) {
            factKeys.addAll(groupMap.keys)
        }
        val keys = when {
            factKeys.isNotEmpty() -> factKeys
            data.presetDays.isNotEmpty() -> data.presetDays.keys
            else -> data.schNames.keys
        }
        return keys.sortedWith(compareBy<String>(
            { groupSortMajor(it) },
            { groupSortMinor(it) },
            { it }
        ))
    }

    private fun groupSortMajor(group: String): Int {
        val clean = groupLabel(group)
        return clean.substringBefore('.').toIntOrNull() ?: Int.MAX_VALUE
    }

    private fun groupSortMinor(group: String): Int {
        val clean = groupLabel(group)
        return clean.substringAfter('.', "0").toIntOrNull() ?: Int.MAX_VALUE
    }

    fun daysByYmd(schedule: GroupSchedule): Map<String, Map<Int, String>> {
        val map = LinkedHashMap<String, Map<Int, String>>()
        for ((ts, slots) in schedule.daysByEpochSec) {
            map[epochSecToKyivYmd(ts)] = slots
        }
        return map
    }

    fun daySchedule(schedule: GroupSchedule, date: LocalDate): DaySchedule {
        val fact = daysByYmd(schedule)[date.toString()]
        if (fact != null) {
            return DaySchedule(source = DaySource.FACT, halves = toHalves(fact))
        }
        val weekday = date.dayOfWeek.value // 1 = Monday .. 7 = Sunday
        val preset = schedule.presetByWeekday?.get(weekday)
        if (preset != null) {
            return DaySchedule(source = DaySource.PRESET, halves = toHalves(preset))
        }
        return DaySchedule(source = DaySource.NONE, halves = toHalves(null))
    }

    fun offSummary(halves: List<PowerState>): OffSummary {
        val offRuns = runs(halves).filter { it.state == PowerState.OFF }
        val offMin = offRuns.sumOf { it.toMin - it.fromMin }
        return OffSummary(offRuns = offRuns, offMinutes = offMin)
    }

    fun periodModel(today: DaySchedule, tomorrow: DaySchedule, nowMin: Int): PeriodModel {
        val idx = (nowMin / 30).coerceIn(0, 47)
        val withTomorrow = tomorrow.source == DaySource.FACT
        val seq = if (withTomorrow) today.halves + tomorrow.halves else today.halves
        val cur = seq[idx]
        var start = idx
        while (start > 0 && seq[start - 1] == cur) {
            start--
        }
        var next = -1
        for (i in (idx + 1) until seq.size) {
            if (seq[i] != cur) {
                next = i
                break
            }
        }
        val all = runs(seq)
        val curRunIdx = all.indexOfFirst { idx * 30 >= it.fromMin && idx * 30 < it.toMin }
        val horizon = seq.size * 30
        val events = if (curRunIdx >= 0 && curRunIdx + 2 < all.size) {
            all.drop(curRunIdx + 2).map { run ->
                UpcomingEvent(
                    atMin = run.fromMin,
                    toMin = run.toMin,
                    state = run.state,
                    openEnd = run.toMin == horizon
                )
            }
        } else {
            emptyList()
        }
        return PeriodModel(
            current = cur,
            nowMin = nowMin,
            startMin = start * 30,
            nextMin = if (next >= 0) next * 30 else null,
            nextState = if (next >= 0) seq[next] else null,
            withTomorrow = withTomorrow,
            events = events
        )
    }

    private fun atClock(min: Int): String =
        if (min >= 1440) "завтра о ${fmtTime(min - 1440)}" else "о ${fmtTime(min)}"

    private fun fromClock(min: Int): String =
        if (min >= 1440) "завтра з ${fmtTime(min - 1440)}" else "з ${fmtTime(min)}"

    fun eventTime(min: Int): String =
        if (min >= 1440) "завтра ${fmtTime(min - 1440)}" else fmtTime(min)

    fun nextText(model: PeriodModel): String {
        val nextMin = model.nextMin
        if (nextMin == null) {
            return if (!model.withTomorrow) {
                "Без змін до кінця доби"
            } else {
                "Без змін до кінця завтрашнього дня"
            }
        }
        return when (model.nextState) {
            PowerState.OFF -> "Вимкнення ${atClock(nextMin)}"
            PowerState.ON -> if (model.current == PowerState.OFF) {
                "Увімкнення ${atClock(nextMin)}"
            } else {
                "Без відключень ${fromClock(nextMin)}"
            }
            PowerState.MAYBE -> if (model.current == PowerState.OFF) {
                "Можливе увімкнення ${atClock(nextMin)}"
            } else {
                "Можливе вимкнення ${atClock(nextMin)}"
            }
            else -> "Немає даних ${fromClock(nextMin)}"
        }
    }

    fun eventText(event: UpcomingEvent): String {
        val what = when (event.state) {
            PowerState.OFF -> "Вимкнення"
            PowerState.ON -> "Увімкнення"
            PowerState.MAYBE -> "Можливе відключення"
            PowerState.UNKNOWN -> "Немає даних"
        }
        val span = if (event.openEnd) {
            if (event.toMin >= 2880) "до кінця завтра" else "до кінця доби"
        } else {
            fmtDuration(event.toMin - event.atMin)
        }
        return "$what · $span"
    }

    fun offDiff(oldHalves: List<PowerState>, newHalves: List<PowerState>): OffDiff {
        fun ranges(mask: List<Boolean>): List<String> {
            val mapped = mask.map { if (it) PowerState.OFF else PowerState.ON }
            return runs(mapped).filter { it.state == PowerState.OFF }.map { rangeText(it) }
        }
        val added = ranges(newHalves.indices.map { i ->
            newHalves[i] == PowerState.OFF && oldHalves.getOrNull(i) != PowerState.OFF
        })
        val removed = ranges(newHalves.indices.map { i ->
            newHalves[i] != PowerState.OFF && oldHalves.getOrNull(i) == PowerState.OFF
        })
        return OffDiff(added = added, removed = removed)
    }

    fun changeText(entry: HistoryVersion, previous: HistoryVersion?): String {
        val halves = decodeHalves(entry.halvesEncoded)
        val summary = offSummary(halves)
        val total = if (summary.offMinutes > 0) {
            "без світла ${fmtDuration(summary.offMinutes)}"
        } else {
            "без відключень"
        }
        if (previous == null) return "Перша версія · $total"
        val diff = offDiff(decodeHalves(previous.halvesEncoded), halves)
        val parts = mutableListOf<String>()
        if (diff.added.isNotEmpty()) parts.add("нові відключення ${diff.added.joinToString(", ")}")
        if (diff.removed.isNotEmpty()) parts.add("скасовано ${diff.removed.joinToString(", ")}")
        if (parts.isEmpty()) parts.add("змінилися можливі відключення")
        return "${capitalizeUk(parts.joinToString("; "))} · $total"
    }

    fun updateRank(text: String?): Long {
        val match = UPDATE_REGEX.matchEntire(text?.trim().orEmpty()) ?: return 0L
        val (dd, mm, yyyy, hh, min) = match.destructured
        return "$yyyy$mm$dd$hh$min".toLongOrNull() ?: 0L
    }

    fun shortStamp(update: String): String {
        val match = SHORT_STAMP_REGEX.matchEntire(update.trim()) ?: return update
        val (dm, hm) = match.destructured
        return "$dm, $hm"
    }

    fun mirrorStatusOf(data: MirrorData, nowMs: Long = System.currentTimeMillis()): MirrorStatus {
        val age = if (data.lastUpdatedEpochMs > 0L) nowMs - data.lastUpdatedEpochMs else Long.MAX_VALUE
        return if (data.lastUpdateOk == false || age > Config.MIRROR_STALE_MS) {
            MirrorStatus.STALE
        } else {
            MirrorStatus.OK
        }
    }
}
