package com.iremindme.app.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.iremindme.app.data.local.dao.InformationItemDao
import com.iremindme.app.data.local.dao.RecurringPaymentDao
import com.iremindme.app.data.local.dao.ReminderPolicyDao
import com.iremindme.app.data.local.entity.InformationItemEntity
import com.iremindme.app.data.local.entity.PaymentCadence
import com.iremindme.app.data.local.entity.RecurringPaymentEntity
import com.iremindme.app.data.local.entity.ReminderPolicyEntity
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.domain.model.ItemStatus
import com.iremindme.app.domain.model.ItemType
import com.iremindme.app.domain.model.ReminderScheduleType
import com.iremindme.app.domain.payments.PaymentSuggestionHelper
import com.iremindme.app.domain.payments.ReceiptDraftPrefill
import com.iremindme.app.domain.payments.RenewalScheduleCalculator
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CurrencyTotal(
    val currencyCode: String,
    val totalMinor: Long,
    val formattedTotal: String,
)

data class PaymentItemUiModel(
    val entity: RecurringPaymentEntity,
    val formattedAmount: String?,
    val daysUntilRenewal: Long?,
    val isUpcomingWithin30Days: Boolean,
    val isOverdue: Boolean,
)

data class PaymentsUiState(
    val activePayments: List<PaymentItemUiModel> = emptyList(),
    val upcomingPayments: List<PaymentItemUiModel> = emptyList(),
    val laterActivePayments: List<PaymentItemUiModel> = emptyList(),
    val inactivePayments: List<PaymentItemUiModel> = emptyList(),
    val activeTotalsByCurrency: List<CurrencyTotal> = emptyList(),
    val upcomingTotalsByCurrency: List<CurrencyTotal> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
)

class PaymentsViewModel(
    private val recurringPaymentDao: RecurringPaymentDao,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() },
    private val informationItemDao: InformationItemDao? = null,
    private val reminderPolicyDao: ReminderPolicyDao? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PaymentsUiState())
    val uiState: StateFlow<PaymentsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            recurringPaymentDao.observeAll().collect { entities ->
                val nowMs = nowProvider()
                val zoneId = zoneIdProvider()

                val items = entities.map { entity ->
                    val daysUntil = entity.nextRenewalAt?.let {
                        RenewalScheduleCalculator.daysUntilRenewal(it, nowMs, zoneId)
                    }
                    val isOverdue = entity.isActive && daysUntil != null && daysUntil < 0
                    val isUpcoming = entity.isActive && daysUntil != null && daysUntil <= UPCOMING_WINDOW_DAYS
                    PaymentItemUiModel(
                        entity = entity,
                        formattedAmount = RenewalScheduleCalculator.formatAmount(
                            amountMinor = entity.amountMinor,
                            currencyCode = entity.currencyCode,
                        ),
                        daysUntilRenewal = daysUntil,
                        isUpcomingWithin30Days = isUpcoming,
                        isOverdue = isOverdue,
                    )
                }

                val active = items.filter { it.entity.isActive }
                val upcoming = active.filter { it.isUpcomingWithin30Days }
                val laterActive = active.filterNot { it.isUpcomingWithin30Days }
                val inactive = items.filterNot { it.entity.isActive }

                _uiState.update { current ->
                    current.copy(
                        activePayments = active,
                        upcomingPayments = upcoming,
                        laterActivePayments = laterActive,
                        inactivePayments = inactive,
                        activeTotalsByCurrency = computeTotalsByCurrency(active),
                        upcomingTotalsByCurrency = computeTotalsByCurrency(upcoming),
                        isLoading = false,
                    )
                }
            }
        }
    }

    /**
     * Validates and inserts/updates a payment entry.
     * Returns `true` if validation passed and save was dispatched, or `false` if rejected.
     */
    fun savePayment(
        existing: RecurringPaymentEntity? = null,
        serviceName: String,
        amountInput: String,
        currencyCode: String,
        cadence: String,
        customIntervalDaysInput: String = "",
        nextRenewalDate: LocalDate?,
        paymentMethodLabel: String = "",
        reminderDaysBefore: String = "7,1",
        notes: String = "",
    ): Boolean {
        val trimmedName = serviceName.trim()
        if (trimmedName.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Please enter a service or bill name.") }
            return false
        }

        val trimmedPaymentLabel = paymentMethodLabel.trim()
        if (!RenewalScheduleCalculator.validateNoSensitiveCredentials(trimmedPaymentLabel)) {
            _uiState.update {
                it.copy(
                    errorMessage = "Do not enter card numbers or sensitive digits in the payment method label. Use a short nickname instead (e.g. \"Personal card\")."
                )
            }
            return false
        }

        val trimmedNotes = notes.trim()
        if (!RenewalScheduleCalculator.validateNoSensitiveCredentials(trimmedNotes)) {
            _uiState.update {
                it.copy(
                    errorMessage = "Do not enter card numbers or sensitive digits in notes."
                )
            }
            return false
        }

        val normalizedCurrency = currencyCode.trim().uppercase(Locale.ROOT).ifEmpty { DEFAULT_CURRENCY }
        val amountMinor = if (amountInput.isBlank()) {
            null
        } else {
            val parsed = RenewalScheduleCalculator.parseAmountToMinor(amountInput, normalizedCurrency)
            if (parsed == null) {
                _uiState.update { it.copy(errorMessage = "Enter a valid non-negative amount.") }
                return false
            }
            parsed
        }

        val normalizedCadence = cadence.uppercase(Locale.ROOT)
        val customDays = if (normalizedCadence == PaymentCadence.CUSTOM) {
            val parsedDays = customIntervalDaysInput.trim().toIntOrNull()
            if (parsedDays == null || parsedDays <= 0) {
                _uiState.update { it.copy(errorMessage = "Custom interval must be a positive number of days.") }
                return false
            }
            parsedDays
        } else {
            null
        }

        val normalizedReminders = RenewalScheduleCalculator.parseReminderDays(reminderDaysBefore)
            .joinToString(",")
        val nowMs = nowProvider()
        val zoneId = zoneIdProvider()
        val nextRenewalAt = nextRenewalDate?.let {
            RenewalScheduleCalculator.localDateToEpochMillis(it, zoneId)
        }

        val entity = RecurringPaymentEntity(
            id = existing?.id ?: UUID.randomUUID().toString(),
            serviceName = trimmedName,
            amountMinor = amountMinor,
            currencyCode = normalizedCurrency,
            cadence = normalizedCadence,
            customIntervalDays = customDays,
            nextRenewalAt = nextRenewalAt,
            trialEndsAt = existing?.trialEndsAt,
            sourceApp = existing?.sourceApp,
            paymentMethodLabel = trimmedPaymentLabel.ifEmpty { null },
            linkedItemId = existing?.linkedItemId,
            reminderDaysBefore = normalizedReminders,
            isActive = existing?.isActive ?: true,
            notes = trimmedNotes.ifEmpty { null },
            createdAt = existing?.createdAt ?: nowMs,
            updatedAt = nowMs,
        )

        _uiState.update { it.copy(errorMessage = null) }
        viewModelScope.launch {
            recurringPaymentDao.upsert(entity)
            _uiState.update {
                it.copy(
                    statusMessage = if (existing == null) "Payment added" else "Payment updated"
                )
            }
        }
        return true
    }

    fun toggleActive(id: String, isActive: Boolean) {
        viewModelScope.launch {
            recurringPaymentDao.setActive(
                id = id,
                isActive = isActive,
                updatedAt = nowProvider(),
            )
        }
    }

    fun deletePayment(id: String) {
        viewModelScope.launch {
            recurringPaymentDao.deleteById(id)
            _uiState.update { it.copy(statusMessage = "Payment deleted") }
        }
    }

    /**
     * Parses pasted receipt / renewal text into a draft prefill without saving automatically.
     */
    fun prefillFromReceipt(rawText: String): ReceiptDraftPrefill? =
        PaymentSuggestionHelper.parseReceiptText(rawText)

    /**
     * Creates or updates a linked vault item and reminder policy for [payment] using its
     * configured `reminderDaysBefore` countdown schedule.
     */
    fun scheduleCountdownReminder(payment: RecurringPaymentEntity) {
        val nextRenewalAt = payment.nextRenewalAt
        if (nextRenewalAt == null) {
            _uiState.update { it.copy(statusMessage = "Set a next renewal date first to schedule reminders.") }
            return
        }
        val itemDao = informationItemDao
        val policyDao = reminderPolicyDao
        if (itemDao == null || policyDao == null) {
            _uiState.update { it.copy(statusMessage = "Reminder scheduling is not connected yet.") }
            return
        }

        val zoneId = zoneIdProvider()
        val nowMs = nowProvider()
        val daysList = RenewalScheduleCalculator.parseReminderDays(payment.reminderDaysBefore)
        val reminderDates = RenewalScheduleCalculator.computeReminderDates(
            nextRenewalAt = nextRenewalAt,
            daysBeforeRaw = payment.reminderDaysBefore,
            zoneId = zoneId,
        )
        val today = RenewalScheduleCalculator.epochMillisToLocalDate(nowMs, zoneId)
        val nextDate = reminderDates.firstOrNull { !it.isBefore(today) } ?: reminderDates.lastOrNull()
        val triggerAtMs = nextDate
            ?.atTime(DEFAULT_REMINDER_HOUR, 0)
            ?.atZone(zoneId)
            ?.toInstant()
            ?.toEpochMilli()
            ?: nextRenewalAt

        val daysLabel = daysList.joinToString(", ") { "${it}d" }
        val amountText = RenewalScheduleCalculator.formatAmount(payment.amountMinor, payment.currencyCode)
        val renewalDate = RenewalScheduleCalculator.epochMillisToLocalDate(nextRenewalAt, zoneId)
        val preview = buildString {
            append("Renewal on ").append(renewalDate)
            if (amountText != null) append(" · ").append(amountText)
            append(" · Remind ").append(daysLabel).append(" before")
        }

        viewModelScope.launch {
            val itemId = payment.linkedItemId ?: UUID.randomUUID().toString()
            val existingItem = itemDao.getItemById(itemId)
            val item = InformationItemEntity(
                id = itemId,
                spaceId = existingItem?.spaceId ?: DEFAULT_SPACE_ID,
                legacyMessageId = existingItem?.legacyMessageId,
                itemType = existingItem?.itemType ?: ItemType.NOTE,
                title = "${payment.serviceName} renewal",
                previewText = preview,
                replyToItemId = existingItem?.replyToItemId,
                priority = existingItem?.priority ?: ItemPriority.NORMAL,
                status = ItemStatus.ACTIVE,
                isPinned = existingItem?.isPinned ?: false,
                isFavorite = existingItem?.isFavorite ?: false,
                createdAt = existingItem?.createdAt ?: nowMs,
                updatedAt = nowMs,
            )
            itemDao.upsertItem(item)

            val existingPolicy = policyDao.getPolicyByItemId(itemId)
            val policy = ReminderPolicyEntity(
                id = existingPolicy?.id ?: UUID.randomUUID().toString(),
                itemId = itemId,
                scheduleType = ReminderScheduleType.ONE_SHOT,
                nextTriggerAt = triggerAtMs,
                recurrenceRule = existingPolicy?.recurrenceRule,
                priority = existingPolicy?.priority ?: ItemPriority.NORMAL,
                deferralCount = existingPolicy?.deferralCount ?: 0,
                reviewCount = existingPolicy?.reviewCount ?: 0,
                dismissalCount = existingPolicy?.dismissalCount ?: 0,
                isDormant = false,
                isEnabled = true,
                lastTriggeredAt = existingPolicy?.lastTriggeredAt,
                lastReviewedAt = existingPolicy?.lastReviewedAt,
                createdAt = existingPolicy?.createdAt ?: nowMs,
                updatedAt = nowMs,
            )
            policyDao.upsertPolicy(policy)

            if (payment.linkedItemId != itemId) {
                recurringPaymentDao.upsert(payment.copy(linkedItemId = itemId, updatedAt = nowMs))
            }

            _uiState.update {
                it.copy(statusMessage = "Reminder scheduled for ${payment.serviceName} ($daysLabel before)")
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun computeTotalsByCurrency(items: List<PaymentItemUiModel>): List<CurrencyTotal> {
        return items
            .mapNotNull { item ->
                val amount = item.entity.amountMinor ?: return@mapNotNull null
                val currency = item.entity.currencyCode?.trim()?.uppercase(Locale.ROOT)
                    ?.takeIf { it.isNotEmpty() } ?: DEFAULT_CURRENCY
                currency to amount
            }
            .groupBy({ it.first }, { it.second })
            .entries
            .sortedBy { it.key }
            .map { (currency, amounts) ->
                val sum = amounts.sum()
                CurrencyTotal(
                    currencyCode = currency,
                    totalMinor = sum,
                    formattedTotal = RenewalScheduleCalculator.formatAmount(sum, currency) ?: sum.toString(),
                )
            }
    }

    companion object {
        const val UPCOMING_WINDOW_DAYS = 30L
        const val DEFAULT_CURRENCY = "USD"
        private const val DEFAULT_SPACE_ID = "inbox"
        private const val DEFAULT_REMINDER_HOUR = 9
    }
}
