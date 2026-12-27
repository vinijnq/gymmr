package com.gymmr.app.training

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Muscle
import com.gymmr.app.athlete.Profile
import com.gymmr.app.athlete.Sex
import com.gymmr.app.food.DietGoals
import com.gymmr.app.food.Eaten
import com.gymmr.app.food.Meal
import com.gymmr.app.food.MenuDay
import com.gymmr.app.food.Nutrients
import com.gymmr.app.food.Pantry
import com.gymmr.app.food.PlannedMeal
import com.gymmr.app.food.Portion
import com.gymmr.app.food.WeighIn
import com.gymmr.app.gym.Equipment
import com.gymmr.app.gym.Gym
import com.gymmr.app.gym.Has
import java.io.File
import java.time.LocalDate

/** Somebody in the second week of a plan, for tests and pictures. */
object Sample {
    /** A Wednesday, which has the legs. */
    val Day: LocalDate = LocalDate.of(2026, 3, 11)
    val Gym = Equipment.entries.fold(Gym(name = "Academia do bairro", saved = true)) { gym, item -> gym.with(item, Has.Yes) }
    val Athlete = Profile().with(Fields.SexField, Sex.Male).with(Fields.TimesPerWeek, 4.0).with(Fields.Minutes, 60.0).with(Fields.Weight, 78.0)

    private fun item(id: String, sets: Int, reps: Int, kg: Double, light: Double, why: String, vararg swaps: Swap, essential: Boolean = true, rest: Int = 90) =
        Item(id, sets, reps, kg, light, rest, essential, why, swaps.toList())

    private fun push(kg: Double) = listOf(
        item("bench-press", 4, 8, kg, 55.0, "Fechou quatro de oito com 60\u00A0kg achando fácil, então sobe.", Swap("db-bench-press", 24.0), rest = 120),
        item("incline-db-press", 3, 10, 22.0, 18.0, "Mantém até sair redondo.", Swap("incline-bench-press", 45.0)),
        item("cable-fly", 3, 12, 12.5, 10.0, "Leve e controlado, pra fechar o peito.", essential = false),
        item("tricep-pushdown", 4, 12, 27.5, 22.5, "Sobe quando fechar as quatro.", Swap("skull-crusher", 25.0)),
    )

    private val pull = listOf(
        item("lat-pulldown", 4, 10, 55.0, 47.5, "Fechou 52,5\u00A0kg sobrando repetição.", Swap("pull-up", 0.0)),
        item("barbell-row", 4, 10, 50.0, 44.0, "Mesma carga, com o tronco mais firme.", Swap("single-arm-db-row", 24.0)),
        item("barbell-curl", 3, 10, 26.0, 22.0, "Sobe 2\u00A0kg.", essential = false),
    )
    private val legs = listOf(
        item("squat", 4, 8, 80.0, 70.0, "Com 76\u00A0kg, o agachamento ficou leve por duas semanas.", Swap("leg-press", 150.0), rest = 150),
        item("leg-press", 4, 12, 160.0, 140.0, "Mantém, o agachamento já subiu."),
        item("leg-curl", 3, 12, 40.0, 35.0, "Atrás da coxa pra equilibrar."),
        item("dumbbell-calf-raise", 4, 15, 22.0, 18.0, "Segura embaixo um segundo.", essential = false),
    )

    private val ride = item("stationary-bike", 1, 9, 0.0, 0.0, "Leve, dá pra conversar. Fecha o seu tempo sem cansar pra amanhã.", Swap("elliptical-trainer", 0.0), essential = false, rest = 0)

    private fun week(start: LocalDate, number: Int) = Week(
        number, start.plusWeeks(number - 1L).toString(),
        listOf("Achar as cargas", "Subir onde sobrou", "Semana mais forte", "Aliviar e fechar bem")[number - 1],
        "Nos quatro treinos da semana passada, o agachamento ficou leve. Aumentei a carga de pernas e mantive a de ombros.".takeIf { number == 2 },
        listOf(
            Workout("w$number-0", 0, "Peito e tríceps", "O treino começa por peito, o grupo prioritário.", 55, push(if (number == 1) 60.0 else 62.0)),
            Workout("w$number-1", 1, "Costas e bíceps", "Puxada depois de um dia empurrando.", 50, pull + ride),
            Workout("w$number-2", 2, "Perna completa", "Dia de perna longe do outro treino pesado.", 65, legs),
            Workout("w$number-4", 4, "Peito e tríceps leve", "Segunda dose de peito, com menos carga.", 50, push(56.0)),
        ),
    )

    private fun log(id: String, workout: Workout, week: Week, less: Double) = Log(
        id, workout.id, week.start, LocalDate.parse(week.start).plusDays(workout.day.toLong()).toString(), workout.title, 58, End.Done,
        workout.items.map { Entry(it.id, Planned(it.sets, it.reps, it.kg), List(it.sets) { _ -> DoneSet((it.kg - less).coerceAtLeast(0.0), it.reps, Feel.Easy) }) },
    )

    fun month(day: LocalDate = Day): Month {
        val start = monday(day).minusWeeks(1)
        return Month("m2", 2, start.toString(), "Base forte", "São quatro treinos por semana, com dois dias de peito e dois de pernas.", (1..4).map { week(start, it) })
    }

    private val Review = Review(
        "Você fechou 14 de 16 treinos. O peito e o quadríceps foram os que mais subiram. As costas ficaram paradas, então no mês novo elas vêm primeiro.",
        14, 16,
        listOf(
            Evolution(Muscle.Chest, 46.0, 38.0, 24_000.0, 8.4), Evolution(Muscle.Quads, 40.0, 40.0, 41_000.0, 6.1), Evolution(Muscle.Triceps, 38.5, 30.0, 9_000.0, 4.0),
            Evolution(Muscle.Back, 32.0, 30.0, 20_000.0, 0.0), Evolution(Muscle.Hamstrings, 18.0, 12.0, 8_000.0, 3.2), Evolution(Muscle.Calves, 16.0, 0.0, 6_000.0, null),
        ),
    )

    /** @param doneToday whether today's workout is over too. */
    fun book(day: LocalDate = Day, doneToday: Boolean = false): Book {
        val month = month(day)
        val (first, second) = month.weeks
        val before = month.copy(id = "m1", number = 1, start = LocalDate.parse(month.start).minusWeeks(4).toString(), title = "Começo", review = Review)
        val logs = first.workouts.map { log("a${it.day}", it, first, less = 4.0) } +
            second.workouts.filter { it.day < day.dayOfWeek.value - 1 || (doneToday && it.day == day.dayOfWeek.value - 1) }.map { log("b${it.day}", it, second, less = 0.0) }
        return Book(agreed = true, months = listOf(month, before), logs = logs)
    }

    /** Four months of going up, with a light week now and then, and a leg that is new. */
    fun history(day: LocalDate = Day): Book {
        val start = monday(day).minusWeeks(16)
        val lifted = listOf(50.0, 52.0, 52.0, 54.0, 48.0, 54.0, 56.0, 56.0, 58.0, 50.0, 58.0, 60.0, 60.0, 62.0, 54.0, 62.0, 64.0)
        fun sets(kg: Double, reps: Int) = List(3) { DoneSet(kg, reps, Feel.Good) }
        return Book(logs = lifted.mapIndexed { week, kg ->
            val on = start.plusWeeks(week.toLong())
            Log(
                "h$week", null, on.toString(), on.toString(), "Peito", 50, End.Done,
                listOf(
                    Entry("bench-press", Planned(3, 8, kg), sets(kg, 8)), Entry("push-up", Planned(3, 10, 0.0), sets(0.0, 10 + week / 2)),
                    Entry("stationary-bike", Planned(1, 10, 0.0), listOf(DoneSet(0.0, 10, Feel.Good))), Entry("squat", Planned(3, 8, 80.0), if (week == 16) sets(80.0, 8) else emptyList()),
                ),
            )
        })
    }

    /** Nine times on the scale in four weeks, going down slowly. */
    fun weighIns(day: LocalDate = Day) = listOf(0 to 80.4, 2 to 79.6, 5 to 80.1, 9 to 79.2, 13 to 79.5, 16 to 78.8, 20 to 78.9, 24 to 78.1, 27 to 78.3)
        .map { (after, kg) -> WeighIn(day.minusDays(27L - after).toString(), kg) }

    private val Lunch = PlannedMeal(
        "almoço", "12:30", listOf(Portion("arroz", "5 colheres de sopa", 125.0), Portion("feijão", "1 concha", 90.0), Portion("frango grelhado", "1 filé grande", 150.0)),
        "patinho moído no lugar do frango", Nutrients(560, 57.0, 56.0, 9.0),
    )

    /** Somebody halfway through a day of a diet. */
    fun pantry(day: LocalDate = Day) = Pantry(
        agreed = true,
        weights = weighIns(day),
        meals = listOf(
            Meal("r1", day.toString(), "café da manhã", listOf(Eaten("Pão francês", 50.0, 150, "medida"), Eaten("Ovo de galinha cozido", 100.0, 146, "medida")), Nutrients(296, 17.3, 29.8, 11.1), 270, 330),
            Meal("r2", day.toString(), "almoço", listOf(Eaten("Arroz tipo 1 cozido", 125.0, 160, "foto"), Eaten("Feijão carioca cozido", 90.0, 68, "foto"), Eaten("Frango, peito, grelhado", 150.0, 238, "foto")), Nutrients(466, 55.2, 47.4, 4.3), 370, 590),
        ),
        goals = DietGoals("cut", 2_100, 160.0, 225.0, 62.0, 30.0, 2_500, -0.4, 12, day.minusDays(20).toString(), day.plusDays(3).toString(), "Déficit pequeno, pra perna continuar subindo enquanto a gordura desce."),
        menu = listOf(
            MenuDay("Dia de treino", listOf(PlannedMeal("café da manhã", "07:30", listOf(Portion("pão francês", "1", 50.0), Portion("ovos", "2", 100.0)), "", Nutrients(296, 17.3, 29.8, 11.1)), Lunch, Lunch.copy(name = "janta", time = "20:00"))),
            MenuDay("Dia de descanso", listOf(Lunch)),
        ),
    )

    fun session(day: LocalDate = Day, workout: Int = 2, now: Long = System.currentTimeMillis()): Session {
        val week = month(day).weeks[1]
        return Session.of(week.workouts[workout], week, day, now - 12 * 60_000)
    }

    /**
     * Drawings made here, so that no picture in the repository has RepDB's art in it: its licence does not
     * allow that, and the real ones only come from the server.
     */
    fun drawStandIns(context: Context, frames: Int = 9) {
        val folder = File(context.noBackupFilesDir, "exercises").apply { mkdirs() }
        val strip = Bitmap.createBitmap(FRAME * frames, FRAME, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(strip)
        fun box(frame: Int, color: Long, left: Int, top: Int, right: Int, bottom: Int) =
            canvas.drawRect(frame * FRAME + left.toFloat(), top.toFloat(), frame * FRAME + right.toFloat(), bottom.toFloat(), Paint().apply { this.color = color.toInt() })
        repeat(frames) { frame ->
            val lift = 34 * frame / (frames - 1).coerceAtLeast(1)
            box(frame, 0xFF5B4468, 34, 116, 94, 120)
            for (x in listOf(50, 68)) { box(frame, 0xFFF2B48A, x, 84, x + 10, 112); box(frame, 0xFFFFF3DC, x - 2, 112, x + 14, 117) }
            box(frame, 0xFF5A2F6B, 48, 74, 80, 92)
            box(frame, 0xFFFF9D5C, 48, 44, 80, 76); box(frame, 0xFFD9703F, 74, 44, 80, 76)
            box(frame, 0xFFF2B48A, 56, 24, 72, 42); box(frame, 0xFF4A2230, 55, 20, 73, 28)
            for (x in listOf(38, 82)) box(frame, 0xFFF2B48A, x, minOf(48, 66 - lift), x + 8, maxOf(56, 72 - lift))
            box(frame, 0xFFA796B8, 14, 66 - lift, 114, 70 - lift)
            for (x in listOf(14, 106)) box(frame, 0xFF55466B, x, 54 - lift, x + 8, 82 - lift)
        }
        Catalog.of(context).exercises.forEach { exercise -> File(folder, "${exercise.id}.png").outputStream().use { strip.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        // Robolectric's own graphics only find Java's classes if the first picture is read on this thread.
        BitmapFactory.decodeFile(File(folder, "squat.png").path)
    }
}
