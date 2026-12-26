package com.iremindme.app.presentation.screen.payments

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iremindme.app.R
import com.iremindme.app.data.local.entity.PaymentCadence
import com.iremindme.app.data.local.entity.RecurringPaymentEntity
import com.iremindme.app.domain.payments.PaymentSuggestionHelper
import com.iremindme.app.domain.payments.ReceiptDraftPrefill
import com.iremindme.app.domain.payments.RenewalScheduleCalculator
import com.iremindme.app.presentation.components.expressive.ExpressiveEmptyState
import com.iremindme.app.presentation.components.expressive.ExpressiveGroupedCard
import com.iremindme.app.presentation.components.expressive.ExpressiveLoadingIndicator
import com.iremindme.app.presentation.theme.LocalAppHaptics
import com.iremindme.app.presentation.theme.Spacing
import com.iremindme.app.presentation.viewmodel.CurrencyTotal
import com.iremindme.app.presentation.viewmodel.PaymentItemUiModel
import com.iremindme.app.presentation.viewmodel.PaymentsViewModel
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Currency
import java.util.Locale
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentsScreen(
    onNavigateBack: () -> Unit,
    viewModel: PaymentsViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = LocalAppHaptics.current

    var showEditorDialog by remember { mutableStateOf(false) }
    var editingPayment by remember { mutableStateOf<RecurringPaymentEntity?>(null) }
    var pendingDelete by remember { mutableStateOf<RecurringPaymentEntity?>(null) }

    LaunchedEffect(state.statusMessage) {
        val message = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearStatus()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Payments & Renewals") },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            haptics.performSelection()
                            onNavigateBack()
                        },
                        modifier = Modifier.sizeIn(
                            minWidth = Spacing.minTouchTarget,
                            minHeight = Spacing.minTouchTarget,
                        ),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.round_arrow_back_24),
                            contentDescription = "Back",
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    haptics.performSelection()
                    viewModel.clearError()
                    editingPayment = null
                    showEditorDialog = true
                },
                shape = RoundedCornerShape(18.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.round_add_24),
                    contentDescription = "Add payment",
                )
            }
        },
    ) { innerPadding ->
        if (state.isLoading) {
            ExpressiveLoadingIndicator(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )
        } else {
            val isEmpty = state.activePayments.isEmpty() && state.inactivePayments.isEmpty()

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(
                    start = Spacing.lg,
                    end = Spacing.lg,
                    top = Spacing.sm,
                    bottom = 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                item(key = "privacy_banner") {
                    PrivacyNoticeBanner()
                    Spacer(Modifier.height(Spacing.xs))
                }

                if (state.activeTotalsByCurrency.isNotEmpty() || state.upcomingTotalsByCurrency.isNotEmpty()) {
                    item(key = "totals_summary") {
                        TotalsSummaryCard(
                            activeTotals = state.activeTotalsByCurrency,
                            upcomingTotals = state.upcomingTotalsByCurrency,
                        )
                        Spacer(Modifier.height(Spacing.xs))
                    }
                }

                if (isEmpty) {
                    item(key = "empty_state") {
                        ExpressiveEmptyState(
                            title = "No tracked renewals yet",
                            subtitle = "Add subscriptions, bills, or memberships manually to track upcoming renewal dates privately on this device.",
                            iconPainter = painterResource(R.drawable.round_autorenew_24),
                            actionLabel = "Add payment",
                            onAction = {
                                viewModel.clearError()
                                editingPayment = null
                                showEditorDialog = true
                            },
                            modifier = Modifier.fillParentMaxHeight(0.65f),
                        )
                    }
                } else {
                    if (state.upcomingPayments.isNotEmpty()) {
                        item(key = "header_upcoming") {
                            SectionHeader(
                                title = "Upcoming (30 days)",
                                count = state.upcomingPayments.size,
                            )
                        }
                        itemsIndexed(
                            items = state.upcomingPayments,
                            key = { _, item -> "upcoming_${item.entity.id}" },
                        ) { index, item ->
                            PaymentRowCard(
                                item = item,
                                index = index,
                                count = state.upcomingPayments.size,
                                onToggleActive = { active ->
                                    haptics.performToggle()
                                    viewModel.toggleActive(item.entity.id, active)
                                },
                                onEdit = {
                                    haptics.performSelection()
                                    viewModel.clearError()
                                    editingPayment = item.entity
                                    showEditorDialog = true
                                },
                                onDelete = {
                                    haptics.performSelection()
                                    pendingDelete = item.entity
                                },
                                onScheduleReminders = {
                                    haptics.performSelection()
                                    viewModel.scheduleCountdownReminder(item.entity)
                                },
                            )
                        }
                    }

                    if (state.laterActivePayments.isNotEmpty()) {
                        item(key = "header_active") {
                            Spacer(Modifier.height(Spacing.xs))
                            SectionHeader(
                                title = "Active",
                                count = state.laterActivePayments.size,
                            )
                        }
                        itemsIndexed(
                            items = state.laterActivePayments,
                            key = { _, item -> "active_${item.entity.id}" },
                        ) { index, item ->
                            PaymentRowCard(
                                item = item,
                                index = index,
                                count = state.laterActivePayments.size,
                                onToggleActive = { active ->
                                    haptics.performToggle()
                                    viewModel.toggleActive(item.entity.id, active)
                                },
                                onEdit = {
                                    haptics.performSelection()
                                    viewModel.clearError()
                                    editingPayment = item.entity
                                    showEditorDialog = true
                                },
                                onDelete = {
                                    haptics.performSelection()
                                    pendingDelete = item.entity
                                },
                                onScheduleReminders = {
                                    haptics.performSelection()
                                    viewModel.scheduleCountdownReminder(item.entity)
                                },
                            )
                        }
                    }

                    if (state.inactivePayments.isNotEmpty()) {
                        item(key = "header_inactive") {
                            Spacer(Modifier.height(Spacing.xs))
                            SectionHeader(
                                title = "Paused",
                                count = state.inactivePayments.size,
                            )
                        }
                        itemsIndexed(
                            items = state.inactivePayments,
                            key = { _, item -> "inactive_${item.entity.id}" },
                        ) { index, item ->
                            PaymentRowCard(
                                item = item,
                                index = index,
                                count = state.inactivePayments.size,
                                onToggleActive = { active ->
                                    haptics.performToggle()
                                    viewModel.toggleActive(item.entity.id, active)
                                },
                                onEdit = {
                                    haptics.performSelection()
                                    viewModel.clearError()
                                    editingPayment = item.entity
                                    showEditorDialog = true
                                },
                                onDelete = {
                                    haptics.performSelection()
                                    pendingDelete = item.entity
                                },
                                onScheduleReminders = {
                                    haptics.performSelection()
                                    viewModel.scheduleCountdownReminder(item.entity)
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEditorDialog) {
        PaymentEditorDialog(
            existing = editingPayment,
            errorMessage = state.errorMessage,
            onExtractFromReceipt = { rawText -> viewModel.prefillFromReceipt(rawText) },
            onDismiss = {
                viewModel.clearError()
                showEditorDialog = false
                editingPayment = null
            },
            onSave = { serviceName, amount, currency, cadence, customDays, nextDate, label, reminders, notes ->
                val saved = viewModel.savePayment(
                    existing = editingPayment,
                    serviceName = serviceName,
                    amountInput = amount,
                    currencyCode = currency,
                    cadence = cadence,
                    customIntervalDaysInput = customDays,
                    nextRenewalDate = nextDate,
                    paymentMethodLabel = label,
                    reminderDaysBefore = reminders,
                    notes = notes,
                )
                if (saved) {
                    haptics.performConfirm()
                    showEditorDialog = false
                    editingPayment = null
                }
            },
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete payment?") },
            text = {
                Text("Remove \"${target.serviceName}\" from your local tracker?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptics.performConfirm()
                        viewModel.deletePayment(target.id)
                        pendingDelete = null
                    },
                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDelete = null },
                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun PrivacyNoticeBanner() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.md),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Icon(
                painter = painterResource(R.drawable.round_security_24),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .padding(top = Spacing.xxs)
                    .size(22.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text(
                    text = "Local-only tracking",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "No bank linking or SMS scanning. Never enter card numbers, CVVs, PINs, or OTPs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TotalsSummaryCard(
    activeTotals: List<CurrencyTotal>,
    upcomingTotals: List<CurrencyTotal>,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            if (upcomingTotals.isNotEmpty()) {
                Text(
                    text = "Due in next 30 days",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    upcomingTotals.forEach { total ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                text = "${total.formattedTotal} (${total.currencyCode})",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs),
                            )
                        }
                    }
                }
            }
            if (activeTotals.isNotEmpty()) {
                Text(
                    text = "Active tracked total",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    activeTotals.forEach { total ->
                        Text(
                            text = "${total.formattedTotal} (${total.currencyCode})",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    count: Int,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.xs, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaymentRowCard(
    item: PaymentItemUiModel,
    index: Int,
    count: Int,
    onToggleActive: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onScheduleReminders: () -> Unit,
) {
    val entity = item.entity
    val dateFormatter = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    val renewalText = entity.nextRenewalAt?.let {
        RenewalScheduleCalculator.epochMillisToLocalDate(it).format(dateFormatter)
    }

    ExpressiveGroupedCard(index = index, count = count) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entity.serviceName,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (entity.isActive) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!entity.paymentMethodLabel.isNullOrBlank()) {
                        Text(
                            text = entity.paymentMethodLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (item.formattedAmount != null) {
                    Spacer(Modifier.width(Spacing.sm))
                    Text(
                        text = item.formattedAmount,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (entity.isActive) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                BadgeChip(
                    text = cadenceLabel(entity.cadence, entity.customIntervalDays),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (renewalText != null) {
                    BadgeChip(
                        text = "Next: $renewalText",
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    )
                }
                item.daysUntilRenewal?.let { days ->
                    val (label, container, content) = when {
                        !entity.isActive -> Triple(
                            "Paused",
                            MaterialTheme.colorScheme.surfaceContainerHighest,
                            MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        days < 0 -> Triple(
                            "Overdue ${-days}d",
                            MaterialTheme.colorScheme.errorContainer,
                            MaterialTheme.colorScheme.onErrorContainer,
                        )
                        days == 0L -> Triple(
                            "Due today",
                            MaterialTheme.colorScheme.tertiaryContainer,
                            MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        days <= 7 -> Triple(
                            "In ${days}d",
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        else -> Triple(
                            "In ${days}d",
                            MaterialTheme.colorScheme.secondaryContainer,
                            MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    BadgeChip(text = label, containerColor = container, contentColor = content)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
                ) {
                    Switch(
                        checked = entity.isActive,
                        onCheckedChange = onToggleActive,
                    )
                    Spacer(Modifier.width(Spacing.sm))
                    Text(
                        text = if (entity.isActive) "Active" else "Paused",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (entity.isActive) {
                        val reminderSummary = remember(entity.reminderDaysBefore) {
                            RenewalScheduleCalculator.parseReminderDays(entity.reminderDaysBefore)
                                .joinToString(", ") { "${it}d" } + " before"
                        }
                        TextButton(
                            onClick = onScheduleReminders,
                            modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.round_notifications_24),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(Spacing.xs))
                            Text(
                                text = reminderSummary,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.sizeIn(
                            minWidth = Spacing.minTouchTarget,
                            minHeight = Spacing.minTouchTarget,
                        ),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.round_edit_24),
                            contentDescription = "Edit ${entity.serviceName}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.sizeIn(
                            minWidth = Spacing.minTouchTarget,
                            minHeight = Spacing.minTouchTarget,
                        ),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.round_delete_24),
                            contentDescription = "Delete ${entity.serviceName}",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BadgeChip(
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun PaymentEditorDialog(
    existing: RecurringPaymentEntity?,
    errorMessage: String?,
    onExtractFromReceipt: (String) -> ReceiptDraftPrefill?,
    onDismiss: () -> Unit,
    onSave: (
        serviceName: String,
        amount: String,
        currency: String,
        cadence: String,
        customIntervalDays: String,
        nextDate: LocalDate?,
        paymentMethodLabel: String,
        reminders: String,
        notes: String,
    ) -> Unit,
) {
    var serviceName by remember(existing) { mutableStateOf(existing?.serviceName.orEmpty()) }
    var amountText by remember(existing) {
        mutableStateOf(
            existing?.amountMinor?.let { minor ->
                val digits = existing.currencyCode
                    ?.let { code -> runCatching { Currency.getInstance(code).defaultFractionDigits }.getOrNull() }
                    ?.coerceAtLeast(0)
                    ?: 2
                BigDecimal.valueOf(minor, digits).toPlainString()
            }.orEmpty()
        )
    }
    var currencyCode by remember(existing) { mutableStateOf(existing?.currencyCode ?: PaymentsViewModel.DEFAULT_CURRENCY) }
    var cadence by remember(existing) { mutableStateOf(existing?.cadence ?: PaymentCadence.MONTHLY) }
    var customDays by remember(existing) { mutableStateOf(existing?.customIntervalDays?.toString().orEmpty()) }
    var nextDate by remember(existing) {
        mutableStateOf(
            existing?.nextRenewalAt?.let { RenewalScheduleCalculator.epochMillisToLocalDate(it) }
                ?: LocalDate.now().plusMonths(1)
        )
    }
    var paymentMethodLabel by remember(existing) { mutableStateOf(existing?.paymentMethodLabel.orEmpty()) }
    var reminderDays by remember(existing) { mutableStateOf(existing?.reminderDaysBefore ?: "7,1") }
    var notes by remember(existing) { mutableStateOf(existing?.notes.orEmpty()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showReceiptHelper by remember { mutableStateOf(false) }
    var receiptText by remember { mutableStateOf("") }
    var receiptFeedback by remember { mutableStateOf<String?>(null) }

    val serviceSuggestions = remember(serviceName) {
        PaymentSuggestionHelper.commonServiceSuggestions(serviceName, limit = 6)
    }

    val dateFormatter = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    val cadences = listOf(
        PaymentCadence.WEEKLY,
        PaymentCadence.MONTHLY,
        PaymentCadence.QUARTERLY,
        PaymentCadence.YEARLY,
        PaymentCadence.CUSTOM,
        PaymentCadence.ONE_TIME,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add payment" else "Edit payment") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(Spacing.md),
                        )
                    }
                }

                OutlinedButton(
                    onClick = { showReceiptHelper = !showReceiptHelper },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = Spacing.minTouchTarget),
                ) {
                    Icon(
                        painter = painterResource(
                            if (showReceiptHelper) R.drawable.round_expand_less_24
                            else R.drawable.round_expand_more_24
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(Spacing.sm))
                    Text("Paste receipt / renewal text")
                }

                AnimatedVisibility(visible = showReceiptHelper) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(Spacing.md),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            OutlinedTextField(
                                value = receiptText,
                                onValueChange = { receiptText = it },
                                label = { Text("Receipt or renewal notice") },
                                placeholder = { Text("e.g. Netflix $15.99 monthly renews 2026-06-01") },
                                maxLines = 4,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                TextButton(
                                    onClick = {
                                        val prefill = onExtractFromReceipt(receiptText)
                                        if (prefill == null) {
                                            receiptFeedback = "No details detected. You can fill fields manually."
                                        } else {
                                            prefill.serviceName?.let { serviceName = it }
                                            prefill.amountInput?.let { amountText = it }
                                            prefill.currencyCode?.let { currencyCode = it }
                                            prefill.nextRenewalDate?.let { nextDate = it }
                                            prefill.cadence?.let { cadence = it }
                                            receiptFeedback = "Details extracted. Review before saving."
                                        }
                                    },
                                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
                                ) {
                                    Text("Extract details")
                                }
                            }
                            receiptFeedback?.let { msg ->
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = serviceName,
                    onValueChange = { serviceName = it },
                    label = { Text("Service or bill name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (serviceSuggestions.isNotEmpty()) {
                    Text(
                        text = "Suggestions",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                    ) {
                        serviceSuggestions.forEach { suggestion ->
                            FilterChip(
                                selected = serviceName.equals(suggestion, ignoreCase = true),
                                onClick = { serviceName = suggestion },
                                label = { Text(suggestion) },
                                modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Amount") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1.6f),
                    )
                    OutlinedTextField(
                        value = currencyCode,
                        onValueChange = { currencyCode = it.uppercase(Locale.ROOT).take(3) },
                        label = { Text("Currency") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier.weight(1f),
                    )
                }

                Text(
                    text = "Cadence",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    cadences.forEach { option ->
                        FilterChip(
                            selected = cadence == option,
                            onClick = { cadence = option },
                            label = { Text(cadenceLabel(option, null)) },
                            modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
                        )
                    }
                }

                if (cadence == PaymentCadence.CUSTOM) {
                    OutlinedTextField(
                        value = customDays,
                        onValueChange = { customDays = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Repeat every (days)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = Spacing.minTouchTarget),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.round_calendar_today_24),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(Spacing.sm))
                    Text("Next renewal: ${nextDate?.format(dateFormatter) ?: "Not set"}")
                }

                OutlinedTextField(
                    value = paymentMethodLabel,
                    onValueChange = { paymentMethodLabel = it },
                    label = { Text("Payment label (no card numbers)") },
                    placeholder = { Text("e.g. Personal card, Checking") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = reminderDays,
                    onValueChange = { reminderDays = it },
                    label = { Text("Remind days before (comma-separated)") },
                    placeholder = { Text("7,1") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        serviceName,
                        amountText,
                        currencyCode,
                        cadence,
                        customDays,
                        nextDate,
                        paymentMethodLabel,
                        reminderDays,
                        notes,
                    )
                },
                modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
            ) {
                Text("Cancel")
            }
        },
    )

    if (showDatePicker) {
        val initialMillis = nextDate
            ?.atStartOfDay(ZoneOffset.UTC)
            ?.toInstant()
            ?.toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            nextDate = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDatePicker = false },
                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
                ) {
                    Text("Cancel")
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

private fun cadenceLabel(cadence: String, customIntervalDays: Int?): String = when (cadence.uppercase(Locale.ROOT)) {
    PaymentCadence.WEEKLY -> "Weekly"
    PaymentCadence.MONTHLY -> "Monthly"
    PaymentCadence.QUARTERLY -> "Quarterly"
    PaymentCadence.YEARLY -> "Yearly"
    PaymentCadence.CUSTOM -> customIntervalDays?.let { "Every ${it}d" } ?: "Custom"
    PaymentCadence.ONE_TIME -> "One-time"
    else -> cadence
}
