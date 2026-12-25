package com.gymmr.app.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Cooks
import com.gymmr.app.athlete.Fields
import com.gymmr.app.ui.Chip
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.Track
import com.gymmr.app.ui.Type

// In the order that packs them into the fewest lines.
private val Limits = listOf("Vegano", "Ovo", "Vegetariano", "Lactose", "Glúten", "Amendoim", "Frutos do mar")
private val Meals = listOf(2.0, 3.0, 4.0, 5.0, 6.0)

/** Restrictions have to be answered, even if with nothing, because leaving one out can hurt. */
@Composable
internal fun FoodStep(store: AthleteStore, onBack: (() -> Unit)?, onNext: () -> Unit) {
    val known = remember { store.profile[Fields.Allergies] }
    var limits by remember { mutableStateOf(known) }
    var meals by remember { mutableDoubleStateOf(store.profile[Fields.Meals] ?: 4.0) }
    var cooks by remember { mutableStateOf(store.profile[Fields.Cooking]) }
    val accent = Stage.Food.scene.accent
    val meal = remember { stops(Meals, store.profile[Fields.Meals]) }
    Step(
        Stage.Food, store.profile, "O que não pode?", "Alergia ou coisa que tu não come.", onBack,
        ready = limits != null && cooks != null,
        onNext = {
            store.profile = store.profile.with(Fields.Allergies, limits.orEmpty()).with(Fields.Meals, meals).with(Fields.Cooking, cooks ?: Cooks.Sometimes)
            onNext()
        },
    ) {
        Column {
            FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                Chip("Como de tudo", { limits = emptyList() }, selected = limits?.isEmpty() == true, accent = accent)
                // Something the chat wrote down before stays, to be taken off here too.
                (Limits + known.orEmpty()).distinct().forEach { limit ->
                    Chip(limit, {
                        val now = limits.orEmpty()
                        limits = (if (limit in now) now - limit else now + limit).ifEmpty { null }
                    }, selected = limit in limits.orEmpty(), accent = accent)
                }
            }
            Spacer(Modifier.height(18.dp))
            Track("Refeições por dia", meal, meals, { Fields.Meals.kind.say(it) }, accent, { meals = it })
            Spacer(Modifier.height(16.dp))
            Text("Tu cozinha?", style = Type.Muted)
            Spacer(Modifier.height(8.dp))
            OneOf(Cooks.entries, { it.short }, cooks, accent) { cooks = it }
        }
    }
}

private val Cooks.short get() = when (this) {
    Cooks.Always -> "Sempre"
    Cooks.Sometimes -> "Às vezes"
    Cooks.Never -> "Nunca"
}
