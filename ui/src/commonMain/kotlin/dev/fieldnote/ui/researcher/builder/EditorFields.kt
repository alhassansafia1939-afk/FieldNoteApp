package dev.fieldnote.ui.researcher.builder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.fieldnote.engine.expr.ExpressionChecker
import dev.fieldnote.engine.model.QuestionType
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.ui.components.StatusChip
import dev.fieldnote.ui.theme.FieldnoteTheme
import dev.fieldnote.ui.theme.Spacing

/** People-friendly names of question types. */
internal val QuestionType.displayName: String
    get() = when (this) {
        QuestionType.SingleChoice -> "Single choice"
        QuestionType.MultipleChoice -> "Multiple choice"
        QuestionType.Integer -> "Whole number"
        QuestionType.Decimal -> "Decimal number"
        QuestionType.ShortText -> "Short text"
        QuestionType.LongText -> "Long text"
        QuestionType.Date -> "Date"
        QuestionType.YesNo -> "Yes / no"
        QuestionType.Consent -> "Consent"
    }

/**
 * A text field for an expression, checked against the survey on every keystroke with the same
 * parser the phones use. Shows the first problem and where it is, or confirms it is valid.
 */
@Composable
internal fun ExpressionField(
    label: String,
    value: String,
    survey: Survey,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    allowSelf: Boolean = false,
    placeholder: String = "",
) {
    val issues = remember(value, survey) {
        if (value.isBlank()) emptyList() else ExpressionChecker.check(value, survey, allowSelf)
    }
    val error = issues.firstOrNull { it.isError }
    val warning = issues.firstOrNull { !it.isError }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        isError = error != null,
        singleLine = true,
        textStyle = TextStyle(fontFamily = FontFamily.Monospace),
        supportingText = {
            when {
                error != null -> Text("${error.message} (at character ${error.position + 1})")
                warning != null -> Text("Check: ${warning.message}", color = FieldnoteTheme.status.warning)
                value.isNotBlank() -> Text("Valid", color = MaterialTheme.colorScheme.primary)
                else -> Unit
            }
        },
        trailingIcon = when {
            value.isBlank() -> null
            error != null || warning != null -> {
                { Icon(Icons.Filled.Warning, contentDescription = "Has problems") }
            }
            else -> {
                {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = "Valid",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        modifier = modifier.fillMaxWidth(),
    )
}

/** A labelled single-line text field. */
@Composable
internal fun TextSetting(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    minLines: Int = 1
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = minLines == 1,
        minLines = minLines,
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * A numeric field that keeps what the user types (such as "-" or "1.") and reports a number,
 * or `null` when empty.
 */
@Composable
internal fun NumberSetting(
    label: String,
    value: Double?,
    key: Any,
    onValueChange: (Double?) -> Unit,
    modifier: Modifier = Modifier
) {
    var text by remember(key) {
        mutableStateOf(value?.let(dev.fieldnote.engine.session.AnswerFormatter::formatNumber).orEmpty())
    }
    val invalid = text.isNotBlank() && text.toDoubleOrNull() == null
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            if (it.isBlank()) onValueChange(null) else it.toDoubleOrNull()?.let(onValueChange)
        },
        label = { Text(label) },
        isError = invalid,
        supportingText = if (invalid) ({ Text("Enter a number") }) else null,
        singleLine = true,
        modifier = modifier,
    )
}

/** A button that opens a menu of [options]. */
@Composable
internal fun <T> Picker(
    label: String,
    selected: T,
    options: List<T>,
    describe: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }) {
            Text("$label: ${describe(selected)}")
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(describe(option)) }, onClick = {
                    open = false
                    onSelect(option)
                })
            }
        }
    }
}

/** The label on AI-generated items, shown until the researcher edits or accepts them. */
@Composable
internal fun AiBadge(modifier: Modifier = Modifier) {
    StatusChip(
        "AI draft",
        Icons.Filled.Star,
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.onTertiary,
        modifier,
    )
}

/** A row with a label on the left and content on the right. */
@Composable
internal fun LabeledRow(label: String, content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.size(width = 180.dp, height = 24.dp)
        )
        content()
    }
}
