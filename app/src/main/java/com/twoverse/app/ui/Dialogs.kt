package com.twoverse.app.ui

import androidx.compose.foundation.border
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** Carries the chosen text size into a dialog's separate window. */
@Composable
private fun Sized(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDensity provides scaledDensity(), content = content)
}

/** Every pop-up in the app: themed surface, edge, shape, fonts and text size. */
@Composable
fun ThemedDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    val shape = shapeFor(Look.style, 28)
    // Read here, outside the new window, so the size is applied exactly once.
    val density = LocalDensity.current
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = { CompositionLocalProvider(LocalDensity provides density) { confirmButton() } },
        modifier = modifier.border(1.4.dp, GoldEdge, shape),
        dismissButton = dismissButton?.let { button -> { CompositionLocalProvider(LocalDensity provides density) { button() } } },
        title = title?.let { heading ->
            {
                CompositionLocalProvider(LocalDensity provides density) {
                    ProvideTextStyle(MaterialTheme.typography.headlineSmall.copy(color = Gold)) { heading() }
                }
            }
        },
        text = text?.let { body -> { CompositionLocalProvider(LocalDensity provides density) { body() } } },
        shape = shape,
        containerColor = CardColour,
        titleContentColor = Gold,
        textContentColor = Cream,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemedDatePicker(initial: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val start = runCatching { LocalDate.parse(initial) }.getOrDefault(LocalDate.now())
    val state = rememberDatePickerState(start.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) }
                onDismiss()
            }) { Text("Choose") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { Sized { DatePicker(state) } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemedTimePicker(initial: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val start = runCatching { LocalTime.parse(initial) }.getOrDefault(LocalTime.of(9, 0))
    val state = rememberTimePickerState(start.hour, start.minute, is24Hour = true)
    ThemedDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                onPick(LocalTime.of(state.hour, state.minute).toString())
                onDismiss()
            }) { Text("Choose") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        title = { Text("Choose a time") },
        text = { TimePicker(state) },
    )
}
