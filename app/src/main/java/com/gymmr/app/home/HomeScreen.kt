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
 * @param scene what Today and Training are painted with.
 * @param training what they show, which depends on whether there is a plan yet. It gets what was eaten and
 * a way to the diet, for Today to show.
 */
@Composable
fun HomeScreen(scene: Scene, training: @Composable (tab: Tab, eaten: Eaten, onFood: () -> Unit) -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.Today) }
    // One bit per meal already eaten. The sample day starts after lunch.
    var flags by rememberSaveable { mutableIntStateOf(0b11) }
    val eaten = Eaten(SampleMeals, flags)
    BackHandler(enabled = tab != Tab.Today) { tab = Tab.Today }

    val ground by animateColorAsState(Color((if (tab == Tab.Food) Scene.Valley else scene).front), tween(400), label = "ground")
    CompositionLocalProvider(LocalGround provides ground) {
        Column(Modifier.fillMaxSize().background(ground)) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                rememberSaveableStateHolder().SaveableStateProvider(tab) {
                    if (tab == Tab.Food) FoodTab(eaten, onToggle = { flags = flags xor (1 shl it) }) else training(tab, eaten) { tab = Tab.Food }
                }
            }
            TabBar(tab, onSelect = { tab = it })
        }
    }
}

/** What has been eaten so far, as the bits of [flags]. */
class Eaten(val meals: List<Meal>, private val flags: Int) {
    val target = meals.sumOf { it.kcal }
    private val done = meals.filterIndexed { index, _ -> has(index) }
    val kcal = done.sumOf { it.kcal }
    val left = target - kcal
    val fraction = kcal / target.toFloat()
    val next = meals.filterIndexed { index, _ -> !has(index) }.firstOrNull()

    fun has(index: Int) = flags and (1 shl index) != 0

    /** Name, grams eaten and grams planned. */
    val macros = listOf<Pair<String, (Meal) -> Int>>(
        "Proteína" to { it.protein }, "Carbo" to { it.carbs }, "Gordura" to { it.fat },
    ).map { (name, grams) -> Triple(name, done.sumOf(grams), meals.sumOf(grams)) }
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
