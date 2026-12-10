package com.prostatetracker.app.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.prostatetracker.app.R
import com.prostatetracker.core.designsystem.components.PtTextActionButton
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private const val MIN_BIRTH_YEAR = 1900

/**
 * Campo de data de nascimento com máscara numérica (`DD/MM/AAAA` ou `MM/DD/AAAA`)
 * e botão de calendário à direita abrindo o `DatePickerDialog` do Material 3 em UTC
 * (evitando deslocamento de `-1 dia` em fusos negativos).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BirthDateOutlinedField(
    digitsValue: String,
    onDigitsChange: (String) -> Unit,
    monthFirst: Boolean,
    label: String,
    placeholder: String,
    isError: Boolean,
    supportingText: String?,
    modifier: Modifier = Modifier,
) {
    val dateMask = remember { DateMaskVisualTransformation() }
    var showPicker by remember { mutableStateOf(false) }

    OutlinedTextField(
        value = digitsValue,
        onValueChange = { onDigitsChange(filterDateDigits(it)) },
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        isError = isError,
        visualTransformation = dateMask,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        supportingText = supportingText?.let { message ->
            { Text(message) }
        },
        trailingIcon = {
            IconButton(onClick = { showPicker = true }) {
                Icon(
                    imageVector = Icons.Outlined.CalendarMonth,
                    contentDescription = stringResource(R.string.app_action_pick_date),
                )
            }
        },
    )

    if (showPicker) {
        val today = remember { LocalDate.now() }
        val todayUtcMillis = remember(today) {
            today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }
        val initialSelectedDateMillis = remember(digitsValue, monthFirst, today) {
            parseMaskedDate(digitsValue, monthFirst)
                ?.takeIf { !it.isAfter(today) && it.year >= MIN_BIRTH_YEAR }
                ?.atStartOfDay(ZoneOffset.UTC)
                ?.toInstant()
                ?.toEpochMilli()
        }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialSelectedDateMillis,
            yearRange = MIN_BIRTH_YEAR..today.year,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    if (utcTimeMillis > todayUtcMillis) return false
                    val year = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).year
                    return year >= MIN_BIRTH_YEAR
                }

                override fun isSelectableYear(year: Int): Boolean {
                    return year in MIN_BIRTH_YEAR..today.year
                }
            },
        )

        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                PtTextActionButton(
                    text = stringResource(R.string.app_action_ok),
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val pickedDate = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            onDigitsChange(formatLocalDateToDigits(pickedDate, monthFirst))
                        }
                        showPicker = false
                    },
                )
            },
            dismissButton = {
                PtTextActionButton(
                    text = stringResource(R.string.app_action_cancel),
                    onClick = { showPicker = false },
                )
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
