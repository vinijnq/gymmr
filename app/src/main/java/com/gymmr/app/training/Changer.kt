package com.gymmr.app.training

import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Muscle
import com.gymmr.app.athlete.Profile
import com.gymmr.app.gym.Gym
import com.gymmr.app.home.kilos
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * What came of asking for a change.
 *
 * @param text what is different now, or why nothing is. The AI reads it, and the quick buttons say it.
 */
class Outcome(val session: Session, val changed: Boolean, val text: String)

/** Where it can hurt, by the names that `limits.json` knows, and the joint in the catalogue if it is one. */
enum class Place(val label: String, val joint: String? = null, val muscle: Muscle? = null) {
    Shoulder("Ombro", "Shoulder"), Elbow("Cotovelo", "Elbow"), Wrist("Punho", "Wrist"), LowerBack("Lombar", "LowerBack"), Hip("Quadril", "Hip"),
    Knee("Joelho", "Knee"), Ankle("Tornozelo", "Ankle"), Neck("Pescoço", "Neck"),
    Back("Costas", muscle = Muscle.Back), Biceps("Bíceps", muscle = Muscle.Biceps), Triceps("Tríceps", muscle = Muscle.Triceps),
    Glutes("Glúteo", muscle = Muscle.Glutes), Quads("Quadríceps", muscle = Muscle.Quads), Hamstrings("Posterior", muscle = Muscle.Hamstrings),
    Calves("Panturrilha", muscle = Muscle.Calves), Abs("Abdômen", muscle = Muscle.Abs);

    companion object {
        /** All of them, the ones this exercise works the hardest first. The chest is not here: that is for a doctor to tell. */
        fun around(exercise: Exercise?): List<Place> = entries.sortedByDescending { place ->
            if (exercise == null) 0 else place.joint?.let { exercise.stress[it] } ?: if (place.muscle in exercise.main) 3 else if (place.muscle in exercise.helps) 1 else 0
        }
    }
}

/** When something that joins the workout is done, by the names the AI has for it. */
enum class Turn(val label: String) { Now("agora"), Next("proximo"), Last("fim") }

/**
 * Everything that may change about a workout, whether the AI asks or a quick button does. It makes sure that
 * what comes in exists, can be done at this gym and does not go against what hurts.
 *
 * The buttons work without a connection, so they never make up a load: they use what the AI left ready in
 * the plan, or a movement without any.
 */
class Changer(private val catalog: Catalog, private val gym: Gym, private val profile: Profile, private val logs: List<Log>) {

    private fun limits(session: Session): Limits {
        val since = LocalDate.parse(session.day).minusDays(PAIN_DAYS).toString()
        val recent = logs.filter { it.day >= since }.flatMap { it.pains }
        return catalog.limits(profile, (recent + session.pains).map { it.place }.distinct())
    }

    /** What could take the place of [block] now, or come on top of it, what works the same first. */
    fun allowed(session: Session, block: Block? = session.current): List<Exercise> {
        val limits = limits(session)
        val taken = session.blocks.map { it.id }.toSet()
        val main = block?.let { catalog[it.id] }?.main.orEmpty().toSet()
        val cardio = block?.let { catalog[it.id] }?.cardio == true
        return catalog.exercises.filter { it.id !in taken && catalog.refusal(it, gym, limits) == null }
            .sortedWith(compareByDescending<Exercise> { it.cardio == cardio }.thenByDescending { one -> one.main.count { it in main } })
    }

    /** How many exercises this gym has, and how many of those are left once what hurts is taken out. */
    fun choices(): Pair<Int, Int> {
        val none = catalog.limits(Profile())
        val limits = catalog.limits(profile)
        return catalog.exercises.count { catalog.refusal(it, gym, none) == null } to catalog.exercises.count { catalog.refusal(it, gym, limits) == null }
    }

    private fun name(block: Block) = name(block.id)
    private fun name(id: String) = catalog[id]?.name ?: id
    private fun Session.no(text: String) = Outcome(this, false, text)
    private fun did(session: Session) = Outcome(session, true, session.changes.last())
    private inline fun Session.on(id: String, change: (Block, Exercise) -> Outcome): Outcome {
        val block = find(id) ?: return no("$id não está no que falta do treino.")
        return change(block, catalog[id] ?: return no("$id não existe no catálogo."))
    }

    // --- What the AI may ask for ---

    fun load(session: Session, id: String, kg: Double) = session.on(id) { block, exercise ->
        val most = maxOf(block.kg * 1.25, block.kg + 5, block.planned.kg)
        when {
            exercise.load == Load.Body -> session.no("${exercise.name} é com o peso do corpo, não tem carga pra mudar. Muda as repetições ou troca.")
            kg < 0 || kg > most -> session.no("${kilos(kg)} é demais de uma vez, e nem ${kilos(most)} é pra qualquer um. Sobe um ou dois passos, pelo que ela fez na última série.")
            kg == block.kg -> session.no("${exercise.name} já está com ${kilos(kg)}.")
            else -> did(session.load(block, kg, "${exercise.name}: ${kilos(block.kg)} → ${kilos(kg)}"))
        }
    }

    fun reps(session: Session, id: String, reps: Int) = session.on(id) { block, exercise ->
        when (reps) {
            !in 1..most(exercise) -> session.no("$reps não faz sentido aqui.")
            block.reps -> session.no("${exercise.name} já está com $reps.")
            else -> did(session.reps(block, reps, "${exercise.name}: ${exercise.count(block.reps)} → ${exercise.spelled(reps)}"))
        }
    }

    /** Both numbers at once, or neither. */
    fun dose(session: Session, id: String, dose: Dose): Outcome {
        val block = session.find(id) ?: return session.no("$id não está no que falta do treino.")
        val steps = listOfNotNull<(Session) -> Outcome>({ now: Session -> load(now, id, dose.kg) }.takeIf { dose.kg != block.kg }, { now: Session -> reps(now, id, dose.reps) }.takeIf { dose.reps != block.reps })
        if (steps.isEmpty()) return session.no("Já está assim.")
        val after = steps.fold(session) { now, step -> step(now).also { if (!it.changed) return session.no(it.text) }.session }
        return Outcome(after.asOneSince(session), true, after.changes.drop(session.changes.size).joinToString(". "))
    }

    private fun most(exercise: Exercise) = if (exercise.cardio) 60 else if (exercise.timed) 300 else 50

    fun sets(session: Session, id: String, sets: Int) = session.on(id) { block, exercise ->
        when {
            sets !in 1..8 -> session.no("$sets séries não faz sentido aqui.")
            sets < block.done.size -> session.no("Já foram ${block.done.size} séries de ${exercise.name}.")
            sets == block.sets -> session.no("${exercise.name} já está com $sets séries.")
            else -> did(session.sets(block, sets, "${exercise.name}: ${block.sets} → $sets séries"))
        }
    }

    fun swap(session: Session, from: String, to: String, sets: Int, reps: Int, kg: Double) = session.on(from) { block, old ->
        val new = catalog[to]
        val refusal = new?.let { catalog.refusal(it, gym, limits(session)) }
        when {
            new == null -> session.no("$to não existe no catálogo.")
            session.blocks.any { it.id == to } -> session.no("${new.name} já está no treino.")
            refusal != null -> session.no("${new.name} não pode: $refusal.")
            sets !in 1..8 || reps !in 1..most(new) || kg !in 0.0..500.0 -> session.no("$sets séries de $reps com ${kilos(kg)} não faz sentido.")
            // The weight of a bar does not go to each hand, unless this person has already lifted that much.
            new.load == Load.Each && old.load in listOf(Load.Total, Load.Stack) && kg * 2 > maxOf(block.kg, block.planned.kg) * 1.25 &&
                logs.none { log -> log.entries.any { it.id == to && it.sets.any { set -> set.kg >= kg } } } ->
                session.no("${kilos(kg)} em cada mão é demais pra quem estava com ${kilos(block.kg)} no total. A carga é a de UM halter.")
            else -> {
                val load = if (new.load == Load.Body) 0.0 else kg
                did(session.swap(block, to, sets, reps, load, "${old.name} → ${new.name}, ${new.say(sets, reps, load)}"))
            }
        }
    }

    /** Puts in one more that the plan did not have. What hurts and what the gym has count here like everywhere. */
    fun add(session: Session, id: String, turn: Turn?, sets: Int, reps: Int, kg: Double): Outcome {
        val new = catalog[id] ?: return session.no("$id não existe no catálogo.")
        val refusal = catalog.refusal(new, gym, limits(session))
        val count = if (new.cardio) 1 else sets
        val load = if (new.load == Load.Body) 0.0 else kg
        val heaviest = logs.flatMap { it.entries }.filter { it.id == id }.flatMap { it.sets }.maxOfOrNull { it.kg }
        return when {
            session.blocks.any { it.id == id } -> session.no("${new.name} já está no treino.")
            refusal != null -> session.no("${new.name} não pode: $refusal.")
            turn == null -> session.no("quando é agora, proximo ou fim.")
            count !in 1..8 || reps !in 1..most(new) || load !in 0.0..500.0 -> session.no("$sets séries de $reps com ${kilos(kg)} não faz sentido.")
            load == 0.0 && new.load != Load.Body && new.load != Load.Added -> session.no("Falta a carga de ${new.name}.")
            heaviest != null && load > maxOf(heaviest * 1.25, heaviest + 5) -> session.no("${kilos(load)} é demais: o máximo que ela já fez de ${new.name} foi ${kilos(heaviest)}.")
            heaviest == null && tooMuchForAHand(new, reps, load) -> session.no("${kilos(load)} em cada mão é demais. A carga é a de UM halter.")
            else -> did(session.add(id, place(session, new, turn), count, reps, load, if (new.cardio) 0 else restOf(session), "Incluí ${new.name}, ${new.say(count, reps, load)}"))
        }
    }

    /** The same as `tooHeavy` in `server/src/planner.ts`: nobody of this weight would lift it, so it is the weight of a bar. */
    private fun tooMuchForAHand(exercise: Exercise, reps: Int, kg: Double): Boolean {
        val body = profile[Fields.Weight] ?: return false
        return (exercise.load == Load.Each || exercise.load == Load.One) && kg * (1 + minOf(reps, 15) / 30.0) > body * MOST_IN_A_HAND
    }

    private fun place(session: Session, new: Exercise, turn: Turn): Int {
        val blocks = session.blocks
        val now = blocks.indexOfFirst { !it.finished }
        // Cardio closes a workout, so what comes last still comes before it, unless it is already running.
        val end = if (new.cardio) blocks.size else blocks.indexOfLast { catalog[it.id]?.cardio != true || it.finished } + 1
        return when {
            now < 0 -> blocks.size
            turn == Turn.Now -> now
            turn == Turn.Next -> now + 1
            else -> maxOf(end, if (session.since != null) now + 1 else now)
        }
    }

    /** What it already rests, up to what one more at the end of a workout is worth. */
    private fun restOf(session: Session) = ((session.current?.takeIf { it.rest > 0 } ?: session.blocks.lastOrNull { it.rest > 0 })?.rest ?: MOST_REST).coerceAtMost(MOST_REST)

    fun postpone(session: Session, id: String) = session.on(id) { block, exercise ->
        if (session.blocks.count { !it.finished } < 2) session.no("${exercise.name} é o último, não tem pra depois de quê.")
        else did(session.postpone(block, "${exercise.name} ficou pra depois"))
    }

    fun drop(session: Session, id: String) = session.on(id) { block, exercise -> did(session.drop(listOf(block), "Tirei ${exercise.name}")) }

    fun rest(session: Session, seconds: Int): Outcome {
        val now = session.current?.rest ?: return session.no("O treino já acabou.")
        if (seconds !in 15..300) return session.no("O descanso vai de 15 a 300 segundos.")
        return if (seconds == now) session.no("O descanso já é esse.") else did(session.rest(seconds, "Descanso: ${clock(now)} → ${clock(seconds)}"))
    }

    /**
     * Several cuts at once, for whoever has to leave early. It only ever makes the workout shorter.
     *
     * @param keep how many sets to end up with, by exercise, or minutes of cardio. None takes it out.
     */
    fun shorten(session: Session, keep: Map<String, Int>, rest: Int): Outcome {
        var now = session
        fun take(outcome: Outcome) {
            if (outcome.changed) now = outcome.session
        }
        keep.forEach { (id, most) ->
            val block = now.find(id) ?: return@forEach
            if (most > 0 && catalog[id]?.cardio == true) {
                // One is the set it has, and not a minute that is worth getting on for.
                if (most in 2..<block.reps) take(reps(now, id, most))
            } else if (most <= block.done.size) take(drop(now, id)) else if (most < block.sets) take(sets(now, id, most))
        }
        val current = now.current ?: return session.no("Assim não sobra treino nenhum.")
        if (rest < current.rest) take(rest(now, rest))
        val said = now.changes.drop(session.changes.size)
        return if (said.isEmpty()) session.no("Assim o treino fica do mesmo tamanho.") else Outcome(now, true, said.joinToString(". "))
    }

    /**
     * [shorten], for whoever thinks in minutes: turns them into the sets that fit. What one exercise has left over goes
     * to the next, and in the end to the first that can still use it.
     *
     * @param minutes how long each exercise gets, the most important first. None takes it out.
     */
    fun fit(session: Session, minutes: Map<String, Int>, rest: Int): Outcome {
        fun Block.ofSet() = secondsOfSet(if (rest in 15..<this.rest) copy(rest = rest) else this)
        var spare = 0
        val keep = minutes.mapValues { (id, given) ->
            val block = session.find(id)
            if (block == null || given <= 0) return@mapValues 0
            val time = given * 60 + spare - 60
            if (catalog[id]?.cardio == true) {
                val most = (time / 60).coerceIn(minOf(3, block.reps), block.reps)
                spare = time - most * 60
                most
            } else {
                val sets = (time.toDouble() / block.ofSet()).roundToInt().coerceIn(1, block.sets - block.done.size)
                spare = time - sets * block.ofSet()
                block.done.size + sets
            }
        }.toMutableMap()
        while (true) {
            val more = keep.keys.mapNotNull(session::find).firstOrNull { block ->
                catalog[block.id]?.cardio != true && keep.getValue(block.id) in 1..<block.sets && block.ofSet() <= spare
            } ?: break
            keep[more.id] = keep.getValue(more.id) + 1
            spare -= more.ofSet()
        }
        return shorten(session, keep, rest)
    }

    /** How long one set of it takes, and the rest after it. The same sum as `minutesOf` in `server/src/numbers.ts`. */
    fun secondsOfSet(block: Block) = (catalog[block.id]?.seconds(block.reps) ?: 0) + block.rest
    fun secondsLeft(block: Block) = if (block.finished) 0 else 60 + (block.sets - block.done.size) * secondsOfSet(block)
    fun minutesLeft(session: Session) = (session.blocks.sumOf(::secondsLeft) / 60.0).roundToInt()

    // --- The quick buttons ---

    fun easier(session: Session): Outcome {
        val block = session.current ?: return session.no("O treino já acabou.")
        if (catalog[block.id]?.cardio == true) return session.no("Baixa o ritmo ou a inclinação até dar pra conversar. Se não der, tira uns minutos.")
        return if (block.lightKg < block.kg) load(session, block.id, block.lightKg) else session.no("Essa já é a carga leve que eu separei. Me diz quanto dá que eu ajusto.")
    }

    fun fewer(session: Session): Outcome {
        val block = session.current ?: return session.no("O treino já acabou.")
        val timed = catalog[block.id]?.timed == true
        if (catalog[block.id]?.cardio == true && block.reps > 6) return reps(session, block.id, block.reps - 5)
        val reps = if (timed) block.reps - 10 else block.reps - 2
        return if (reps < (if (timed) 10 else 4)) session.no("A série já está no mínimo. O que está dificultando o exercício?") else reps(session, block.id, reps)
    }

    /** Somebody else is on it: does the other exercise that the plan has ready, or comes back to this one later. */
    fun busy(session: Session): Outcome {
        val block = session.current ?: return session.no("O treino já acabou.")
        val taken = catalog[block.id]?.needs.orEmpty().toSet()
        val ready = ready(session, block)
        val other = ready.firstOrNull { (one, _) -> one.needs.none { it in taken } } ?: ready.firstOrNull { (one, _) -> one.needs.toSet() != taken }
        return when {
            other != null -> replace(session, block, other)
            session.blocks.count { !it.finished } > 1 -> postpone(session, block.id)
            else -> session.no("É o último e não deixei outro pronto. Me fala o que tem livre.")
        }
    }

    fun hurry(session: Session): Outcome {
        val left = session.blocks.filter { !it.finished }
        if (left.isEmpty()) return session.no("O treino já acabou.")
        val extra = left.filter { !it.essential && it.done.isEmpty() }.let { if (it.size == left.size) it.drop(1) else it }
        if (extra.isNotEmpty()) return did(session.drop(extra, "Tirei ${extra.map(::name).listed()}"))
        val long = left.filter { it.sets - it.done.size > 1 && it.sets > 2 }
        if (long.isEmpty()) return session.no("A série já está no mínimo.")
        val after = long.fold(session) { now, one -> now.sets(one, one.sets - 1, "${name(one)}: ${one.sets} → ${one.sets - 1} séries") }
        return Outcome(after.asOneSince(session), true, "Tirei uma série de ${long.map(::name).listed()}")
    }

    /** Why the person did an exercise their own way, in their words. */
    fun reason(session: Session, id: String, why: String): Outcome {
        val block = session.blocks.lastOrNull { it.id == id && it.hands.isNotEmpty() } ?: return session.no("Ela não mudou nada na mão em ${name(id)}.")
        if (why.isBlank()) return session.no("Falta o motivo.")
        return Outcome(session.answered(block.key, why.trim().take(LONGEST_REASON)), true, "Anotei o motivo em ${name(id)}. Os números ficaram como estavam.")
    }

    /**
     * Writes it down for Sunday, and nothing else that forces the place stays in the workout.
     *
     * @param exercise what made it hurt.
     */
    fun hurts(session: Session, place: String, exercise: String? = session.current?.id): Outcome {
        val hurt = session.hurts(place, exercise)
        val after = checked(hurt)
        val what = after.changes.drop(hurt.changes.size)
        return Outcome(after.asOneSince(session), true, if (what.isEmpty()) "Anotei a dor: ${place.lowercase()}. O que falta não força aí" else what.joinToString(". "))
    }

    /** Takes out whatever cannot be done, be it for a pain or because the gym changed since the plan was made. */
    fun checked(session: Session): Session {
        val limits = limits(session)
        return session.blocks.filterNot { it.finished }.fold(session) { now, block ->
            if (catalog[block.id]?.let { catalog.refusal(it, gym, limits) == null } == true) return@fold now
            val other = ready(now, block).firstOrNull()
            if (other != null) replace(now, block, other).session else now.drop(listOf(block), "Tirei ${name(block)}")
        }
    }

    /** What the plan has ready to do instead, as long as it still can be done. */
    private fun ready(session: Session, block: Block): List<Pair<Exercise, Double>> {
        val limits = limits(session)
        return block.swaps.mapNotNull { swap ->
            catalog[swap.id]?.takeIf { one -> catalog.refusal(one, gym, limits) == null && session.blocks.none { it.id == one.id } }?.let { it to swap.kg }
        }
    }

    private fun replace(session: Session, block: Block, other: Pair<Exercise, Double>): Outcome {
        val (exercise, kg) = other
        val old = catalog[block.id]
        // Its load was made for what the plan asked for, and not for what the person made of the other one.
        val reps = if (old?.timed == exercise.timed && old.cardio == exercise.cardio) block.from?.reps ?: block.reps else if (exercise.cardio) 10 else if (exercise.timed) 30 else 10
        val sets = if (exercise.cardio) 1 else (block.sets - block.done.size).coerceAtLeast(1)
        return did(session.swap(block, exercise.id, sets, reps, kg, "${name(block)} → ${exercise.name}, ${exercise.say(sets, reps, kg)}"))
    }

    companion object {
        /** How long a pain from a workout counts. The server has the same number. */
        private const val PAIN_DAYS = 14L

        /** Of what somebody weighs, for one dumbbell once. The server has the same number. */
        private const val MOST_IN_A_HAND = 0.75
        private const val MOST_REST = 90
        private const val LONGEST_REASON = 300
    }
}

fun clock(seconds: Int) = "%d:%02d".format(seconds / 60, seconds % 60)

internal fun List<String>.listed() = if (size < 2) joinToString() else dropLast(1).joinToString() + " e " + last()
