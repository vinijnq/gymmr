package com.gymmr.app.onboarding

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Deadline
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Number
import com.gymmr.app.athlete.months
import com.gymmr.app.home.kilos
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Ruler
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import kotlin.math.abs

/** Where the weight should go, and an honest guess of when it gets there. */
@Composable
internal fun TargetStep(store: AthleteStore, onBack: (() -> Unit)?, onNext: () -> Unit) {
    val aim = remember { Aim.of(store.profile) } ?: return
    val whole = Fields.TargetWeight.kind as Number
    val kind = remember { Number(aim.range, whole.step, start = aim.start, say = whole::say) }
    val deadline = Fields.TargetDate.kind as Deadline
    var target by remember { mutableDoubleStateOf((store.profile[Fields.TargetWeight] ?: aim.start).coerceIn(aim.range)) }
    val months = aim.months(target)
    val accent = Stage.Target.scene.accent
    val change by animateFloatAsState(((target - aim.from) / (aim.range.endInclusive - aim.range.start)).toFloat(), tween(300), label = "change")
    Step(
        Stage.Target, store.profile, "Onde tu quer chegar?",
        "Num ritmo saudável, uns ${months(months)}.", onBack,
        ready = true,
        onNext = {
            // The person picked the weight. The month is only our arithmetic, so it goes down as a guess.
            val aimed = store.profile.with(Fields.TargetWeight, target).without(Fields.TargetDate)
            store.profile = aimed.learn(Fields.TargetDate, deadline.write(deadline.inMonths(months)), sure = false) ?: aimed
            onNext()
        },
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.fillMaxWidth().height(100.dp)) {
                val margin = 14.dp.toPx()
                val low = size.height - margin * 2
                // Up for gaining and down for losing, as steep as the change is big.
                val drop = (low - margin) * (0.25f + 0.75f * abs(change))
                val from = Offset(margin, if (aim.losing) margin else low)
                val to = Offset(size.width - margin, if (aim.losing) margin + drop else low - drop)
                val line = Path().apply {
                    moveTo(from.x, from.y)
                    cubicTo(size.width * 0.38f, from.y + (to.y - from.y) * 0.75f, size.width * 0.62f, to.y, to.x, to.y)
                }
                val under = Path().apply {
                    addPath(line)
                    lineTo(to.x, size.height)
                    lineTo(from.x, size.height)
                    close()
                }
                drawPath(under, Brush.verticalGradient(listOf(accent.copy(alpha = 0.28f), Color.Transparent)))
                drawPath(line, accent, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
                drawCircle(Colors.White, 6.dp.toPx(), from)
                drawCircle(accent.copy(alpha = 0.30f), 14.dp.toPx(), to)
                drawCircle(accent, 8.dp.toPx(), to)
            }
            FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text("Hoje, ${kilos(aim.from)}", style = Type.Small)
                Text("${kilos(target)}, ${deadline.say(deadline.inMonths(months)).replaceFirstChar(Char::lowercase)}", style = Type.Small.copy(color = accent))
            }
            Spacer(Modifier.height(16.dp))
            Ruler("Peso que quer", kind, target, accent, { target = it })
            TextButton("Não tenho um peso em mente", {
                store.profile = store.profile.without(Fields.TargetWeight).without(Fields.TargetDate).skip(Fields.TargetWeight)
                onNext()
            })
        }
    }
}
