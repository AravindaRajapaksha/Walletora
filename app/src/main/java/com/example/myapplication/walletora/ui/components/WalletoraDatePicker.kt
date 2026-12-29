package com.example.myapplication.walletora.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.myapplication.walletora.domain.model.DateFormatOption
import com.example.myapplication.walletora.ui.theme.WalletoraRadius
import com.example.myapplication.walletora.ui.theme.WalletoraSpacing
import com.example.myapplication.walletora.ui.theme.WalletoraThemeTokens
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pure timezone-safe local-date <-> epoch-millis helpers for effective financial dates.
 *
 * When a user selects a calendar date without specifying an explicit time, Walletora stores
 * local noon (12:00:00) so switching device time zones never shifts a recorded transaction
 * to a neighboring calendar day, while remaining strictly >= start-of-day (00:00) opening
 * balance boundaries.
 */
object WalletoraDateHelper {
    private val fullReadableFormatter = DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.ENGLISH)

    fun toLocalDate(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()

    fun toLocalTime(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): LocalTime =
        Instant.ofEpochMilli(millis).atZone(zoneId).toLocalTime()

    private const val DATE_ONLY_SENTINEL_MS = 500L

    /**
     * Converts a selected [LocalDate] + optional [LocalTime] to epoch millis.
     * - If [explicitTime] is null (user did not set a time), anchors at 12:00:00.500 local time.
     *   Anchoring at local noon keeps the calendar date stable across device timezone shifts,
     *   and the timezone-invariant `:00.500` sub-second marker ensures date-only entries never
     *   display an invented wall-clock time even after changing device time zones.
     * - If [explicitTime] is provided, sets second = 1, nano = 0 as an explicit-time marker.
     */
    fun combineDateAndOptionalTime(
        date: LocalDate,
        explicitTime: LocalTime?,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val time = explicitTime?.withSecond(1)?.withNano(0)
            ?: LocalTime.of(12, 0, 0, (DATE_ONLY_SENTINEL_MS * 1_000_000L).toInt())
        return date.atTime(time).atZone(zoneId).toInstant().toEpochMilli()
    }

    /**
     * Returns the user-specified [LocalTime] if an explicit time was recorded, or null
     * if this timestamp represents a date-only entry.
     */
    fun extractExplicitTimeOrNull(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): LocalTime? {
        val t = toLocalTime(millis, zoneId)
        val subSecondMs = Math.floorMod(millis, 1_000L)
        val isTimezoneInvariantDateOnly = t.second == 0 && subSecondMs == DATE_ONLY_SENTINEL_MS
        val isLegacyDateOnlyNoon = t.hour == 12 && t.minute == 0 && t.second == 0 && subSecondMs == 0L
        val isStartOfDay = t.hour == 0 && t.minute == 0 && t.second == 0 && subSecondMs == 0L
        return if (isTimezoneInvariantDateOnly || isLegacyDateOnlyNoon || isStartOfDay) {
            null
        } else {
            t.withSecond(0).withNano(0)
        }
    }

    fun formatLocalDate(date: LocalDate, format: DateFormatOption): String =
        date.format(DateTimeFormatter.ofPattern(format.pattern, Locale.ENGLISH))

    fun formatFullReadable(date: LocalDate): String = date.format(fullReadableFormatter)

    fun relativeLabel(date: LocalDate, today: LocalDate = LocalDate.now()): String? = when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        today.plusDays(1) -> "Tomorrow"
        else -> null
    }
}

/**
 * Reusable Electric Indigo date (and optional time) selector for every Walletora form.
 *
 * Features:
 * - Prominent clearly labeled date card with calendar icon & readable selected date
 * - One-tap quick selection chips: Today, Yesterday, Choose Date
 * - Full calendar DatePickerDialog with month/year navigation & Electric Indigo Light/Dark theming
 * - Blocks future dates for completed transactions ([allowFutureDates] = false by default)
 * - Optional Time field that never invents a time unless explicitly chosen by the user
 * - Opening/closing the picker clears soft-keyboard focus safely without closing the parent form
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletoraDateSelector(
    label: String,
    selectedDate: LocalDate,
    dateFormat: DateFormatOption,
    onDateSelected: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    allowFutureDates: Boolean = false,
    showQuickChips: Boolean = true,
    showOptionalTime: Boolean = false,
    selectedTime: LocalTime? = null,
    onTimeSelected: ((LocalTime?) -> Unit)? = null,
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val semantic = WalletoraThemeTokens.semantic
    val today = remember { LocalDate.now() }
    val yesterday = remember(today) { today.minusDays(1) }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val formattedDate = remember(selectedDate, dateFormat) {
        WalletoraDateHelper.formatLocalDate(selectedDate, dateFormat)
    }
    val relativeTag = remember(selectedDate, today) {
        WalletoraDateHelper.relativeLabel(selectedDate, today)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(WalletoraSpacing.xs),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )

        // Primary clickable Date Field
        Surface(
            onClick = {
                focusManager.clearFocus()
                keyboardController?.hide()
                showDatePicker = true
            },
            shape = RoundedCornerShape(WalletoraRadius.input),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .semantics { contentDescription = "$label: $formattedDate" },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Column {
                        Text(
                            text = formattedDate,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        val sub = relativeTag ?: WalletoraDateHelper.formatFullReadable(selectedDate)
                        if (sub != formattedDate) {
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                Text(
                    text = "Change",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        // Quick-select row: Today | Yesterday | Choose Date
        if (showQuickChips) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                item {
                    FilterChip(
                        selected = selectedDate == today,
                        onClick = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            onDateSelected(today)
                        },
                        label = { Text("Today") },
                    )
                }
                item {
                    FilterChip(
                        selected = selectedDate == yesterday,
                        onClick = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            onDateSelected(yesterday)
                        },
                        label = { Text("Yesterday") },
                    )
                }
                item {
                    FilterChip(
                        selected = selectedDate != today && selectedDate != yesterday,
                        onClick = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            showDatePicker = true
                        },
                        label = { Text("Choose Date") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.CalendarMonth,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                    )
                }
            }
        }

        // Optional Transaction Time row (never invents a time unless user selects one)
        if (showOptionalTime && onTimeSelected != null) {
            val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    onClick = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        showTimePicker = true
                    },
                    shape = RoundedCornerShape(WalletoraRadius.input),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, semantic.cardBorder),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = if (selectedTime != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = selectedTime?.let { "Time: ${it.format(timeFormatter)}" }
                                ?: "Transaction Time (optional)",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (selectedTime != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (selectedTime != null) {
                    IconButton(
                        onClick = { onTimeSelected(null) },
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear optional time",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        if (!supportingText.isNullOrBlank()) {
            Text(
                text = supportingText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showDatePicker) {
        WalletoraCalendarDatePickerDialog(
            initialDate = selectedDate,
            allowFutureDates = allowFutureDates,
            onDismiss = { showDatePicker = false },
            onConfirm = { picked ->
                onDateSelected(picked)
                showDatePicker = false
            },
        )
    }

    if (showTimePicker && onTimeSelected != null) {
        val nowTime = remember { LocalTime.now() }
        val startTime = selectedTime ?: nowTime
        @OptIn(ExperimentalMaterial3Api::class)
        val timeState = rememberTimePickerState(
            initialHour = startTime.hour,
            initialMinute = startTime.minute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Transaction Time (Optional)") },
            text = {
                @OptIn(ExperimentalMaterial3Api::class)
                TimePicker(state = timeState)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onTimeSelected(LocalTime.of(timeState.hour, timeState.minute))
                        showTimePicker = false
                    }
                ) { Text("Set Time") }
            },
            dismissButton = {
                Row {
                    if (selectedTime != null) {
                        TextButton(
                            onClick = {
                                onTimeSelected(null)
                                showTimePicker = false
                            }
                        ) { Text("Clear") }
                    }
                    TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
                }
            },
        )
    }
}

/**
 * Compact clickable date badge used on individual rows in Multiple Expenses so users can see
 * and override any row's effective date in a single tap without expanding hidden sections.
 */
@Composable
fun WalletoraCompactDateChip(
    selectedDate: LocalDate,
    isOverridden: Boolean,
    dateFormat: DateFormatOption,
    onDateSelected: (LocalDate) -> Unit,
    onResetToShared: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var showPicker by remember { mutableStateOf(false) }

    val label = remember(selectedDate, dateFormat, isOverridden) {
        val fmt = WalletoraDateHelper.formatLocalDate(selectedDate, dateFormat)
        if (isOverridden) "Date: $fmt" else fmt
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (isOverridden) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            border = if (isOverridden) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)) else null,
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .clickable {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    showPicker = true
                },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CalendarMonth,
                    contentDescription = "Change row date",
                    tint = if (isOverridden) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isOverridden) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isOverridden) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (isOverridden && onResetToShared != null) {
            IconButton(
                onClick = onResetToShared,
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Use shared batch date",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }

    if (showPicker) {
        WalletoraCalendarDatePickerDialog(
            initialDate = selectedDate,
            allowFutureDates = false,
            onDismiss = { showPicker = false },
            onConfirm = { picked ->
                onDateSelected(picked)
                showPicker = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletoraCalendarDatePickerDialog(
    initialDate: LocalDate,
    allowFutureDates: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
) {
    val today = remember { LocalDate.now() }
    val clampedInitial = if (!allowFutureDates && initialDate.isAfter(today)) today else initialDate
    val utcInitialMillis = clampedInitial.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
    val maxUtcMillis = remember(today) {
        today.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
    }

    val selectableDates = remember(allowFutureDates, maxUtcMillis, today) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                allowFutureDates || utcTimeMillis <= maxUtcMillis

            override fun isSelectableYear(year: Int): Boolean =
                allowFutureDates || year <= today.year
        }
    }

    val dateState = rememberDatePickerState(
        initialSelectedDateMillis = utcInitialMillis,
        selectableDates = selectableDates,
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val picked = dateState.selectedDateMillis?.let { utc ->
                        Instant.ofEpochMilli(utc).atZone(ZoneId.of("UTC")).toLocalDate()
                    } ?: clampedInitial
                    onConfirm(picked)
                }
            ) { Text("OK", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    ) {
        DatePicker(state = dateState)
    }
}
