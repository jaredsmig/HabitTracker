package com.breakingbadhabits.app.ui.lift

import com.breakingbadhabits.app.util.GameClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.Lifting
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "Mon, Nov 30" for a workout's start, plus the year when it isn't this year. */
fun workoutDate(epochMillis: Long): String {
    val d = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    val pattern = if (d.year == GameClock.today().year) "EEE, MMM d" else "EEE, MMM d, yyyy"
    return d.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
}

/** "12,450 lb" */
fun volumeText(lb: Double): String = "%,d lb".format(lb.toLong())

/**
 * A ticking clock driven by timestamps: it reads the wall clock every second rather than
 * counting, so it is right again the moment the app comes back from the background.
 */
@Composable
fun rememberNow(periodMillis: Long = 1000): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(periodMillis) {
        while (true) {
            now = System.currentTimeMillis()
            delay(periodMillis - now % periodMillis)
        }
    }
    return now
}

/** Elapsed time since [startedAt], ticking. Kept in its own composable so only it redraws. */
@Composable
fun ElapsedText(startedAt: Long, style: TextStyle, color: Color = Bbh.Text, modifier: Modifier = Modifier) {
    val now = rememberNow()
    Text(Lifting.formatDuration(now - startedAt), modifier, style = style, color = color)
}

/**
 * A compact number box for a set row: big centred digits, the number keyboard, and a faint
 * [placeholder] (last time's value) when empty. Keeps its own text while you type, so "187."
 * isn't rewritten to "187" mid-entry, and takes the stored value again when it changes from
 * outside (a stepper).
 */
@Composable
fun NumberCell(
    value: String,
    placeholder: String,
    onValue: (String) -> Unit,
    decimal: Boolean,
    modifier: Modifier = Modifier,
    done: Boolean = false,
    onFocused: () -> Unit = {},
) {
    var text by remember { mutableStateOf(value) }
    LaunchedEffect(value) {
        // Only take the outside value when it means something different from what's typed.
        if (text.toDoubleOrNull() != value.toDoubleOrNull()) text = value
    }
    val shape = RoundedCornerShape(Radius.sm)
    BasicTextField(
        value = text,
        onValueChange = { v ->
            val clean = v.filter { it.isDigit() || (decimal && it == '.') }.take(if (decimal) 7 else 4)
            if (clean.count { it == '.' } <= 1) {
                text = clean
                onValue(clean)
            }
        },
        singleLine = true,
        textStyle = TextStyle(
            color = if (done) Bbh.Success else Bbh.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        ),
        cursorBrush = SolidColor(Bbh.Primary),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number,
            imeAction = if (decimal) ImeAction.Next else ImeAction.Done,
        ),
        keyboardActions = KeyboardActions.Default,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (done) Bbh.Success.copy(alpha = .10f) else Bbh.Surface3)
            .border(1.dp, Bbh.Outline, shape)
            .onFocusChanged { if (it.isFocused) onFocused() },
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = Space.xs), contentAlignment = Alignment.Center) {
                if (text.isEmpty()) {
                    Text(placeholder, color = Bbh.Muted.copy(alpha = .6f), fontSize = 18.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth())
                }
                inner()
            }
        },
    )
}

/** A big round-cornered step button: "−5", "+2.5", "+1". */
@Composable
fun StepButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(Radius.sm)
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(Bbh.Surface3)
            .border(1.dp, Bbh.Outline, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Bbh.Primary, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
}
