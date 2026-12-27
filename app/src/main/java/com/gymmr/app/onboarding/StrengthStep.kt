package com.gymmr.app.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.BigLift
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Lift
import com.gymmr.app.athlete.Number
import com.gymmr.app.athlete.Profile
import com.gymmr.app.athlete.Sex
import com.gymmr.app.home.kilos
import com.gymmr.app.ui.ButtonShape
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.FitText
import com.gymmr.app.ui.Ruler
import com.gymmr.app.ui.Track
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.pressable
import kotlin.math.roundToInt

private val Kilos = Number(0.0..400.0, 2.5, say = ::kilos)
private val Reps = listOf(1, 2, 3, 5, 6, 8, 10, 12, 15, 20)

/** What a man with a couple of years of training moves for some eight reps, as a share of his own weight. */
private val BigLift.share get() = when (this) {
    BigLift.BenchPress -> 0.8
    BigLift.Squat -> 1.0
    BigLift.Deadlift -> 1.2
    BigLift.ShoulderPress -> 0.45
    BigLift.Row -> 0.65
    BigLift.LegPress -> 2.0
}

/** Only where the ruler starts, so that nobody has to drag it all the way from zero. */
private fun Profile.likely(lift: BigLift): Lift {
    val strength = (if (get(Fields.SexField) == Sex.Female) 0.6 else 1.0) * (if ((get(Fields.Experience) ?: 0.0) < 12) 0.65 else 1.0)
    return Lift(lift, Kilos.snap((get(Fields.Weight) ?: 70.0) * lift.share * strength), 8)
}

/** The most somebody could lift once, worked out from more reps (Epley). */
internal fun Lift.once() = if (reps == 1) kg else kg * (1 + reps / 30.0)

/** Loads of today. They tell where to start, and later how each muscle ranks. */
@Composable
internal fun StrengthStep(store: AthleteStore, onBack: (() -> Unit)?, onNext: () -> Unit) {
    var lifts by remember { mutableStateOf(store.profile[Fields.CurrentLifts].orEmpty()) }
    var open by remember { mutableStateOf(lifts.firstOrNull()?.exercise) }
    val accent = Stage.Strength.scene.accent
    val current = lifts.find { it.exercise == open }
    fun change(lift: Lift) {
        lifts = lifts.map { if (it.exercise == lift.exercise) lift else it }
    }
    Step(
        Stage.Strength, store.profile, "Cargas atuais",
        if (current == null) "Selecione um exercício e ajuste a carga." else "Carga máxima estimada de ${kilos(current.once().roundToInt().toDouble())}.", onBack,
        ready = true,
        onNext = {
            store.profile = if (lifts.isEmpty()) store.profile.without(Fields.CurrentLifts).skip(Fields.CurrentLifts) else store.profile.with(Fields.CurrentLifts, lifts)
            onNext()
        },
        nextText = if (lifts.isEmpty()) "Não sei minhas cargas" else "Continuar",
    ) {
        Column {
            BigLift.entries.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
                    row.forEach { exercise ->
                        val lift = lifts.find { it.exercise == exercise }
                        LiftCell(exercise, lift, exercise == open, accent, Modifier.weight(1f)) {
                            if (lift != null && exercise == open) {
                                lifts = lifts - lift
                                open = lifts.lastOrNull()?.exercise
                            } else {
                                if (lift == null) lifts = lifts + store.profile.likely(exercise)
                                open = exercise
                            }
                        }
                    }
                }
            }
            if (current != null) {
                Spacer(Modifier.height(16.dp))
                key(current.exercise) {
                    Ruler(current.exercise.label, Kilos, current.kg, accent, { change(current.copy(kg = it)) }, compact = true)
                    Spacer(Modifier.height(10.dp))
                    Track("Repetições", (Reps + current.reps).distinct().sorted(), current.reps, { "$it" }, accent, { change(current.copy(reps = it)) })
                }
            }
        }
    }
}

/** One exercise, with its load once there is one. Tapping the open one again takes it off. */
@Composable
private fun LiftCell(exercise: BigLift, lift: Lift?, open: Boolean, accent: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .pressable(shape = ButtonShape, role = Role.Checkbox, label = if (open) "Tirar" else null, onClick = onClick)
            .semantics(mergeDescendants = true) { selected = lift != null }
            .background(if (open) accent else Colors.Card)
            .border(1.dp, if (lift != null) accent else Colors.Border, ButtonShape)
            .defaultMinSize(minHeight = 58.dp)
            .padding(horizontal = 4.dp, vertical = 7.dp),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        FitText(exercise.short, Type.Small.copy(color = if (open) Colors.Black else Colors.White))
        if (lift != null) FitText(kilos(lift.kg), Type.Strong.copy(color = if (open) Colors.Black else accent))
    }
}

private val BigLift.short get() = when (this) {
    BigLift.BenchPress -> "Supino"
    BigLift.Squat -> "Agachamento"
    BigLift.Deadlift -> "Terra"
    BigLift.ShoulderPress -> "Militar"
    BigLift.Row -> "Remada"
    BigLift.LegPress -> "Leg press"
}
