package com.iremindme.app.presentation.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.iremindme.app.data.local.dao.InformationItemDao
import com.iremindme.app.data.local.dao.ReminderPolicyDao
import com.iremindme.app.data.local.model.InformationItemWithDetails
import com.iremindme.app.domain.model.AttachmentKind
import com.iremindme.app.domain.model.ItemStatus
import com.iremindme.app.domain.model.ItemType
import com.iremindme.app.presentation.state.statistics.DayActivity
import com.iremindme.app.presentation.state.statistics.HeatmapDay
import com.iremindme.app.presentation.state.statistics.StatisticsUiState
import java.text.SimpleDateFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.Calendar
import java.util.Locale
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update

class StatisticsViewModel(
    private val informationItemDao: InformationItemDao,
    private val reminderPolicyDao: ReminderPolicyDao,
    application: Application
) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(StatisticsUiState(isLoading = true))
    val state = _state.asStateFlow()

    init {
        observeStatistics()
    }

    private fun observeStatistics() {
        combine(
            informationItemDao.observeAllItemsWithDetails(),
            reminderPolicyDao.observeEnabledPolicies()
        ) { allItemsWithDetails, enabledPolicies ->
            val vaultItems = allItemsWithDetails.filter { it.item.status != ItemStatus.TRASHED }

            val voiceItems = vaultItems.filter { entry ->
                entry.item.itemType == ItemType.VOICE ||
                    entry.attachments.any {
                        it.kind == AttachmentKind.VOICE || it.kind == AttachmentKind.AUDIO
                    }
            }
            val textItems = vaultItems.filter { entry ->
                entry.attachments.isEmpty() &&
                    (entry.item.itemType == ItemType.TEXT ||
                        entry.item.itemType == ItemType.NOTE ||
                        entry.item.itemType == ItemType.CHECKLIST ||
                        entry.item.itemType == ItemType.LINK)
            }
            val imageCount = vaultItems.sumOf { entry ->
                entry.attachments.count { it.kind == AttachmentKind.IMAGE }
            }
            val totalVoiceDuration = vaultItems.sumOf { entry ->
                entry.attachments
                    .filter { it.kind == AttachmentKind.VOICE || it.kind == AttachmentKind.AUDIO }
                    .sumOf { it.durationMs ?: 0L }
            }
            val avgLen = if (textItems.isNotEmpty()) {
                textItems.sumOf { it.item.previewText.length } / textItems.size
            } else {
                0
            }

            StatisticsUiState(
                totalMessages = vaultItems.size,
                voiceMessagesCount = voiceItems.size,
                textMessagesCount = textItems.size,
                totalVoiceDurationMs = totalVoiceDuration,
                scheduledMessagesCount = enabledPolicies.size,
                activityLast7Days = calculateLast7DaysActivity(vaultItems).toPersistentList(),
                heatmapData = calculateHeatmapData(vaultItems).toPersistentList(),
                avgMessageLength = avgLen,
                imageCount = imageCount,
                currentStreak = calculateCurrentStreak(vaultItems),
                bestStreak = calculateBestStreak(vaultItems),
                isLoading = false
            )
        }
            .flowOn(Dispatchers.Default)
            .onEach { computed -> _state.update { computed } }
            .launchIn(viewModelScope)
    }

    private fun calculateCurrentStreak(items: List<InformationItemWithDetails>): Int {
        if (items.isEmpty()) return 0

        val activeDays = items.map { entry ->
            Calendar.getInstance().apply {
                timeInMillis = entry.item.createdAt
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }.distinct().sortedDescending()

        val today = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val yesterday = today - 24L * 60L * 60L * 1000L

        if (activeDays.isEmpty() || (activeDays[0] < today && activeDays[0] < yesterday)) {
            return 0
        }

        var streak = 0
        var expectedDay = if (activeDays[0] == today) today else yesterday

        for (day in activeDays) {
            if (day == expectedDay) {
                streak++
                expectedDay -= 24L * 60L * 60L * 1000L
            } else if (day < expectedDay) {
                break
            }
        }

        return streak
    }

    private fun calculateBestStreak(items: List<InformationItemWithDetails>): Int {
        if (items.isEmpty()) return 0

        val activeDays = items.map { entry ->
            Calendar.getInstance().apply {
                timeInMillis = entry.item.createdAt
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }.distinct().sorted()

        if (activeDays.isEmpty()) return 0

        var bestStreak = 0
        var currentStreak = 1

        for (i in 1 until activeDays.size) {
            val prevDay = activeDays[i - 1]
            val currDay = activeDays[i]

            if (currDay - prevDay == 24L * 60L * 60L * 1000L) {
                currentStreak++
            } else {
                bestStreak = maxOf(bestStreak, currentStreak)
                currentStreak = 1
            }
        }

        return maxOf(bestStreak, currentStreak)
    }

    private fun calculateLast7DaysActivity(items: List<InformationItemWithDetails>): List<DayActivity> {
        val dateFormat = SimpleDateFormat("EEE", Locale.getDefault())
        val days = mutableListOf<DayActivity>()

        for (i in 6 downTo 0) {
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, -i)
            val dayName = dateFormat.format(cal.time)

            val startOfDay = cal.apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

            val endOfDay = cal.apply {
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }.timeInMillis

            val count = items.count { it.item.createdAt in startOfDay..endOfDay }
            days.add(DayActivity(dayName, count))
        }
        return days
    }

    private fun calculateHeatmapData(items: List<InformationItemWithDetails>): List<HeatmapDay> {
        val endDate = LocalDate.now()
        val startDate = endDate.minusWeeks(15).with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))

        val countsByDate = items
            .asSequence()
            .map {
                Instant.ofEpochMilli(it.item.createdAt)
                    .atZone(ZoneId.systemDefault())
                    .toLocalDate()
            }
            .filter { !it.isBefore(startDate) && !it.isAfter(endDate) }
            .groupingBy { it }
            .eachCount()

        val heatmapData = mutableListOf<HeatmapDay>()
        var currentDate = startDate
        while (!currentDate.isAfter(endDate)) {
            heatmapData.add(HeatmapDay(currentDate, countsByDate[currentDate] ?: 0))
            currentDate = currentDate.plusDays(1)
        }
        return heatmapData
    }
}
