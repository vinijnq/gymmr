package com.gymmr.app.onboarding

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gymmr.app.R
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Fields
import com.gymmr.app.gym.Backdrop
import com.gymmr.app.gym.GymScene
import com.gymmr.app.ui.Bar
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Deck
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.Side
import com.gymmr.app.ui.Swipe
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.column

internal class Exercise(val name: String, val works: String, @DrawableRes val picture: Int)

internal val Exercises = listOf(
    Exercise("Supino reto", "Peito. Deitado, empurrando a barra.", R.drawable.gym_bench),
    Exercise("Agachamento livre", "Perna e glúteo, com a barra nas costas.", R.drawable.gym_rack),
    Exercise("Levantamento terra", "Tira a barra do chão. Costas e perna.", R.drawable.gym_barbell),
    Exercise("Leg press", "Empurra a plataforma com os pés.", R.drawable.gym_leg_press),
    Exercise("Puxada alta", "Puxa a barra até o peito. Costas.", R.drawable.gym_lat_pulldown),
    Exercise("Barra fixa", "Puxa o próprio corpo.", R.drawable.gym_pull_up_bar),
    Exercise("Crossover", "Peito no cabo.", R.drawable.gym_crossover),
    Exercise("Rosca com halter", "Bíceps.", R.drawable.gym_dumbbells),
    Exercise("Cadeira extensora", "Estica os joelhos. Frente da coxa.", R.drawable.gym_leg_extension),
    Exercise("Mesa flexora", "Dobra os joelhos. Atrás da coxa.", R.drawable.gym_leg_curl),
)

private val Sides = mapOf(
    Swipe.Right to Side("Amo", Icons.Heart),
    Swipe.Left to Side("Odeio", Icons.Close),
    Swipe.Up to Side("Tanto faz", Icons.Minus),
)

/** Right for love, left for hate, up for neither. What goes unanswered stays unknown. */
@Composable
internal fun ExercisesStep(store: AthleteStore, onBack: () -> Unit, onDone: () -> Unit) {
    var at by remember { mutableIntStateOf(0) }
    val accent = Stage.Exercises.scene.accent

    fun keep(name: String, way: Swipe) {
        val loves = store.profile[Fields.Loves].orEmpty() - name
        val hates = store.profile[Fields.Hates].orEmpty() - name
        store.profile = store.profile
            .with(Fields.Loves, if (way == Swipe.Right) loves + name else loves)
            .with(Fields.Hates, if (way == Swipe.Left) hates + name else hates)
    }

    Column(
        Modifier.fillMaxSize().background(Color(GymScene.front)).statusBarsPadding().navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.column().padding(top = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            IconButton(Icons.Back, "Voltar", onBack)
            Bar(at / Exercises.size.toFloat(), accent, Modifier.weight(1f))
            TextButton("Pular", onDone)
        }
        Column(Modifier.column().padding(top = 14.dp)) {
            Text("Ama ou odeia?", Modifier.semantics { heading() }, Type.Title)
        }
        Deck(
            items = Exercises,
            at = at,
            sides = Sides,
            accent = accent,
            onSwipe = { way ->
                keep(Exercises[at].name, way)
                if (at == Exercises.lastIndex) onDone() else at++
            },
            onUndo = {
                at--
                keep(Exercises[at].name, Swipe.Up)
            },
            modifier = Modifier.weight(1f),
        ) { exercise, _, modifier, _, stamps ->
            Column(modifier.fillMaxSize().clip(CardCorners).background(Backdrop).border(1.dp, Colors.Border, CardCorners)) {
                Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                    Image(painterResource(exercise.picture), null, Modifier.fillMaxSize().padding(18.dp), contentScale = ContentScale.Fit)
                    stamps()
                }
                Column(Modifier.padding(22.dp, 0.dp, 22.dp, 20.dp)) {
                    Text(exercise.name, Modifier.semantics { heading() }, Type.Title)
                    Spacer(Modifier.height(2.dp))
                    Text(exercise.works, style = Type.Muted)
                }
            }
        }
    }
}

private val CardCorners = RoundedCornerShape(26.dp)
