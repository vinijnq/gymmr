package com.gymmr.app.training

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.gymmr.app.food.named
import com.gymmr.app.home.formatted
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.Card
import com.gymmr.app.ui.Chip
import com.gymmr.app.ui.Divider
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.LocalGround
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.SceneScreen
import com.gymmr.app.ui.Sheet
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.TextInput
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.pressable
import com.gymmr.app.ui.veil
import java.time.LocalDate
import kotlinx.serialization.json.Json

private const val NOTHING = -1
private const val ADDING = -2
private const val LEAVING = -3

/** Puts a workout that is over right. Nothing changes until it is saved. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditScreen(log: Log, scene: Scene, book: Book, catalog: Catalog, today: LocalDate, onSave: (Log) -> Unit, onBack: () -> Unit) {
    // As text, to be there still after the phone was turned or the app was put away.
    var kept by rememberSaveable(log.id) { mutableStateOf(Json.encodeToString(Log.serializer(), log)) }
    val draft = Json.decodeFromString(Log.serializer(), kept)
    fun change(to: Log) { kept = Json.encodeToString(Log.serializer(), to) }
    var sheet by rememberSaveable { mutableIntStateOf(NOTHING) }
    val leave = { if (draft == log) onBack() else sheet = LEAVING }
    BackHandler(onBack = leave)
    CompositionLocalProvider(LocalGround provides Color(scene.front)) {
        Box {
            SceneScreen(
                scene, Actor.Dog, sun = 1f, title = "Editar treino", subtitle = log.title, id = "edit",
                bar = { IconButton(Icons.Back, "Voltar", leave, color = veil()) },
                footer = { Button("Salvar alterações", { onSave(draft.corrected(log)) }, Modifier.fillMaxWidth(), enabled = draft != log && draft.doneSets > 0) },
            ) {
                val days = draft.days(today)
                if (days.size > 1) {
                    Text("Dia", style = Type.Small)
                    FlowRow(Modifier.padding(top = 8.dp, bottom = 18.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                        days.forEach { Chip(it.named(today), { change(draft.copy(day = it.toString())) }, selected = it == draft.date, accent = scene.accent) }
                    }
                }
                Card {
                    Row(Modifier.fillMaxWidth().height(54.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${draft.minutes} minutos", Modifier.weight(1f), Type.Strong)
                        Hold(Icons.Minus, "Menos minutos", { change(draft.copy(minutes = (draft.minutes - 1).coerceAtLeast(0))) }, Modifier.width(60.dp))
                        Hold(Icons.Plus, "Mais minutos", { change(draft.copy(minutes = (draft.minutes + 1).coerceAtMost(MOST_MINUTES))) }, Modifier.width(60.dp))
                    }
                }
                Spacer(Modifier.height(14.dp))
                Card {
                    draft.entries.forEachIndexed { index, entry ->
                        val exercise = catalog[entry.id] ?: return@forEachIndexed
                        if (index > 0) Divider()
                        Row(Modifier.fillMaxWidth().pressable(label = "Corrigir séries") { sheet = index }.padding(14.dp, 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                            Thumb(exercise, 54.dp)
                            Column(Modifier.weight(1f)) {
                                Text(exercise.name, style = Type.Strong)
                                Text(if (entry.sets.isEmpty()) "Não feito" else entry.sets.joinToString("   ", transform = exercise::brief), style = Type.Small)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Button("Adicionar exercício", { sheet = ADDING }, Modifier.fillMaxWidth(), outlined = true)
            }
            when (sheet) {
                NOTHING -> Unit
                LEAVING -> Sheet("Sair sem salvar?", { sheet = NOTHING }) {
                    Button("Continuar editando", { sheet = NOTHING }, Modifier.fillMaxWidth())
                    TextButton("Descartar alterações", onBack, Modifier.align(Alignment.CenterHorizontally))
                }
                ADDING -> Sheet("Adicionar exercício", { sheet = NOTHING }) {
                    Picking(catalog) { change(draft.withExercise(it.id, book.last(it.id)?.last() ?: DoneSet(0.0, 10, Feel.Good))); sheet = draft.entries.size }
                }
                else -> draft.entries.getOrNull(sheet)?.let { entry -> catalog[entry.id]?.let { exercise ->
                    Sheet(exercise.name, { sheet = NOTHING }) { Sets(draft, sheet, entry, exercise, scene.accent, ::change) { sheet = NOTHING } }
                } }
            }
        }
    }
}

@Composable
private fun Picking(catalog: Catalog, onPick: (Exercise) -> Unit) {
    var words by rememberSaveable { mutableStateOf("") }
    TextInput(words, { words = it }, "Nome do exercício", Modifier.fillMaxWidth())
    Spacer(Modifier.height(10.dp))
    catalog.exercises.filter { one -> words.trim().split(' ').all { one.name.contains(it, ignoreCase = true) } }.take(30).forEach { one ->
        Column(Modifier.fillMaxWidth().pressable { onPick(one) }.padding(vertical = 10.dp)) {
            Text(one.name, style = Type.Strong)
            Text(one.main.joinToString { it.label }, style = Type.Small)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.Sets(draft: Log, at: Int, entry: Entry, exercise: Exercise, accent: Color, onChange: (Log) -> Unit, onDone: () -> Unit) {
    var picked by rememberSaveable(at) { mutableIntStateOf(0) }
    val index = picked.coerceAtMost(entry.sets.lastIndex)
    val set = entry.sets.getOrNull(index)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        entry.sets.forEachIndexed { i, one -> Chip(exercise.brief(one), { picked = i }, selected = i == index, accent = accent) }
        if (entry.sets.size < MOST_SETS) IconButton(Icons.Plus, "Adicionar série", { onChange(draft.withAnother(at)); picked = entry.sets.size })
    }
    Spacer(Modifier.height(16.dp))
    if (set != null) {
        fun put(to: DoneSet) = onChange(draft.withSet(at, index, to))
        val few = if (exercise.timed) 5 else 1
        val unit = if (exercise.cardio) "minutos" else if (exercise.timed) "segundos" else "repetições"
        Row(Modifier.fillMaxWidth().height(PanelHeight), Arrangement.spacedBy(12.dp)) {
            if (exercise.load != Load.Body) Dial(
                set.kg.formatted(), "kg ${exercise.load.each}", "carga",
                { put(set.copy(kg = set.kg - exercise.load.step)) }, { put(set.copy(kg = set.kg + exercise.load.step)) }, Modifier.weight(1f), accent,
            )
            Dial(set.reps.toString(), unit, unit, { put(set.copy(reps = set.reps - few)) }, { put(set.copy(reps = set.reps + few)) }, Modifier.weight(1f), accent)
        }
        if (!exercise.cardio) Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
            Feel.entries.forEach { Chip(it.label, { put(set.copy(feel = it)) }, Modifier.weight(1f), selected = it == set.feel, accent = accent, fit = true) }
        }
        if (entry.sets.drop(index + 1).any { it != set }) TextButton("Repetir nas próximas séries", { onChange(draft.withTheRestLike(at, index)) }, Modifier.align(Alignment.CenterHorizontally))
        TextButton("Excluir série", { onChange(draft.withoutSet(at, index)) }, Modifier.align(Alignment.CenterHorizontally))
    }
    Button("Pronto", onDone, Modifier.fillMaxWidth())
}
