package com.gymmr.app.rank

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymmr.app.athlete.Muscle
import com.gymmr.app.athlete.Sex
import com.gymmr.app.body.BodyMap
import com.gymmr.app.food.short
import com.gymmr.app.home.kilos
import com.gymmr.app.training.Catalog
import com.gymmr.app.ui.Bar
import com.gymmr.app.ui.Card
import com.gymmr.app.ui.CardShape
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Divider
import com.gymmr.app.ui.FitText
import com.gymmr.app.ui.Icon
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.LocalGround
import com.gymmr.app.ui.Sheet
import com.gymmr.app.ui.StatusBarScrim
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.column
import com.gymmr.app.ui.pressable
import com.gymmr.app.ui.veil
import java.time.LocalDate

/** The ground of whoever has no division yet. */
internal val Start = Color(0xFF160F20)
internal val Rank.ground get() = overall?.division?.deep ?: Start
internal val Rank.light get() = overall?.division?.light ?: Colors.White

private fun Rank.headline() = overall?.label ?: "Sem divisão ainda"
private fun Rank.words(): String {
    val overall = overall
    val next = overall?.next
    return when {
        overall == null -> if (missing == 1) "Falta 1 músculo com dois treinos pra sair a sua primeira divisão." else "Faltam $missing músculos com dois treinos pra sair a sua primeira divisão."
        next == null -> "Não tem divisão acima dessa. Daqui pra frente é só você contra você."
        overall.progress >= 0.75f -> "Falta pouco pra ${next.label}."
        overall.progress >= 0.4f -> "Já passou da metade do caminho pra ${next.label}."
        else -> "O próximo degrau é ${next.label}."
    }
}

/** The way in, from the plan. */
@Composable
fun RankCard(rank: Rank?, onOpen: () -> Unit) {
    val at = rank?.overall?.altitude ?: 0.15f
    CompositionLocalProvider(LocalGround provides (rank?.ground ?: Start)) {
        Card(Modifier.pressable(label = "Ver ranking", shape = CardShape, onClick = onOpen), LocalGround.current) {
            Box {
                Stretch(at, at, Modifier.fillMaxWidth().height(150.dp), level = 0.66f)
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(70.dp).background(Brush.verticalGradient(listOf(Color.Transparent, LocalGround.current))))
            }
            Row(Modifier.padding(16.dp, 0.dp, 16.dp, 16.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                rank?.overall?.let { Emblem(it.division, 64.dp) }
                Column(Modifier.weight(1f)) {
                    Text(rank?.headline() ?: "Sua divisão", style = Type.Title)
                    Text(rank?.words() ?: "A força de cada músculo, do Bronze ao Deus.", style = Type.Small)
                }
            }
        }
    }
}

/**
 * Where somebody is on the mountain, and every muscle of theirs.
 *
 * @param place their place on the board, in words, or null if they are not on it.
 */
@Composable
fun RankScreen(rank: Rank, sex: Sex?, catalog: Catalog, place: String?, onClimb: () -> Unit, onBoard: () -> Unit, onBack: () -> Unit) {
    var open by rememberSaveable { mutableStateOf<Muscle?>(null) }
    val scroll = rememberScrollState()
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val at = rank.overall?.altitude ?: 0.15f
    BackHandler(onBack = onBack)
    CompositionLocalProvider(LocalGround provides rank.ground) {
        BoxWithConstraints(Modifier.fillMaxSize().background(LocalGround.current)) {
            val tall = maxHeight * 0.60f
            Column(Modifier.fillMaxSize().verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.pressable(label = "Ver a montanha inteira", shape = RectangleShape, onClick = onClimb)) {
                    Stretch(at, at, Modifier.fillMaxWidth().height(tall), level = 0.55f)
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(tall * 0.42f).background(Brush.verticalGradient(listOf(Color.Transparent, LocalGround.current))))
                    Row(Modifier.align(Alignment.BottomCenter).column(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                        rank.overall?.let { Emblem(it.division, 104.dp) }
                        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
                            Text("Sua divisão", style = Type.Muted)
                            FitText(rank.headline(), Type.Display.copy(fontSize = 48.sp, lineHeight = 52.sp))
                        }
                    }
                }
                Column(Modifier.column().navigationBarsPadding()) {
                    Spacer(Modifier.height(16.dp))
                    rank.overall?.let {
                        Bar(it.progress, rank.light)
                        Spacer(Modifier.height(10.dp))
                    }
                    Text(rank.words(), style = Type.Muted)
                    Spacer(Modifier.height(20.dp))
                    Way("Placar", place ?: "Veja quem está em cada divisão. Você só aparece se quiser.", Icons.List, onBoard)
                    Spacer(Modifier.height(12.dp))
                    Way("A montanha", "As nove divisões, e quanto cada uma pede pro seu peso.", Icons.Up, onClimb)
                    Spacer(Modifier.height(32.dp))
                    Text("Músculo por músculo", Modifier.semantics { heading() }, Type.Title)
                    Spacer(Modifier.height(16.dp))
                    val of = rank.muscles.associateBy { it.muscle }
                    BodyMap(sex, tall = 340.dp, paint = { part, _ -> part.muscle?.let(of::get)?.standing?.division?.light }, captions = false)
                    Spacer(Modifier.height(16.dp))
                    val (known, rest) = rank.muscles.partition { it.standing != null }
                    known.sortedByDescending { it.standing!!.altitude }.forEachIndexed { index, one ->
                        if (index > 0) Divider()
                        MuscleRow(one) { open = one.muscle }
                    }
                    if (rest.isNotEmpty()) {
                        Spacer(Modifier.height(24.dp))
                        Text("Ainda sem divisão", Modifier.semantics { heading() }, Type.Strong)
                        rest.forEach { one ->
                            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 8.dp), Arrangement.spacedBy(12.dp)) {
                                Text(one.muscle.label, Modifier.weight(1f))
                                Text(if (one.hurts) "Descansando" else if (one.once) "Falta mais um treino" else "Sem treino que conte", style = Type.Small)
                            }
                        }
                    }
                    Spacer(Modifier.height(28.dp))
                    HowItWorks()
                    Spacer(Modifier.height(32.dp))
                }
            }
            StatusBarScrim { scroll.value }
            Box(Modifier.align(Alignment.TopCenter).column().padding(top = statusBar + 8.dp)) { IconButton(Icons.Back, "Voltar", onBack, color = veil()) }
        }
        rank.muscles.find { it.muscle == open }?.let { one -> MuscleSheet(one, catalog) { open = null } }
    }
}

@Composable
private fun Way(title: String, words: String, icon: ImageVector, onClick: () -> Unit) {
    Card(Modifier.pressable(shape = CardShape, onClick = onClick)) {
        Row(Modifier.padding(18.dp, 14.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Icon(icon)
            Column(Modifier.weight(1f)) {
                Text(title, style = Type.Strong)
                Text(words, style = Type.Small)
            }
        }
    }
}

@Composable
private fun MuscleRow(one: MuscleRank, onClick: () -> Unit) {
    val standing = one.standing ?: return
    Row(
        Modifier.fillMaxWidth().pressable(label = "Ver de onde veio", onClick = onClick).semantics(mergeDescendants = true) {}.padding(vertical = 10.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Emblem(standing.division, 44.dp)
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                FitText(one.muscle.label, Type.Strong, Modifier.weight(1f))
                Text(standing.label, style = Type.Strong.copy(color = standing.division.light, textAlign = TextAlign.End))
            }
            Spacer(Modifier.height(7.dp))
            Bar(standing.progress, standing.division.light)
        }
    }
}

private fun Catalog.say(feat: Feat): String? = this[feat.exercise]?.let { "${it.name}, ${if (feat.kg > 0) "${kilos(feat.kg)} × " else ""}${it.count(feat.reps)}${if (feat.kg > 0 || it.timed) "" else " repetições"}" }

@Composable
private fun MuscleSheet(one: MuscleRank, catalog: Catalog, onClose: () -> Unit) {
    val standing = one.standing ?: return
    Sheet(one.muscle.label, onClose) {
        Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
            Emblem(standing.division, 96.dp)
            Column(Modifier.weight(1f)) {
                Text(standing.label, style = Type.Title.copy(color = standing.division.light))
                one.by?.let { by ->
                    Text(catalog.say(by).orEmpty())
                    by.day?.let { Text("Foi em ${LocalDate.parse(it).short()}, e já tinha outro treino nesse nível.", style = Type.Small) }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        val next = standing.next
        val goal = one.next?.let(catalog::say)
        Card {
            Column(Modifier.padding(18.dp, 14.dp)) {
                when {
                    one.hurts -> {
                        Text("Sem meta por enquanto", style = Type.Strong)
                        Text("Você anotou dor aqui. A divisão fica guardada e não cai enquanto descansa.", style = Type.Small)
                    }
                    next == null -> Text("Não tem nada acima disso.", style = Type.Strong)
                    else -> {
                        Text("Pra ${next.label}", style = Type.Small)
                        if (goal != null) Text(goal, style = Type.Strong)
                        Text("Em dois treinos diferentes. Sem pressa: quem decide a carga do treino é o treinador.", style = Type.Small)
                    }
                }
            }
        }
    }
}

@Composable
private fun HowItWorks() {
    Card {
        Column(Modifier.padding(18.dp, 16.dp), Arrangement.spacedBy(10.dp)) {
            Text("Como conta", Modifier.semantics { heading() }, Type.Strong)
            Text("Cada músculo vale a melhor série dele, comparada com o seu peso. Só conta o que foi feito em dois treinos diferentes.", style = Type.Small)
            Text("Sua divisão é a média dos seus oito melhores músculos. Ela não cai quando você descansa, e exercício que doeu não conta.", style = Type.Small)
            Text("Do Mestre pra cima a régua é de quem compete: chegar lá é entrar no nível de um campeonato de força. Os números vêm de 809.986 participações (van den Hoek e outros, 2024). Nos exercícios que não são de campeonato, a conta é nossa.", style = Type.Small)
        }
    }
}
