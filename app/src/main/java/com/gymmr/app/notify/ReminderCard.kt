package com.gymmr.app.notify

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gymmr.app.athlete.Profile
import com.gymmr.app.ui.Card
import com.gymmr.app.ui.Chip
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.Track
import com.gymmr.app.ui.Type
import java.time.DayOfWeek

private val Times = (5 * 60..23 * 60 step 30).toList()
private val Days = listOf("seg", "ter", "qua", "qui", "sex", "sáb", "dom")

private fun clock(minutes: Int) = "%02d:%02d".format(minutes / 60, minutes % 60)

@Composable
fun ReminderCard(profile: Profile) = ReminderCard(Reminders.Training, "Lembrete de treino", Reminder.suggested(profile), Scene.Sunset.accent)

@Composable
fun ReminderCard(which: Reminders, title: String, suggested: Reminder, accent: Color) {
    val context = LocalContext.current
    var reminder by remember { mutableStateOf(which.saved(context) ?: suggested) }
    var allowed by remember { mutableStateOf(Notices.allowed(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    fun keep(changed: Reminder) {
        reminder = changed
        which.save(context, changed)
    }

    Card {
        Column(Modifier.padding(18.dp)) {
            Text(title, Modifier.semantics { heading() }, Type.Title)
            Spacer(Modifier.height(12.dp))
            Chip(
                if (reminder.on) "Ligado" else "Ligar lembrete",
                {
                    keep(reminder.copy(on = !reminder.on))
                    if (reminder.on && !allowed) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                },
                selected = reminder.on,
                accent = accent,
            )
            if (reminder.on) {
                if (!allowed) {
                    Spacer(Modifier.height(10.dp))
                    Text("Libera as notificações do gymmr nos ajustes do celular pra ele aparecer.", style = Type.Small)
                }
                Spacer(Modifier.height(14.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DayOfWeek.entries.forEach { day ->
                        val on = day in reminder.days
                        Chip(
                            Days[day.ordinal],
                            { keep(reminder.copy(days = if (on) reminder.days - day else reminder.days + day)) },
                            selected = on,
                            accent = accent,
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                Track("Horário", Times, reminder.minutes, ::clock, accent, { keep(reminder.copy(minutes = it)) })
            }
        }
    }
}
