package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.ne
import com.example.guard.Part
import com.example.guard.Score

private fun colour(percent: Int?) = when { percent == null -> Emerald; percent >= 80 -> Emerald; percent >= 50 -> Amber; else -> Crimson }

@Composable
internal fun Ring(name: String, percent: Int?, under: String, modifier: Modifier, onClick: () -> Unit) {
    val says = if (percent == null) t("$name, not known yet. $under", "$name, अझै थाहा छैन। $under") else t("$name $percent percent. $under", "$name ${percent.ne} प्रतिशत। $under")
    Column(
        modifier.clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button, onClickLabel = t("See why", "किन हेर्नुहोस्"), onClick = onClick).semantics(mergeDescendants = true) { contentDescription = says }.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.widthIn(max = 122.dp).fillMaxWidth(.92f).aspectRatio(1f), contentAlignment = Alignment.Center) {
            val track = LocalTone.current.well
            val sweep = drawn(percent, Motion.COUNT, 160)
            Canvas(Modifier.fillMaxSize()) {
                val wide = 11.dp.toPx()
                val at = Offset(wide / 2, wide / 2)
                val box = Size(size.width - wide, size.height - wide)
                drawArc(track, 0f, 360f, false, at, box, style = Stroke(wide))
                if (percent != null && percent > 0) drawArc(colour(percent), -90f, 3.6f * percent * sweep(), false, at, box, style = Stroke(wide, cap = if (percent < 100) StrokeCap.Round else StrokeCap.Butt))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(name, style = Type.tab, color = LocalTone.current.quiet)
                // Three digits, or large letters, have to stay inside the ring.
                androidx.compose.foundation.text.BasicText(
                    percent?.let { t("$it%", "${it.ne}%") } ?: "–", Modifier.padding(horizontal = 15.dp), Type.title.copy(color = LocalTone.current.text, textAlign = TextAlign.Center), maxLines = 1, softWrap = false,
                    autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(androidx.compose.ui.unit.TextUnit(12f, androidx.compose.ui.unit.TextUnitType.Sp), Type.title.fontSize),
                )
            }
        }
        Text(under, style = Type.strong, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun Breakdown(name: String, score: Score, how: String, onFix: (Part) -> Unit) {
    val lang = LocalLang.current
    Panel(RaisedTone, padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f).semantics { heading() }, style = Type.title)
            Text(score.percent?.let { t("$it%", "${it.ne}%") } ?: "–", style = Type.title)
        }
        Gap(12.dp)
        val track = LocalTone.current.well
        Canvas(Modifier.fillMaxWidth().height(10.dp)) {
            drawLine(track, Offset(size.height / 2, size.height / 2), Offset(size.width - size.height / 2, size.height / 2), size.height, StrokeCap.Round)
            score.percent?.takeIf { it > 0 }?.let { drawLine(colour(it), Offset(size.height / 2, size.height / 2), Offset(maxOf(size.height / 2, size.width * it / 100 - size.height / 2), size.height / 2), size.height, StrokeCap.Round) }
        }
        Gap(10.dp)
        score.parts.forEach { part ->
            // One short line each; a tap tells why.
            var told by androidx.compose.runtime.saveable.rememberSaveable(part.title.en) { androidx.compose.runtime.mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { told = !told }.heightIn(min = 52.dp).padding(vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(when (part.on) { true -> Emerald; false -> Crimson; null -> LocalTone.current.well }), contentAlignment = Alignment.Center) {
                    when (part.on) { true -> GlyphIcon(Glyph.TICK, 19.dp, Color.White); false -> GlyphIcon(Glyph.CLOSE, 19.dp, Color.White); null -> Text("?", style = Type.strong) }
                }
                Column(Modifier.weight(1f)) {
                    Text(part.title[lang], style = Type.strong)
                    if (told) Text(part.detail[lang], style = Type.small, color = LocalTone.current.quiet)
                }
                if (part.on != true && (part.page != null || part.fix != null)) Text(
                    if (part.on == false) t("Fix", "मिलाउने") else t("Open", "खोल्ने"),
                    Modifier.clip(CircleShape).background(if (part.on == false) LocalTone.current.button else LocalTone.current.well).clickable(role = Role.Button) { onFix(part) }.padding(horizontal = 18.dp, vertical = 13.dp), style = Type.strong, color = if (part.on == false) LocalTone.current.onButton else LocalTone.current.text,
                ) else if (part.weight > 0 && part.on != null) Text(t("+${part.weight}", "+${part.weight.ne}"), style = Type.strong, color = if (part.on == true) LocalTone.current.text else LocalTone.current.quiet)
            }
        }
        Gap(8.dp)
        Details { Fine(how) }
    }
}
