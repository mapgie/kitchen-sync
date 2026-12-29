package com.mapgie.kitchensync.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.engine.clockTime
import com.mapgie.kitchensync.engine.minuteOfDay
import com.mapgie.kitchensync.ui.planner.dayText
import com.mapgie.kitchensync.ui.theme.Dimens
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** When a meal is: its day and serving time. [from] is the earliest day that can be picked, or null for any. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayAndTime(day: LocalDate?, serve: String, onDay: (LocalDate?) -> Unit, onServe: (String) -> Unit, from: LocalDate? = null) {
    var choosingDay by rememberSaveable { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.cardGap), verticalArrangement = Arrangement.spacedBy(Dimens.related)) {
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.line)) {
            SoftText("Day")
            OutlinedButton({ choosingDay = true }, Modifier.heightIn(min = 44.dp), shape = MaterialTheme.shapes.extraSmall, contentPadding = PaddingValues(horizontal = Dimens.cardGap)) {
                Text(dayText(day, LocalDate.now()), style = MaterialTheme.typography.bodyLarge)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.line)) {
            SoftText("Serve at")
            TimeDropdowns(minuteOfDay(serve), { onServe(clockTime(it, 0)) }, small = true)
        }
    }
    if (choosingDay) DayPicker(day, from, onDay) { choosingDay = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayPicker(day: LocalDate?, from: LocalDate?, onDay: (LocalDate?) -> Unit, onClose: () -> Unit) {
    // The date picker works in UTC days, whatever the phone's time zone
    fun LocalDate.millis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val allowed = remember(from) {
        if (from == null) {
            DatePickerDefaults.AllDates
        } else {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= from.millis()
                override fun isSelectableYear(year: Int) = year >= from.year
            }
        }
    }
    val state = rememberDatePickerState(day?.millis(), selectableDates = allowed)
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(onClick = {
                onDay(state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() })
                onClose()
            }) { Text("Choose") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    ) { DatePicker(state) }
}
