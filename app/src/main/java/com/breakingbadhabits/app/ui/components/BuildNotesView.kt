package com.breakingbadhabits.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakingbadhabits.app.data.update.BuildNotesState
import com.breakingbadhabits.app.data.update.Loadable
import com.breakingbadhabits.core.NoteLine
import com.breakingbadhabits.core.NoteSpan

/**
 * A Lab build's notes. First a short summary (at most five one-line bullets, see core
 * [com.breakingbadhabits.core.BuildNotes.summary]); then a small "Full notes" toggle that opens
 * its PR's "What changed / Where to look / How it works" and the changes its branch has that the
 * real app doesn't. [color] is the text colour (black on the hazard banner, the theme's text in
 * the Lab list); [codeBackground] sits behind `code`.
 */
@Composable
fun BuildNotesView(
    state: BuildNotesState?,
    color: Color,
    codeBackground: Color,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dim = color.copy(alpha = .75f)
    var full by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        val notes = state?.notes ?: Loadable.Loading
        when (notes) {
            Loadable.Loading -> Waiting("Loading this build's notes from GitHub…", color)
            is Loadable.Failed -> Problem("Couldn't load the notes. ${notes.message}", color, onRetry)
            is Loadable.Ready ->
                if (notes.value.full.isEmpty()) Text("This PR has no notes yet.", color = dim, fontSize = 12.sp)
                else notes.value.summary.forEach { NoteRow(it, color, codeBackground) }
        }

        TextButton(onClick = { full = !full }, contentPadding = PaddingValues(horizontal = 0.dp)) {
            Text(if (full) "Hide full notes ▴" else "Full notes ▾", color = color, fontWeight = FontWeight.Bold,
                fontSize = 12.sp)
        }
        if (full) {
            if (notes is Loadable.Ready && notes.value.full.isNotEmpty()) {
                notes.value.full.forEach { NoteRow(it, color, codeBackground) }
            }

            Spacer(Modifier.height(6.dp))
            Text("How this build differs", color = color, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            when (val diff = state?.diff ?: Loadable.Loading) {
                Loadable.Loading -> Waiting("Comparing this build with the real app…", color)
                is Loadable.Failed -> Problem("Couldn't load the changes. ${diff.message}", color, onRetry)
                is Loadable.Ready -> {
                    val s = diff.value
                    Text(s.headline, color = color, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    s.titles.forEach { title ->
                        NoteRow(NoteLine.Bullet(0, listOf(NoteSpan(title))), color, codeBackground)
                    }
                    if (s.more > 0) Text("…and ${s.more} more.", color = dim, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun Waiting(text: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CircularProgressIndicator(Modifier.size(14.dp), color = color, strokeWidth = 2.dp)
        Text(text, color = color.copy(alpha = .75f), fontSize = 12.sp)
    }
}

@Composable
private fun Problem(text: String, color: Color, onRetry: () -> Unit) {
    Column {
        Text(text, color = color, fontSize = 12.sp, lineHeight = 15.sp)
        TextButton(onClick = onRetry, contentPadding = PaddingValues(horizontal = 0.dp)) {
            Text("Try again", color = color, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
    }
}

@Composable
private fun NoteRow(line: NoteLine, color: Color, codeBackground: Color) {
    val body = 13.sp
    val lh = 17.sp
    when (line) {
        is NoteLine.Heading -> Text(
            styled(line.spans, codeBackground),
            color = color, fontWeight = FontWeight.Bold,
            fontSize = if (line.level <= 2) 14.sp else 13.sp,
            modifier = Modifier.padding(top = 2.dp),
        )
        is NoteLine.Bullet -> Marked(if (line.depth == 0) "•" else "◦", line.depth, line.spans, color, codeBackground)
        is NoteLine.Numbered -> Marked("${line.number}.", line.depth, line.spans, color, codeBackground)
        is NoteLine.Text -> Text(
            styled(line.spans, codeBackground), color = color, fontSize = body, lineHeight = lh,
            modifier = Modifier.padding(start = indent(line.depth)),
        )
        is NoteLine.Code -> Text(
            line.text, color = color, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 15.sp,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(codeBackground).padding(6.dp),
        )
        NoteLine.Blank -> Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun Marked(marker: String, depth: Int, spans: List<NoteSpan>, color: Color, codeBackground: Color) {
    Row(Modifier.padding(start = indent(depth))) {
        Text(marker, color = color, fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.width(18.dp))
        Text(styled(spans, codeBackground), color = color, fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.weight(1f))
    }
}

private fun indent(depth: Int) = (14 * depth.coerceAtMost(4)).dp

private fun styled(spans: List<NoteSpan>, codeBackground: Color): AnnotatedString = buildAnnotatedString {
    spans.forEach { s ->
        withStyle(
            SpanStyle(
                fontWeight = if (s.bold) FontWeight.Bold else null,
                fontStyle = if (s.italic) FontStyle.Italic else null,
                fontFamily = if (s.code) FontFamily.Monospace else null,
                background = if (s.code) codeBackground else Color.Unspecified,
            ),
        ) { append(s.text) }
    }
}
