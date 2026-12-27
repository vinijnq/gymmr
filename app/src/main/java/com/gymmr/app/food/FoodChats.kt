package com.gymmr.app.food

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gymmr.app.athlete.AthleteStore
import java.time.LocalDate
import java.util.UUID
import kotlinx.serialization.Serializable

/** Only the words and the fact that there was a photo are stored on the phone. */
@Serializable
data class FoodChat(
    val id: String, val day: String, val hidden: Boolean, val ideasOnly: Boolean = hidden, val lines: List<Line> = emptyList(),
)

@Serializable
data class FoodHistory(val chats: List<FoodChat> = emptyList())

/** One selection per date. A conversation with numbers must never appear on the screen without them. */
class FoodChats(private val store: AthleteStore) {
    private val live = mutableMapOf<String, Table>()
    private var selected by mutableStateOf<Map<Pair<LocalDate, Boolean>, Table>>(emptyMap())

    fun history(hidden: Boolean, today: LocalDate = LocalDate.now()): List<FoodChat> {
        val dates = today.minusDays(DAYS_BACK.toLong()).toString()..today.toString()
        return store.foodHistory.chats.filter { it.hidden == hidden && it.day in dates }.sortedByDescending { it.day }
    }

    fun current(day: LocalDate, hidden: Boolean): Table {
        val key = day to hidden
        selected[key]?.let { return it }
        val last = store.foodHistory.chats.firstOrNull { it.day == day.toString() && it.hidden == hidden }
        return select(last ?: fresh(day, hidden))
    }

    private fun fresh(day: LocalDate, hidden: Boolean) =
        FoodChat(UUID.randomUUID().toString(), day.toString(), hidden, ideasOnly = hidden || store.pantry.start == FoodStart.Chat)

    fun new(day: LocalDate, hidden: Boolean): Table {
        val old = current(day, hidden)
        if (!old.thinking && old.lines.isEmpty()) live.remove(old.chat!!.id)
        return select(fresh(day, hidden).copy(ideasOnly = old.ideasOnly))
    }

    fun select(chat: FoodChat): Table {
        val table = live.getOrPut(chat.id) { Table(Skill.Log, chat) }
        selected = selected + ((LocalDate.parse(chat.day) to chat.hidden) to table)
        return table
    }

    fun save(table: Table) {
        val chat = table.chat ?: return
        val saved = chat.copy(lines = table.lines, ideasOnly = table.ideasOnly)
        val earliest = LocalDate.now().minusDays(DAYS_BACK.toLong()).toString()
        store.foodHistory = FoodHistory(listOf(saved) + store.foodHistory.chats.filter { it.id != chat.id && it.day >= earliest })
    }

    fun remove(chat: FoodChat) {
        val table = live[chat.id]
        if (table?.thinking == true) return
        live.remove(chat.id)
        selected = selected.filterValues { it !== table }
        store.foodHistory = FoodHistory(store.foodHistory.chats.filterNot { it.id == chat.id })
    }

    fun clear() {
        live.clear()
        selected = emptyMap()
        store.foodHistory = FoodHistory()
    }
}

internal const val DAYS_BACK = 119
