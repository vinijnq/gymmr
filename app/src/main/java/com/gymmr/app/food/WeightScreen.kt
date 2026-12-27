package com.gymmr.app.food

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Fields
import com.gymmr.app.coach.AI_NOTICE
import com.gymmr.app.home.kilos
import com.gymmr.app.notify.Reminder
import com.gymmr.app.notify.ReminderCard
import com.gymmr.app.notify.Reminders
import com.gymmr.app.onboarding.Chips
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.Card
import com.gymmr.app.ui.CardShape
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Divider
import com.gymmr.app.ui.FitText
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.LocalGround
import com.gymmr.app.ui.Ruler
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.SceneScreen
import com.gymmr.app.ui.Sheet
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.card
import com.gymmr.app.ui.pressable
import com.gymmr.app.ui.veil
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/** The sea goes up and down all day and says nothing about the tide, which is how a scale works. */
val WeightScene = Scene.Beach

/** Where the weight is going, in the words of a headline. */
private fun headline(weights: Weights, today: LocalDate): String = when {
    weights.last == null -> "Peso"
    else -> weights.trend(today)?.say() ?: "Tendência a caminho"
}

/** What the headline is based on, or what it still needs. */
private fun footing(weights: Weights, today: LocalDate): String {
    val trend = weights.trend(today)
    val left = Weights.ENOUGH - weights.recent(today)
    return when {
        weights.last == null -> "Registre as pesagens para acompanhar a média semanal e a tendência do peso."
        trend != null && trend.moving -> "Tendência das últimas 4 semanas, com margem de ±${kilos((trend.margin * 10).roundToInt() / 10.0)}."
        trend != null -> "O peso se manteve estável nas últimas 4 semanas."
        left > 0 -> "Para calcular a tendência, registre mais $left ${if (left == 1) "pesagem" else "pesagens"} ao longo de 10 dias."
        else -> "A tendência aparece quando há pelo menos 10 dias entre a primeira e a última pesagem."
    }
}

/** The weight on the way to other things: the trend, the average, and one tap to write today's down. */
@Composable
fun WeightCard(weights: Weights, today: LocalDate, onOpen: () -> Unit, onWeigh: () -> Unit) {
    val accent = WeightScene.accent
    val now = weights.now(today)
    Card(Modifier.pressable(label = "Abrir peso", shape = CardShape, onClick = onOpen), Color(WeightScene.front)) {
        Row(Modifier.padding(20.dp, 18.dp, 20.dp, 0.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(headline(weights, today), style = Type.Title)
                Text(if (now != null) "Média da semana ${weighed(now)}" else "Acompanhe a média semanal e a tendência do peso.", style = Type.Muted)
            }
            WeightLine(weights, today, accent, Modifier.size(96.dp, 44.dp))
        }
        Row(Modifier.padding(20.dp, 14.dp, 20.dp, 18.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            val done = weights.on(today)
            if (done != null) {
                Text("Hoje ${weighed(done)}", Modifier.weight(1f), Type.Strong)
                TextButton("Corrigir", onWeigh)
            } else {
                Button("Anotar peso de hoje", onWeigh, Modifier.fillMaxWidth(), outlined = true)
            }
        }
    }
}

/**
 * Writes the weight of a day down. It starts from the last one, so most days it takes a nudge and a tap.
 *
 * @param onSave gets null to erase the day.
 */
@Composable
fun WeighSheet(store: AthleteStore, start: LocalDate, today: LocalDate, onClose: () -> Unit, onSave: (LocalDate, Double?) -> Unit) {
    var day by remember { mutableStateOf(start) }
    val weights = store.pantry.scale
    val known = weights.on(day)
    CompositionLocalProvider(LocalGround provides Color(WeightScene.front)) {
        Sheet(if (known == null) "Quanto deu?" else "Corrigir o peso", onClose) {
            DayPicker(day, today) { day = it }
            Spacer(Modifier.height(18.dp))
            key(day) {
                val near = weights.all.minByOrNull { abs(ChronoUnit.DAYS.between(it.date, day)) }?.kg
                var kg by remember { mutableDoubleStateOf(Weights.Scale.snap(known ?: near ?: store.profile[Fields.Weight] ?: Weights.Scale.start)) }
                Ruler("Peso", Weights.Scale, kg, WeightScene.accent, { kg = it })
                Spacer(Modifier.height(20.dp))
                Button("Salvar", { onSave(day, (kg * 10).roundToInt() / 10.0) }, Modifier.fillMaxWidth())
                Row {
                    if (known != null) TextButton("Apagar", { onSave(day, null) })
                    TextButton("Fechar", onClose)
                }
            }
        }
    }
}

/** One day back or forth, never past today. */
@Composable
fun DayPicker(day: LocalDate, today: LocalDate, modifier: Modifier = Modifier, onChange: (LocalDate) -> Unit) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(Icons.Back, "Dia anterior", { onChange(day.minusDays(1)) })
        Text(day.named(today).replaceFirstChar(Char::uppercase), Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, Type.Strong.copy(textAlign = TextAlign.Center))
        IconButton(Icons.Back, "Dia seguinte", { onChange(day.plusDays(1)) }, Modifier.graphicsLayer { rotationZ = 180f; alpha = if (day < today) 1f else 0.3f }, enabled = day < today)
    }
}

/** Everything about the weight: where it goes, the chart, every day of it and the reminder. */
@Composable
fun WeightScreen(store: AthleteStore, kitchen: Kitchen, today: LocalDate, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val weights = store.pantry.scale
    val now = weights.now(today)
    val accent = WeightScene.accent
    var weighing by rememberSaveable { mutableStateOf<String?>(null) }
    var span by rememberSaveable { mutableStateOf(Span.Month) }
    var shown by rememberSaveable { mutableIntStateOf(ROWS) }
    var sure by remember { mutableStateOf(false) }

    // Turned off here, or by an answer about health that arrived meanwhile.
    if (store.off != null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    Box(Modifier.fillMaxSize()) {
        SceneScreen(
            WeightScene, Actor.Dog, sun = 0.6f, title = headline(weights, today), subtitle = footing(weights, today), id = "weight",
            bar = { IconButton(Icons.Back, "Voltar", onBack, color = veil()) },
            footer = { Button(if (weights.on(today) == null) "Anotar peso de hoje" else "Editar peso de hoje", { weighing = today.toString() }, Modifier.fillMaxWidth()) },
        ) {
            val last = weights.last
            if (last != null && now != null) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                    Figure("Média da semana", weighed(now), Modifier.weight(1f))
                    Figure(last.date.named(today).replaceFirstChar(Char::uppercase), weighed(last.kg), Modifier.weight(1f))
                }
                Spacer(Modifier.height(24.dp))
                WeightChart(weights, today, span, accent, store.profile[Fields.TargetWeight])
                Spacer(Modifier.height(12.dp))
                Chips(Span.entries, Span::label, { it == span }, accent) { span = it }
                Spacer(Modifier.height(28.dp))
                Text("Histórico de peso", Modifier.semantics { heading() }, Type.Title)
                Text("Selecione uma data para editar ou excluir a pesagem.", style = Type.Small)
                Spacer(Modifier.height(12.dp))
                Card {
                    weights.all.asReversed().take(shown).forEachIndexed { index, one ->
                        if (index > 0) Divider()
                        Row(
                            Modifier.fillMaxWidth().pressable(label = "Corrigir") { weighing = one.day }.semantics(mergeDescendants = true) {}.padding(18.dp, 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(one.date.named(today).replaceFirstChar(Char::uppercase), Modifier.weight(1f))
                            Text(weighed(one.kg), style = Type.Strong)
                        }
                    }
                }
                if (weights.all.size > shown) TextButton("Ver mais", { shown += ROWS * 4 })
                Spacer(Modifier.height(24.dp))
            }
            if (!store.pantry.agreed && kitchen.hasServer) {
                KeepCard(kitchen)
                Spacer(Modifier.height(20.dp))
            }
            ReminderCard(Reminders.Weight, "Lembrete de se pesar", Reminder.WeighIn, accent)
            Spacer(Modifier.height(12.dp))
            TextButton(
                if (sure) "Esconder peso, calorias e metas?" else "Prefiro não ver números",
                { if (sure) store.pantry = store.pantry.turn(false) else sure = true },
                Modifier.align(Alignment.CenterHorizontally), color = if (sure) Colors.White else Colors.Gray,
            )
        }
        weighing?.let { day ->
            WeighSheet(store, LocalDate.parse(day), today, onClose = { weighing = null }) { at, kg ->
                store.weighIn(context, at, kg, today)
                weighing = null
            }
        }
    }
}

/** Keeps it, and has the reminder of today stay quiet once it has nothing left to remind of. */
fun AthleteStore.weighIn(context: Context, day: LocalDate, kg: Double?, today: LocalDate) {
    weigh(day, kg)
    val over = if (pantry.scale.on(today) != null) today.plusDays(1).atStartOfDay(ZoneId.systemDefault()).minusSeconds(1) else ZonedDateTime.now()
    Reminders.Weight.schedule(context, over)
}

@Composable
internal fun Figure(label: String, value: String, modifier: Modifier) {
    Column(modifier.card().semantics(mergeDescendants = true) {}.padding(16.dp, 14.dp)) {
        Text(label, style = Type.Small)
        FitText(value, Type.Title)
    }
}

/** The history is on this phone alone until the person says otherwise. */
@Composable
private fun KeepCard(kitchen: Kitchen) {
    Card {
        Column(Modifier.padding(18.dp)) {
            Text("Pesagens salvas só neste celular", Modifier.semantics { heading() }, Type.Title)
            Spacer(Modifier.height(6.dp))
            Text("Ao sincronizar, você pode recuperar as pesagens em outro celular e usar o histórico para ajustar a dieta e os treinos.", style = Type.Small)
            Spacer(Modifier.height(10.dp))
            Consent()
            Spacer(Modifier.height(14.dp))
            Button("Aceitar e sincronizar", kitchen::agree, Modifier.fillMaxWidth(), outlined = true, enabled = !kitchen.busy)
        }
    }
}

/** What the person says yes to before weight and food leave the phone. */
@Composable
fun Consent() = Text(
    "O gymmr salva no servidor os dados do perfil, da academia, do peso, das refeições e da saúde. Esses dados ficam vinculados à sua conta e são enviados à IA. As fotos das refeições também vão para a IA, mas o gymmr não as armazena no servidor. $AI_NOTICE",
    style = Type.Small,
)

private const val ROWS = 7
