package com.twoverse.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun Page(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

@Composable
fun Title(text: String, subtitle: String? = null) = Heading(text, subtitle)


@Composable
fun Panel(title: String? = null, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().royalGlass()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (title != null) Text(title, style = MaterialTheme.typography.titleLarge, color = Gold)
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Cream) { content() }
    }
}


@Composable
fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = Soft)


@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    keyboard: KeyboardType = KeyboardType.Text,
    lines: Int = 1,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = lines == 1,
        minLines = lines,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        visualTransformation = if (keyboard == KeyboardType.Password) PasswordVisualTransformation() else VisualTransformation.None,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** A row of single-choice royal pills that scrolls sideways. */
@Composable
fun Chips(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (value, label) ->
            if (value == selected) RoyalButton(onClick = { onSelect(value) }) { Text(label, maxLines = 1) }
            else RoyalOutlined(onClick = { onSelect(value) }) { Text(label, maxLines = 1) }
        }
    }
}


enum class Type { TEXT, LONG_TEXT, MONEY, DATE, TIME, CHOICE, SWITCH }

data class FormField(
    val key: String,
    val label: String,
    val type: Type = Type.TEXT,
    val initial: String = "",
    val options: List<Pair<String, String>> = emptyList(),
)

/** One short form for every kind of record. [onSave] returns a problem to show, or null. */
@Composable
fun FormDialog(
    title: String,
    fields: List<FormField>,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
    extra: @Composable ColumnScope.() -> Unit = {},
    onSave: (Map<String, String>) -> String?,
) {
    val values = remember(title) { fields.map { it.key to it.initial }.toMutableStateMap() }
    var problem by remember { mutableStateOf<String?>(null) }
    var confirming by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf("") }
    ThemedDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                fields.forEach { field ->
                    val value = values[field.key].orEmpty()
                    val set = { new: String -> values[field.key] = new }
                    when (field.type) {
                        Type.TEXT -> Field(value, set, field.label)
                        Type.LONG_TEXT -> Field(value, set, field.label, lines = 3)
                        Type.MONEY -> Field(value, set, field.label, KeyboardType.Decimal)
                        Type.CHOICE -> {
                            Hint(field.label)
                            Chips(field.options, value, set)
                        }
                        Type.SWITCH -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(field.label, Modifier.weight(1f))
                            Switch(value == "true", { set(it.toString()) })
                        }
                        Type.DATE, Type.TIME -> Row(verticalAlignment = Alignment.CenterVertically) {
                            RoyalOutlined(
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    picking = field.key
                                },
                            ) { Text("${field.label}: ${value.ifEmpty { "not set" }}") }
                            if (value.isNotEmpty()) TextButton(onClick = { set("") }) { Text("Clear") }
                        }
                    }
                }
                extra()
                problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (onDelete != null) {
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = { confirming = true }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                problem = onSave(values.toMap())
                if (problem == null) onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    fields.firstOrNull { it.key == picking }?.let { field ->
        val close = { picking = "" }
        val chosen = { value: String -> values[field.key] = value }
        if (field.type == Type.DATE) ThemedDatePicker(values[field.key].orEmpty(), close, chosen)
        else ThemedTimePicker(values[field.key].orEmpty(), close, chosen)
    }
    if (confirming && onDelete != null) {
        Confirm("Delete this for both of you?", "Delete", { confirming = false }) {
            onDelete()
            onDismiss()
        }
    }
}

@Composable
fun Confirm(question: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    ThemedDialog(
        onDismissRequest = onDismiss,
        text = { Text(question) },
        confirmButton = { TextButton(onClick = { onDismiss(); onConfirm() }) { Text(action) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private val timeFormat = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
private val dayFormat = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")

fun formatTime(value: String): String = runCatching {
    OffsetDateTime.parse(value).atZoneSameInstant(ZoneId.systemDefault()).format(timeFormat)
}.getOrDefault(value)

fun formatDay(day: LocalDate): String = when (day) {
    LocalDate.now() -> "Today"
    LocalDate.now().plusDays(1) -> "Tomorrow"
    LocalDate.now().minusDays(1) -> "Yesterday"
    else -> day.format(dayFormat)
}

fun formatDay(value: String): String = runCatching { formatDay(LocalDate.parse(value)) }.getOrDefault(value)
