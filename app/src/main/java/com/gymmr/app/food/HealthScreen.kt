package com.gymmr.app.food

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Choice
import com.gymmr.app.athlete.Choices
import com.gymmr.app.athlete.Condition
import com.gymmr.app.athlete.Field
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Medicine
import com.gymmr.app.athlete.Option
import com.gymmr.app.athlete.Profile
import com.gymmr.app.athlete.Sex
import com.gymmr.app.onboarding.Chips
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.SceneScreen
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextInput
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.veil

/**
 * What has to be known before anybody gets a diet. Each question is a tap, and what does not apply is not asked.
 *
 * @param onDone once it is all kept, with whether the numbers can go on.
 */
@Composable
fun HealthScreen(store: AthleteStore, onBack: () -> Unit, onDone: () -> Unit) {
    BackHandler(onBack = onBack)
    val asksPregnancy = store.profile[Fields.SexField] != Sex.Male
    // Changed here first, so that leaving halfway leaves the profile as it was.
    var draft by remember { mutableStateOf(store.profile) }
    var note by rememberSaveable { mutableStateOf(store.profile[Fields.HealthNote].orEmpty()) }
    val cares = draft.needsCare || note.isNotBlank() || store.pantry.noted.other.isNotEmpty()
    val ready = draft.healthTold && (!cares || draft.has(Fields.DietCleared))
    val scene = Scene.Valley
    SceneScreen(
        scene, Actor.Dog, sun = 0.3f, title = "Antes da dieta",
        subtitle = "Isso muda o que é seguro pra ti. Fica no teu perfil e dá pra corrigir quando quiser.", id = "health",
        bar = { IconButton(Icons.Back, "Voltar", onBack, color = veil()) },
        footer = {
            Button(
                "Pronto",
                {
                    var told = draft
                    told = if (note.isBlank()) told.without(Fields.HealthNote) else told.with(Fields.HealthNote, note.trim())
                    // It was about what is not there any more.
                    if (!cares) told = told.without(Fields.DietCleared)
                    store.profile = told
                    store.pantry = store.pantry.answered()
                    onDone()
                },
                Modifier.fillMaxWidth(), enabled = ready,
            )
        },
    ) {
        Column(Modifier.animateContentSize(), Arrangement.spacedBy(26.dp)) {
            if (asksPregnancy) Ask(Fields.Pregnant, draft, scene.accent) { draft = it }
            AskSeveral(Fields.Conditions, Condition.None, draft, scene.accent) { draft = it }
            AskSeveral(Fields.Medicines, Medicine.None, draft, scene.accent) { draft = it }
            Ask(Fields.EatingField, draft, scene.accent) { draft = it }
            Column {
                Question(Fields.HealthNote.question)
                TextInput(note, { note = it.take(5_000) }, "Se tiver, escreve aqui", Modifier.fillMaxWidth(), singleLine = false)
                store.pantry.noted.other.takeIf(String::isNotEmpty)?.let {
                    Spacer(Modifier.height(8.dp))
                    Text("Da nossa conversa eu guardei: $it. Tocando em Pronto vale só o que tá aqui.", style = Type.Small)
                }
            }
            if (cares) {
                Column {
                    Ask(Fields.DietCleared, draft, scene.accent) { draft = it }
                    Spacer(Modifier.height(8.dp))
                    Text("Sem liberação eu não monto meta nova: ajudo com comida, e a conta fica com quem te acompanha.", style = Type.Small)
                }
            }
        }
    }
}

@Composable
private fun Question(text: String) {
    Text(text, Modifier.semantics { heading() }, Type.Strong)
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun <T : Option> Ask(field: Field<T>, draft: Profile, accent: Color, onChange: (Profile) -> Unit) {
    val kind = field.kind as? Choice<T> ?: return
    Column {
        Question(field.question)
        Chips(kind.options, { it.label }, { it == draft[field] }, accent) { onChange(draft.with(field, it)) }
    }
}

/** @param none the answer that rules out all the others. */
@Composable
private fun <T : Option> AskSeveral(field: Field<List<T>>, none: T, draft: Profile, accent: Color, onChange: (Profile) -> Unit) {
    val kind = field.kind as? Choices<T> ?: return
    val picked = draft[field].orEmpty()
    Column {
        Question(field.question)
        Chips(kind.options, { it.label }, { it in picked }, accent) { one ->
            val now = when (one) {
                none -> listOf(none)
                in picked -> picked - one
                else -> picked - none + one
            }
            onChange(if (now.isEmpty()) draft.without(field) else draft.with(field, now))
        }
    }
}
