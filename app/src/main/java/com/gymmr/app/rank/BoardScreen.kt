package com.gymmr.app.rank

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gymmr.app.social.Face
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.Card
import com.gymmr.app.ui.Chip
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Headline
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.LocalGround
import com.gymmr.app.ui.StatusBarScrim
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.column
import com.gymmr.app.ui.pressable
import com.gymmr.app.ui.veil

private val Sky = Color(0xFF110D22)

/**
 * Everybody who wants to be seen, division by division. It says who is above whom, and never by how much: with
 * the loads of somebody and an exact number, anyone could work out how much they weigh.
 *
 * @param people in order, or null while they are on the way.
 * @param gym whether they show a gym, which is the one to look at.
 * @param seen whether others can see their profile. Without it there is nothing to see here either, as in the feed.
 * @param trouble what went wrong, in words.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BoardScreen(
    people: List<Climber>?, among: Among, gym: Boolean, shown: Boolean, ranked: Boolean, seen: Seen, trouble: String? = null,
    onAmong: (Among) -> Unit, onShow: (Boolean) -> Unit, onPerson: (Climber) -> Unit, onBack: () -> Unit,
) {
    val list = rememberLazyListState()
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navigation = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    BackHandler(onBack = onBack)
    CompositionLocalProvider(LocalGround provides Sky) {
        Box(Modifier.fillMaxSize().background(Sky)) {
            LazyColumn(Modifier.fillMaxSize(), list, horizontalAlignment = Alignment.CenterHorizontally) {
                item {
                    Box {
                        Stretch(null, 7.4f, Modifier.fillMaxWidth().height(300.dp + statusBar), level = 0.62f)
                        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(130.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Sky))))
                        Text("Placar", Modifier.align(Alignment.BottomCenter).column().semantics { heading() }, Headline)
                    }
                    Column(Modifier.column().padding(top = 8.dp)) {
                        Text("Quem treinou nos últimos 30 dias e quis aparecer.", style = Type.Muted)
                        if (seen == Seen.On) FlowRow(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                            Among.entries.filter { gym || it != Among.Gym }.forEach { Chip(it.label, { onAmong(it) }, selected = it == among) }
                        }
                        if (!shown) Invitation(ranked, seen) { onShow(true) }
                        if (trouble != null) Text(trouble, Modifier.padding(top = 20.dp), Type.Muted)
                        else if (people?.isEmpty() == true) Text(
                            when (among) {
                                Among.Everyone -> "Ninguém apareceu ainda. O primeiro lugar está vago."
                                Among.Following -> "Quem você segue ainda não entrou no placar."
                                Among.Gym -> "Ninguém da sua academia entrou ainda. Alguém tem que ser o primeiro."
                            },
                            Modifier.padding(top = 20.dp), Type.Muted,
                        )
                    }
                }
                people.orEmpty().groupBy { it.division }.forEach { (division, all) ->
                    item(key = division) {
                        Row(Modifier.column().padding(top = 26.dp, bottom = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                            Emblem(division, 52.dp)
                            Text(division.label, Modifier.weight(1f).semantics { heading() }, Type.Title.copy(color = division.light))
                        }
                    }
                    items(all, key = { it.place }) { one -> Line(one) { onPerson(one) } }
                }
                if (shown) item { TextButton("Sair do placar", { onShow(false) }, Modifier.padding(top = 20.dp)) }
                item { Spacer(Modifier.height(24.dp + navigation)) }
            }
            StatusBarScrim { if (list.firstVisibleItemIndex > 0) 300 else list.firstVisibleItemScrollOffset }
            Box(Modifier.align(Alignment.TopCenter).column().padding(top = statusBar + 8.dp)) { IconButton(Icons.Back, "Voltar", onBack, color = veil()) }
        }
    }
}

/** Nobody is on the board without having asked for it, knowing what others see. */
@Composable
private fun Invitation(ranked: Boolean, seen: Seen, onShow: () -> Unit) {
    Spacer(Modifier.height(20.dp))
    Card {
        Column(Modifier.padding(18.dp)) {
            Text("Você não aparece aqui", style = Type.Strong)
            Spacer(Modifier.height(4.dp))
            Text("Se entrar, os outros veem seu nome, seu @, sua foto e sua divisão. Peso, cargas, a divisão de cada músculo e o que dói ficam só com você.", style = Type.Small)
            Spacer(Modifier.height(14.dp))
            if (seen == Seen.Barred) Text("Seu perfil foi tirado do feed por quebrar as regras, então o placar fica fechado. Sua divisão continua sua.", style = Type.Small.copy(color = Colors.White))
            seen.enter?.let { Button(if (seen == Seen.On && !ranked) "Aparecer quando tiver divisão" else it, onShow, Modifier.fillMaxWidth()) }
        }
    }
}

@Composable
private fun Line(one: Climber, onOpen: () -> Unit) {
    val light = one.division.light
    Box(Modifier.column().padding(vertical = 3.dp)) {
        Row(
            Modifier.fillMaxWidth().pressable(label = "Ver perfil", shape = LineShape, onClick = onOpen).then(if (one.me) Modifier.background(light.copy(alpha = 0.14f), LineShape).border(1.dp, light.copy(alpha = 0.6f), LineShape) else Modifier)
                .semantics(mergeDescendants = true) {}.padding(10.dp, 9.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            Text(one.place.toString(), Modifier.width(30.dp), Type.Strong.copy(color = if (one.place <= 3) Colors.White else Colors.Gray, textAlign = TextAlign.Center))
            Face(one.card, 42.dp)
            Column(Modifier.weight(1f)) {
                Text(if (one.me) "${one.name} (você)" else one.name, style = Type.Strong)
                Text("@${one.handle}", style = Type.Small)
            }
            Text(one.label.substringAfter(' ', ""), style = Type.Strong.copy(color = light))
        }
    }
}

private val LineShape = RoundedCornerShape(14.dp)
