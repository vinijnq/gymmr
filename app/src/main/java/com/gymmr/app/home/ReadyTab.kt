package com.gymmr.app.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gymmr.app.athlete.Availability
import com.gymmr.app.athlete.Clearance
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Profile
import com.gymmr.app.auth.Account
import com.gymmr.app.coach.Alarm
import com.gymmr.app.coach.CareCard
import com.gymmr.app.gym.Equipment
import com.gymmr.app.gym.Gym
import com.gymmr.app.gym.Picture
import com.gymmr.app.notify.ReminderCard
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Bar
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.Card
import com.gymmr.app.ui.Divider
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.SceneScreen
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type

/** Where somebody can go from the home. */
class ReadyActions(
    val onMake: () -> Unit,
    val onGym: () -> Unit,
    val onCheckGym: () -> Unit,
    val onProfile: () -> Unit,
    val onChat: () -> Unit,
    val onErase: () -> Unit,
    val onSignOut: () -> Unit,
    /** Null when the coach has no voice in this build. */
    val onVoice: (() -> Unit)? = null,
)

/**
 * Today and Training before there is a plan. Without a gym they ask for one. With it, everything a plan needs
 * is here, and it is one button away.
 *
 * @param more what goes at the end of Today, about weight and food.
 */
@Composable
fun ReadyTab(tab: Tab, profile: Profile, gym: Gym, account: Account, actions: ReadyActions, more: @Composable () -> Unit = {}) {
    SceneScreen(
        scene = Scene.Sunset,
        actor = if (gym.saved) Actor.Athlete else Actor.Dog,
        sun = if (gym.saved) 0.2f else 0f,
        title = when {
            gym.saved -> "Pronto pra montar o treino"
            tab == Tab.Training -> "Teu treino vai morar aqui"
            else -> "Só falta a academia"
        },
        subtitle = if (gym.saved) {
            "Já te conheço e já sei o que tem na academia. Monto um mês inteiro, semana por semana."
        } else {
            "Me diz que aparelhos ela tem e eu monto o treino com o que existe lá."
        },
        id = tab,
        tall = 276.dp,
        bar = { AccountBar(account, actions.onSignOut, actions.onErase, actions.onVoice) },
    ) {
        if (profile[Fields.Clear] == Clearance.NeedsDoctor) {
            CareCard(Alarm.ADVICE)
            Spacer(Modifier.height(20.dp))
        }
        if (!gym.saved) {
            Button("Registrar academia", actions.onGym, Modifier.fillMaxWidth())
            Spacer(Modifier.height(28.dp))
        } else {
            Button("Montar meu treino", actions.onMake, Modifier.fillMaxWidth())
            Spacer(Modifier.height(28.dp))
        }
        if (tab == Tab.Training) {
            WeekCard(profile)
            Spacer(Modifier.height(20.dp))
            ReminderCard(profile)
        } else {
            if (gym.saved) GymCard(gym, actions)
            ProfileCard(profile, actions)
            Column(Modifier.padding(top = 20.dp), Arrangement.spacedBy(20.dp)) { more() }
        }
        if (gym.saved && tab == Tab.Training) {
            Spacer(Modifier.height(20.dp))
            GymCard(gym, actions)
        }
    }
}

@Composable
private fun Heading(text: String) = Text(text, Modifier.semantics { heading() }, Type.Title)

@Composable
internal fun GymCard(gym: Gym, actions: ReadyActions, space: Dp = 20.dp) {
    Card {
        Column(Modifier.padding(18.dp)) {
            Heading(gym.name.ifBlank { "Tua academia" })
            Text("${gym.available.size} de ${Equipment.entries.size} aparelhos", style = Type.Small)
            Spacer(Modifier.height(14.dp))
            gym.available.chunked(5).forEach { row ->
                Row(Modifier.padding(bottom = 6.dp), Arrangement.spacedBy(6.dp)) {
                    row.forEach { Picture(it.picture, Modifier.weight(1f).height(56.dp)) }
                    repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (gym.toCheck.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    if (gym.toCheck.size == 1) "Ficou um aparelho na dúvida: ${gym.toCheck.first().label.lowercase(Portuguese)}." else "Ficaram ${gym.toCheck.size} aparelhos na dúvida.",
                    style = Type.Small,
                )
                Spacer(Modifier.height(10.dp))
                Button("Tô na academia, bora conferir", actions.onCheckGym, Modifier.fillMaxWidth(), outlined = true)
            }
        }
        Divider()
        TextButton("Editar academia", actions.onGym, Modifier.padding(horizontal = 2.dp))
    }
    Spacer(Modifier.height(space))
}

/** The few things that say the most about somebody. */
private val Highlights = listOf(Fields.Goals, Fields.TimesPerWeek, Fields.Minutes, Fields.Experience, Fields.Injuries, Fields.CoachTone)

@Composable
internal fun ProfileCard(profile: Profile, actions: ReadyActions) {
    Card {
        Column(Modifier.padding(18.dp, 18.dp, 18.dp, 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Heading("Teu perfil") }
                Text("${(profile.completeness * 100).toInt()}%", style = Type.Title.copy(color = Scene.Sunset.accent))
            }
            Spacer(Modifier.height(10.dp))
            Bar(profile.completeness, Scene.Sunset.accent)
            Spacer(Modifier.height(14.dp))
            Highlights.filter(profile::has).forEach { field ->
                Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 5.dp)) {
                    Text(field.label, Modifier.width(148.dp), Type.Muted)
                    Text(profile.say(field).orEmpty(), Modifier.weight(1f), Type.Strong.copy(textAlign = TextAlign.End))
                }
            }
        }
        Divider(Modifier.padding(top = 8.dp))
        Row(Modifier.padding(horizontal = 2.dp)) {
            TextButton("Ver tudo", actions.onProfile)
            val left = profile.unknown.size
            if (left > 0) TextButton(if (left == 1) "Falta 1 resposta" else "Faltam $left respostas", actions.onChat, color = Scene.Sunset.accent)
        }
    }
}

@Composable
private fun WeekCard(profile: Profile) {
    val days = profile[Fields.Days] ?: return
    Card {
        Column(Modifier.padding(18.dp)) {
            Heading("Tua semana")
            profile[Fields.TimesPerWeek]?.let { Text("${Fields.TimesPerWeek.kind.say(it)} por semana", style = Type.Small) }
            Spacer(Modifier.height(10.dp))
            days.forEachIndexed { index, day ->
                if (index > 0) Divider()
                Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 9.dp)) {
                    Text(DayNames[index], Modifier.weight(1f))
                    Text(
                        day.label,
                        style = if (day == Availability.Yes) Type.Strong.copy(color = Scene.Sunset.accent) else Type.Muted,
                    )
                }
            }
        }
    }
}
