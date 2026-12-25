package com.gymmr.app.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gymmr.app.auth.Account
import com.gymmr.app.session.Announcer
import com.gymmr.app.session.SessionScreen
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Divider
import com.gymmr.app.ui.LocalGround
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Space
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.pressable

enum class Tab(val label: String) { Today("Hoje"), Training("Treino"), Food("Dieta") }

/**
 * @param announcer what talks during a workout, if anything does.
 * @param waiting what Today and Training show while there is no workout to show, or null once there is.
 */
@Composable
fun HomeScreen(
    plan: Plan,
    account: Account,
    onSignOut: () -> Unit,
    announcer: Announcer? = null,
    waiting: (@Composable (Tab) -> Unit)? = null,
) {
    var tab by rememberSaveable { mutableStateOf(Tab.Today) }
    var training by rememberSaveable { mutableStateOf(false) }
    var setsDone by rememberSaveable { mutableIntStateOf(0) }
    // One bit per meal already eaten. The sample day starts after lunch.
    var eaten by rememberSaveable { mutableIntStateOf(0b11) }
    val meals = Eaten(plan, eaten)

    if (training) {
        SessionScreen(plan.workout, setsDone, onSetsDone = { setsDone = it }, onClose = { training = false }, announcer = announcer)
        return
    }
    BackHandler(enabled = tab != Tab.Today) { tab = Tab.Today }

    val scene = if (tab == Tab.Food) Scene.Valley else if (waiting != null) Scene.Sunset else plan.workout.scene
    val ground by animateColorAsState(Color(scene.front), tween(400), label = "ground")
    CompositionLocalProvider(LocalGround provides ground) {
        Column(Modifier.fillMaxSize().background(ground)) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                rememberSaveableStateHolder().SaveableStateProvider(tab) {
                    if (waiting != null && tab != Tab.Food) waiting(tab) else when (tab) {
                        Tab.Today -> TodayTab(
                            plan, setsDone, meals, account,
                            onTrain = { training = true },
                            onFood = { tab = Tab.Food },
                            onSignOut = onSignOut,
                        )
                        Tab.Training -> TrainingTab(plan)
                        Tab.Food -> FoodTab(meals, onToggle = { eaten = eaten xor (1 shl it) })
                    }
                }
            }
            TabBar(tab, onSelect = { tab = it })
        }
    }
}

/** What has been eaten so far, as the bits of [flags]. */
class Eaten(val plan: Plan, private val flags: Int) {
    private val done = plan.meals.filterIndexed { index, _ -> has(index) }
    val kcal = done.sumOf { it.kcal }
    val left = plan.targetKcal - kcal
    val fraction = kcal / plan.targetKcal.toFloat()
    val next = plan.meals.filterIndexed { index, _ -> !has(index) }.firstOrNull()

    fun has(index: Int) = flags and (1 shl index) != 0

    /** Name, grams eaten and grams planned. */
    val macros = listOf<Pair<String, (Meal) -> Int>>(
        "Proteína" to { it.protein }, "Carbo" to { it.carbs }, "Gordura" to { it.fat },
    ).map { (name, grams) -> Triple(name, done.sumOf(grams), plan.meals.sumOf(grams)) }
}

@Composable
private fun TabBar(selected: Tab, onSelect: (Tab) -> Unit) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Divider()
        Row(Modifier.widthIn(max = Space.MaxWidth).fillMaxWidth().padding(8.dp).selectableGroup()) {
            Tab.entries.forEach { tab ->
                val on = tab == selected
                Box(
                    Modifier
                        .weight(1f)
                        .pressable(role = Role.Tab) { onSelect(tab) }
                        .semantics { this.selected = on }
                        .background(if (on) Colors.Border else Color.Transparent)
                        .defaultMinSize(minHeight = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(tab.label, style = Type.Strong.copy(color = if (on) Colors.White else Colors.Gray))
                }
            }
        }
    }
}
