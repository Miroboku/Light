package ua.kyiv.svitlo.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.kyiv.svitlo.data.AppThemeMode
import ua.kyiv.svitlo.data.Config
import ua.kyiv.svitlo.data.HistoryVersion
import ua.kyiv.svitlo.data.MirrorData
import ua.kyiv.svitlo.data.MirrorStatus
import ua.kyiv.svitlo.data.MirrorUiState
import ua.kyiv.svitlo.data.PowerRun
import ua.kyiv.svitlo.data.ScheduleMath
import java.time.LocalDate

enum class ScreenRoute { MAIN, HISTORY, SETTINGS }

@Composable
fun SvitloAppBar(
    title: String,
    subtitle: String,
    showBack: Boolean,
    onBack: () -> Unit = {},
    actions: @Composable () -> Unit = {}
) {
    val colors = LocalSvitloColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .windowInsetsPadding(WindowInsets.statusBars)
            .height(64.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showBack) {
            TopBarIconButton(
                iconPath = SvitloPaths.ARROW_BACK,
                tint = colors.onSurface,
                onClick = onBack
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = if (showBack) 0.dp else 12.dp, end = 4.dp)
        ) {
            Text(
                text = title,
                color = colors.onSurface,
                fontSize = 22.sp,
                lineHeight = 28.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = colors.onSurfaceVariant,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            actions()
        }
    }
}

@Composable
private fun SpinningSyncIndicator() {
    val colors = LocalSvitloColors.current
    val transition = rememberInfiniteTransition(label = "sync")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )
    Box(
        modifier = Modifier.size(48.dp),
        contentAlignment = Alignment.Center
    ) {
        SymbolIcon(
            pathData = SvitloPaths.SYNC,
            tint = colors.primary,
            size = 24.dp,
            modifier = Modifier.rotate(angle)
        )
    }
}

@Composable
fun MainScreen(
    data: MirrorData?,
    mirror: MirrorUiState,
    group: String,
    address: String,
    busy: Boolean,
    nowEpochMs: Long,
    availableUpdate: ua.kyiv.svitlo.data.AppReleaseInfo?,
    showUpdateBanner: Boolean,
    updateDownloadState: ua.kyiv.svitlo.data.UpdateDownloadState,
    snackbarHostState: SnackbarHostState,
    onRefresh: () -> Unit,
    onInstallUpdate: () -> Unit,
    onDismissUpdate: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDtek: () -> Unit,
    onOpenSettings: () -> Unit,
    onSegmentTap: (PowerRun) -> Unit
) {
    val colors = LocalSvitloColors.current
    val now = ScheduleMath.kyivNow(nowEpochMs)
    val tomorrowDate = now.date.plusDays(1)
    val sched = data?.let { ScheduleMath.groupSchedule(it, group) }
    val today = sched?.let { ScheduleMath.daySchedule(it, now.date) }
    val tomorrow = sched?.let { ScheduleMath.daySchedule(it, tomorrowDate) }
    val model = if (today != null && tomorrow != null) {
        ScheduleMath.periodModel(today, tomorrow, now.minutes)
    } else {
        null
    }

    val cleanAddress = address.trim()
    val groupNum = ScheduleMath.groupLabel(group)
    val title = if (cleanAddress.isNotEmpty()) cleanAddress else "Група $groupNum"
    val statusSuffix = when {
        sched != null && sched.update.isNotBlank() -> "від ${ScheduleMath.shortStamp(sched.update)}"
        sched != null -> "графік отримано"
        busy -> "завантаження…"
        else -> "графік недоступний"
    }
    val subtitle = if (cleanAddress.isNotEmpty()) {
        "Група $groupNum · $statusSuffix"
    } else {
        when {
            sched != null && sched.update.isNotBlank() -> "Графік від ${ScheduleMath.shortStamp(sched.update)}"
            sched != null -> "Графік отримано"
            busy -> "Завантаження графіка…"
            else -> "Графік недоступний"
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surface)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            SvitloAppBar(
                title = title,
                subtitle = subtitle,
                showBack = false,
                actions = {
                    if (busy) {
                        SpinningSyncIndicator()
                    } else {
                        TopBarIconButton(
                            iconPath = SvitloPaths.REFRESH,
                            tint = colors.onSurfaceVariant,
                            onClick = onRefresh
                        )
                    }
                    TopBarIconButton(
                        iconPath = SvitloPaths.HISTORY,
                        tint = colors.onSurfaceVariant,
                        onClick = onOpenHistory
                    )
                    TopBarIconButton(
                        iconPath = SvitloPaths.OPEN_IN_BROWSER,
                        tint = colors.onSurfaceVariant,
                        onClick = onOpenDtek
                    )
                    Box {
                        TopBarIconButton(
                            iconPath = SvitloPaths.SETTINGS,
                            tint = colors.onSurfaceVariant,
                            onClick = onOpenSettings
                        )
                        if (availableUpdate != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 11.dp, end = 11.dp)
                                    .size(7.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(colors.primary)
                            )
                        }
                    }
                }
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "hero") {
                    HeroCard(model = model, busy = busy)
                }

                if (data == null && !busy) {
                    item(key = "notice_offline") {
                        NoticeCard(
                            tone = NoticeTone.ERROR,
                            iconPath = SvitloPaths.CLOUD_OFF,
                            title = "Не вдалося отримати графік",
                            lines = listOf("Немає зв’язку з джерелом даних. Перевірте інтернет."),
                            actionLabel = "Спробувати ще раз",
                            onAction = onRefresh
                        )
                    }
                }

                if (data != null && mirror.status == MirrorStatus.STALE) {
                    item(key = "notice_stale") {
                        val at = ScheduleMath.fmtClock(data.lastUpdatedEpochMs)
                        NoticeCard(
                            tone = NoticeTone.WARNING,
                            iconPath = SvitloPaths.HISTORY,
                            title = "Дзеркало давно не оновлювалося",
                            lines = listOf("Останнє оновлення о $at. Графік на сайті ДТЕК міг змінитися."),
                            actionLabel = "Звірити із сайтом ДТЕК",
                            filledAction = true,
                            onAction = onOpenDtek
                        )
                    }
                }

                val attention = data?.attentionText
                if (!attention.isNullOrBlank()) {
                    item(key = "notice_attention") {
                        NoticeCard(
                            tone = NoticeTone.NEUTRAL,
                            iconPath = SvitloPaths.INFO,
                            title = "Повідомлення ДТЕК",
                            lines = attention.split(Regex("\\n+")).map { it.trim() }
                        )
                    }
                }

                if (today != null) {
                    item(key = "today") {
                        DayCard(
                            title = "Сьогодні",
                            subtitle = ScheduleMath.dateLabel(now.date),
                            day = today,
                            nowMin = now.minutes,
                            bigStrip = true,
                            onSegmentTap = onSegmentTap
                        )
                    }
                }

                if (tomorrow != null) {
                    item(key = "tomorrow") {
                        DayCard(
                            title = "Завтра",
                            subtitle = ScheduleMath.dateLabel(tomorrowDate),
                            day = tomorrow,
                            nowMin = null,
                            bigStrip = false,
                            onSegmentTap = onSegmentTap
                        )
                    }
                }

                val preset = sched?.presetByWeekday
                if (!preset.isNullOrEmpty()) {
                    item(key = "week") {
                        WeekCard(
                            presetByWeekday = preset,
                            todayWeekday = now.date.dayOfWeek.value,
                            nowMin = now.minutes
                        )
                    }
                }

                if (availableUpdate != null && showUpdateBanner) {
                    item(key = "notice_update") {
                        UpdateNoticeCard(
                            release = availableUpdate,
                            downloadState = updateDownloadState,
                            onInstallClick = onInstallUpdate,
                            onDismiss = onDismissUpdate
                        )
                    }
                }

                item(key = "sources") {
                    SourcesSection(mirror = mirror, onOpenDtek = onOpenDtek)
                }

                item(key = "bottom_inset") {
                    Spacer(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars))
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 12.dp)
        )
    }
}

@Composable
fun HistoryScreen(
    group: String,
    address: String,
    versions: List<HistoryVersion>,
    nowEpochMs: Long,
    onBack: () -> Unit
) {
    val colors = LocalSvitloColors.current
    val now = ScheduleMath.kyivNow(nowEpochMs)
    val todayYmd = now.date.toString()
    val tomorrowYmd = now.date.plusDays(1).toString()
    val yesterdayYmd = now.date.minusDays(1).toString()

    val byDate = versions.groupBy { it.dateYmd }
    val sortedDates = byDate.keys.sortedDescending()
    val cleanAddress = address.trim()
    val subtitle = if (cleanAddress.isNotEmpty()) {
        "$cleanAddress · група ${ScheduleMath.groupLabel(group)} · ${Config.HISTORY_DAYS} днів"
    } else {
        "Група ${ScheduleMath.groupLabel(group)} · зберігається ${Config.HISTORY_DAYS} днів"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surface)
    ) {
        SvitloAppBar(
            title = "Історія змін",
            subtitle = subtitle,
            showBack = true,
            onBack = onBack
        )

        if (sortedDates.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 64.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SymbolIcon(pathData = SvitloPaths.HISTORY, tint = colors.onSurfaceVariant, size = 48.dp)
                Text(
                    text = "Історія поки порожня",
                    color = colors.onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Кожна нова версія графіка зберігатиметься тут щоразу, коли застосунок отримує оновлення.",
                    color = colors.onSurfaceVariant,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                for (dateYmd in sortedDates) {
                    item(key = dateYmd) {
                        val list = byDate[dateYmd].orEmpty().sortedBy { it.recordedAtMs }
                        val rel = when (dateYmd) {
                            todayYmd -> "сьогодні"
                            tomorrowYmd -> "завтра"
                            yesterdayYmd -> "вчора"
                            else -> null
                        }
                        val titleDate = try {
                            ScheduleMath.capitalizeUk(ScheduleMath.dateLabel(LocalDate.parse(dateYmd)))
                        } catch (_: Exception) {
                            dateYmd
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(28.dp))
                                .background(colors.surfaceContainerLow)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = titleDate,
                                        color = colors.onSurface,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "${list.size} ${ScheduleMath.versionsWord(list.size)}",
                                        color = colors.onSurfaceVariant,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                if (rel != null) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(colors.secondaryContainer)
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = rel,
                                            color = colors.onSecondaryContainer,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }

                            for (i in list.lastIndex downTo 0) {
                                val entry = list[i]
                                val prev = if (i > 0) list[i - 1] else null
                                val latest = i == list.lastIndex
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "Отримано ${ScheduleMath.fmtReceived(entry.recordedAtMs)}",
                                            color = colors.onSurface,
                                            fontSize = 14.sp,
                                            fontWeight = if (latest) FontWeight.SemiBold else FontWeight.Normal,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (latest) {
                                            Text(
                                                text = "актуальна",
                                                color = colors.primary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                    TimelineStrip(
                                        halves = ScheduleMath.decodeHalves(entry.halvesEncoded),
                                        nowMin = null,
                                        height = if (latest) 22.dp else 16.dp,
                                        cornerRadius = 8.dp,
                                        showLabels = false,
                                        showDuration = false
                                    )
                                    Text(
                                        text = ScheduleMath.changeText(entry, prev),
                                        color = colors.onSurfaceVariant,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp
                                    )
                                    if (entry.update.isNotBlank()) {
                                        Text(
                                            text = "Версія ДТЕК від ${entry.update}",
                                            color = colors.onSurfaceVariant.copy(alpha = 0.8f),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }

                            HourAxis(nowMin = null)
                        }
                    }
                }
                item(key = "bottom_inset") {
                    Spacer(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars))
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    data: MirrorData?,
    selectedGroup: String,
    address: String,
    selectedTheme: AppThemeMode,
    currentVersion: String,
    availableUpdate: ua.kyiv.svitlo.data.AppReleaseInfo?,
    updateDownloadState: ua.kyiv.svitlo.data.UpdateDownloadState,
    checkingUpdate: Boolean,
    onAddressChange: (String) -> Unit,
    onSelectGroup: (String) -> Unit,
    onSelectTheme: (AppThemeMode) -> Unit,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: () -> Unit,
    onOpenDtek: () -> Unit,
    onBack: () -> Unit
) {
    val colors = LocalSvitloColors.current
    val availableGroups = buildList {
        val fromData = data?.let { ScheduleMath.groupList(it) }.orEmpty()
        if (fromData.isEmpty()) {
            add(Config.DEFAULT_GROUP)
        } else {
            addAll(fromData)
        }
        if (!contains(selectedGroup)) add(0, selectedGroup)
    }
    val groupRows = availableGroups.chunked(6)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surface)
    ) {
        SvitloAppBar(
            title = "Налаштування",
            subtitle = "Адреса, група і тема",
            showBack = true,
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "address_section") {
                SettingsSection(title = "Адреса") {
                    Text(
                        text = "Вкажіть вашу адресу або назву (наприклад, «Дім» чи вулицю й будинок). Вона відображатиметься в шапці застосунку та на віджеті.",
                        color = colors.onSurfaceVariant,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                    OutlinedTextField(
                        value = address,
                        onValueChange = onAddressChange,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        placeholder = {
                            Text(
                                text = "Наприклад: Дім або ваша адреса",
                                color = colors.onSurfaceVariant.copy(alpha = 0.65f)
                            )
                        },
                        trailingIcon = if (address.isNotEmpty()) {
                            {
                                TextButton(onClick = { onAddressChange("") }) {
                                    Text("Очистити", color = colors.primary, fontSize = 12.sp)
                                }
                            }
                        } else {
                            null
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = colors.onSurface,
                            unfocusedTextColor = colors.onSurface,
                            focusedBorderColor = colors.primary,
                            unfocusedBorderColor = colors.outlineVariant,
                            cursorColor = colors.primary,
                            focusedContainerColor = colors.surfaceContainer,
                            unfocusedContainerColor = colors.surfaceContainer
                        )
                    )
                }
            }

            item(key = "group_section") {
                SettingsSection(title = "Група (підчерга)") {
                    Text(
                        text = "Оберіть підчергу вашого будинку для ДТЕК Київ. Номер підчерги можна дізнатися за адресою на офіційному сайті ДТЕК.",
                        color = colors.onSurfaceVariant,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                    Button(
                        onClick = onOpenDtek,
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.secondaryContainer,
                            contentColor = colors.onSecondaryContainer
                        )
                    ) {
                        Text("Дізнатися підчергу на сайті ДТЕК")
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (row in groupRows) {
                            ConnectedToggleRow(
                                options = row.map { it to ScheduleMath.groupLabel(it) },
                                selectedValue = selectedGroup,
                                onSelect = onSelectGroup
                            )
                        }
                    }
                }
            }

            item(key = "theme_section") {
                SettingsSection(title = "Тема") {
                    ConnectedToggleRow(
                        options = listOf(
                            AppThemeMode.SYSTEM.id to "Як у системі",
                            AppThemeMode.LIGHT.id to "Світла",
                            AppThemeMode.DARK.id to "Темна"
                        ),
                        selectedValue = selectedTheme.id,
                        onSelect = { id -> onSelectTheme(AppThemeMode.fromId(id)) }
                    )
                }
            }

            item(key = "about_section") {
                SettingsSection(title = "Оновлення та про застосунок") {
                    Text(
                        text = "Поточна версія: $currentVersion",
                        color = colors.onSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    if (availableUpdate != null) {
                        UpdateNoticeCard(
                            release = availableUpdate,
                            downloadState = updateDownloadState,
                            onInstallClick = onInstallUpdate
                        )
                    } else {
                        Button(
                            onClick = onCheckUpdates,
                            enabled = !checkingUpdate,
                            shape = RoundedCornerShape(20.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.secondaryContainer,
                                contentColor = colors.onSecondaryContainer
                            )
                        ) {
                            Text(if (checkingUpdate) "Перевірка оновлень…" else "Перевірити оновлення")
                        }
                    }
                    Text(
                        text = "Дані: відкрите дзеркало outage-data-ua (kyiv.json), яке кожні кілька хвилин копіює графік із сайту ДТЕК Київські електромережі. Аварійні відключення окремого будинку тут не видно.",
                        color = colors.onSurfaceVariant,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                    Text(
                        text = "Щоб додати віджет на початковий екран, затисніть порожнє місце на робочому столі телефона → Віджети → Світло · Київ.",
                        color = colors.onSurfaceVariant,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                }
            }

            item(key = "bottom_inset") {
                Spacer(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars))
            }
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit
) {
    val colors = LocalSvitloColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            color = colors.primary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 16.dp, top = 8.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(colors.surfaceContainerLow)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            content()
        }
    }
}
