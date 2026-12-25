package com.gymmr.app.gym

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.ui.Bar
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Deck
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.Side
import com.gymmr.app.ui.Swipe
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.column

/** Right for has it, left for does not, up for no idea. The buttons do the same. */
@Composable
internal fun SwipeDeck(store: AthleteStore, onBack: () -> Unit, onDone: () -> Unit) {
    // Fixed when it opens: answering must not take cards out of the deck.
    val deck = remember { store.gym.toCheck.ifEmpty { Equipment.entries } }
    val before = remember { mutableListOf<Has?>() }
    var at by remember { mutableIntStateOf(0) }
    if (at > deck.lastIndex) return

    Column(
        Modifier.fillMaxSize().background(Color(GymScene.front)).statusBarsPadding().navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.column().padding(top = 8.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            IconButton(Icons.Back, "Voltar", onBack)
            Bar(at / deck.size.toFloat(), GymScene.accent, Modifier.weight(1f))
            Text("${at + 1} de ${deck.size}", style = Type.Strong)
        }
        Deck(
            items = deck,
            at = at,
            sides = Sides,
            accent = GymScene.accent,
            onSwipe = { way ->
                val item = deck[at]
                before += store.gym[item]
                store.gym = store.gym.with(item, way.has)
                if (at == deck.lastIndex) onDone() else at++
            },
            onUndo = {
                at--
                store.gym = store.gym.with(deck[at], before.removeAt(before.lastIndex))
            },
            modifier = Modifier.weight(1f),
        ) { item, live, modifier, nudge, stamps -> EquipmentCard(item, modifier, live, nudge, stamps) }
    }
}

private val Swipe.has get() = when (this) {
    Swipe.Right -> Has.Yes
    Swipe.Left -> Has.No
    Swipe.Up -> Has.Unsure
}

private val Sides = Swipe.entries.associateWith { Side(it.has.label, it.has.icon) }

/** @param live whether the model turns. Only one card at a time can afford it, the others show the picture. */
@Composable
private fun EquipmentCard(
    item: Equipment,
    modifier: Modifier,
    live: Boolean = false,
    nudge: () -> Float = { 0f },
    stamps: @Composable BoxScope.() -> Unit = {},
) {
    var turning by remember { mutableStateOf(false) }
    val model by animateFloatAsState(if (turning) 1f else 0f, tween(if (turning) 260 else 0), label = "model")
    Column(modifier.fillMaxSize().clip(DeckShape).background(Backdrop).border(1.dp, Colors.Border, DeckShape)) {
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            Image(
                painterResource(item.picture), null, Modifier.fillMaxSize().padding(18.dp).graphicsLayer { alpha = 1f - model },
                contentScale = ContentScale.Fit,
            )
            if (live) {
                ModelView(
                    item, nudge, onShown = { turning = it },
                    Modifier.fillMaxSize().graphicsLayer { alpha = model }.drawBehind {
                        // The floor under the model. The pictures come with their own.
                        val wide = Size(size.width * 0.8f, size.height * 0.16f)
                        val center = Offset(size.width / 2, size.height * 0.84f)
                        drawOval(
                            Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.42f), Color.Transparent), center, wide.width / 2),
                            Offset(center.x - wide.width / 2, center.y - wide.height / 2), wide,
                        )
                    },
                )
            }
            stamps()
        }
        Column(Modifier.padding(22.dp, 0.dp, 22.dp, 20.dp).semantics(mergeDescendants = true) { if (live) liveRegion = LiveRegionMode.Polite }) {
            Text(item.label, Modifier.semantics { heading() }, Type.Title.copy(fontSize = Type.Title.fontSize * 1.1f))
            Spacer(Modifier.height(2.dp))
            Text(item.use, style = Type.Muted)
        }
    }
}

private val DeckShape = RoundedCornerShape(26.dp)
