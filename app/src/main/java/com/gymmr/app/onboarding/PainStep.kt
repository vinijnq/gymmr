package com.gymmr.app.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gymmr.app.athlete.Ache
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Clearance
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.placeAndDetail
import com.gymmr.app.body.BodyMap
import com.gymmr.app.body.BodyPart
import com.gymmr.app.body.Side
import com.gymmr.app.coach.Alarm
import com.gymmr.app.coach.CareCard
import com.gymmr.app.ui.Chip
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.pressable

/** What hurts by name, "Ombro direito", and how it goes on. */
private typealias Pains = Map<String, String>

private fun read(injuries: List<String>): Pains = injuries.associate(::placeAndDetail)

@Composable
internal fun PainStep(store: AthleteStore, onBack: (() -> Unit)?, onNext: () -> Unit) {
    // Whatever was written about a place before is kept, unless this screen says something else about it.
    var pains by remember { mutableStateOf(read(store.profile[Fields.Injuries].orEmpty())) }
    var open by remember { mutableStateOf(pains.keys.lastOrNull()) }
    var urgent by remember { mutableStateOf(store.profile[Fields.Clear] == Clearance.NeedsDoctor) }
    val accent = Stage.Pain.scene.accent

    fun tap(part: BodyPart, side: Side?) {
        val name = part.name(side)
        if (name in pains) {
            pains = pains - name
            open = pains.keys.lastOrNull()
        } else {
            pains = pains + (name to Ache.Training.words)
            open = name
            // A muscle or the heart, this is not the place to tell them apart.
            if (part == BodyPart.Chest) urgent = true
        }
    }

    Step(
        Stage.Pain, store.profile, "Onde dói?", "Toque no músculo ou na articulação.", onBack,
        ready = true,
        onNext = {
            var profile = store.profile.with(Fields.Injuries, pains.map { (place, how) -> if (how.isEmpty()) place else "$place, $how" })
            if (urgent) {
                profile = profile.with(Fields.Clear, Clearance.NeedsDoctor)
            } else if (profile[Fields.Clear] == Clearance.NeedsDoctor) {
                profile = profile.without(Fields.Clear)
            }
            store.profile = profile
            onNext()
        },
        nextText = if (pains.isEmpty() && !urgent) "Nada dói" else "Continuar",
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            BodyMap(
                sex = store.profile[Fields.SexField],
                tall = figureHeight(rest = if (urgent) 520.dp else 420.dp),
                paint = { part, side -> pains[part.name(side)]?.let { how -> achePaint(how, accent) } },
                joints = true,
                bySide = true,
                name = { part, side -> part.one?.let { part.name(side) } },
                captions = false,
                onTap = ::tap,
            )
            Spacer(Modifier.height(6.dp))
            Box(Modifier.defaultMinSize(minHeight = 82.dp), Alignment.Center) {
                val place = open
                if (place == null) {
                    Text("Se nada dói, só segue.", style = Type.Muted)
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        // How much it hurts is about the lit one. The others are a tap away.
                        FlowRow(horizontalArrangement = Arrangement.Center) {
                            pains.keys.forEach { name ->
                                Text(
                                    name,
                                    Modifier.pressable(shape = CircleShape, role = Role.RadioButton) { open = name }.semantics { selected = name == place }.padding(10.dp, 4.dp),
                                    Type.Strong.copy(color = if (name == place) accent else Colors.Gray),
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        OneOf(Ache.entries, { it.label }, Ache.entries.find { it.words == pains[place] }, accent) { pains = pains + (place to it.words) }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Chip("Dor no peito, tontura ou desmaio", { urgent = !urgent }, selected = urgent)
            if (urgent) {
                Spacer(Modifier.height(8.dp))
                CareCard(Alarm.ADVICE)
            }
        }
    }
}

/** Pale when it is mild, and the color of the sunset when it never stops. */
private fun achePaint(how: String, accent: Color) = when (how) {
    Ache.Light.words -> lerp(accent, Color.White, 0.55f)
    Ache.Always.words -> Scene.Sunset.accent
    else -> accent
}
