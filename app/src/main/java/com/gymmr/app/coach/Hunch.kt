package com.gymmr.app.coach

import com.gymmr.app.athlete.Ache
import com.gymmr.app.athlete.BigLift
import com.gymmr.app.athlete.Clearance
import com.gymmr.app.athlete.Field
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Goal
import com.gymmr.app.athlete.Muscle
import com.gymmr.app.athlete.Profile
import com.gymmr.app.athlete.Sex
import com.gymmr.app.athlete.months
import com.gymmr.app.athlete.placeAndDetail
import com.gymmr.app.home.Portuguese

/**
 * Something in the answers that a good coach would bring up without being told to: a pain, two answers that
 * pull against each other, a plan that usually goes wrong. The app finds them, so they are always true, and
 * the AI turns them into a conversation.
 *
 * @param topic a few words for the person, before the chat.
 * @param note what the AI should know and find out.
 * @param opener how to bring it up when it is the first thing said.
 * @param replies likely answers to [opener].
 */
class Hunch(val field: Field<*>, val topic: String, val note: String, val opener: String, val replies: List<String>)

/** The most important first. There is always something to talk about. */
fun hunches(profile: Profile): List<Hunch> = listOfNotNull(
    pain(profile), pause(profile), dislike(profile), eager(profile), sleep(profile), stuck(profile), worked(profile),
    Hunch(
        Fields.WhyNow, "O que te trouxe pra cá", "Ainda não sabe por que a pessoa quer isso agora.",
        "Me conta: o que te fez querer começar agora?", listOf("Quero me sentir melhor", "Por saúde", "Quero mudar meu corpo"),
    ),
).filterNot { profile.skipped(it.field) }

/**
 * What to bring up next, or null when there is nothing left worth asking. Choosing is done here and not by
 * the AI: it takes no time, and it never goes around in circles.
 *
 * @param asked the ids of what came up already, answered or not.
 */
fun nextTopic(profile: Profile, asked: Set<String>): Hunch? =
    hunches(profile).find { it.field.id !in asked }
        ?: profile.missing.find { it.id !in asked }?.let { Hunch(it, it.label, it.question, it.question, emptyList()) }

private fun pain(profile: Profile): Hunch? {
    if (profile.has(Fields.Avoids)) return null
    // Only a place whose pain nobody has explained yet: the screen knows how much it hurts, but not when.
    val (where, details) = profile[Fields.Injuries].orEmpty().map(::placeAndDetail).groupBy({ it.first }, { it.second }).entries
        .find { (_, details) -> details.all { it.isEmpty() || Ache.entries.any { ache -> ache.words == it } } } ?: return null
    val pain = listOf(where, details.first()).filter(String::isNotEmpty).joinToString(", ")
    val place = where.replaceFirstChar { it.lowercase(Portuguese) }
    val checked = profile.has(Fields.Clear) && profile[Fields.Clear] != Clearance.NotChecked
    return Hunch(
        Fields.Avoids, "Quando dói: $place",
        "Marcou dor: $pain. Descobre em que movimento dói e desde quando" + if (checked) "." else ", e se algum médico já viu.",
        "Tu marcou $place. Em que movimento dói mais?", whenItHurts(place),
    )
}

private fun whenItHurts(place: String) = when {
    listOf("ombro", "trapézio", "pescoço").any(place::startsWith) -> listOf("Acima da cabeça", "No supino", "Quando puxo")
    listOf("joelho", "quadríceps", "posterior", "adutor", "quadril").any(place::startsWith) -> listOf("Agachando", "Descendo escada", "Correndo")
    listOf("lombar", "costas").any(place::startsWith) -> listOf("Pegando peso do chão", "Agachando", "Muito tempo sentado")
    listOf("cotovelo", "punho", "antebraço", "mão").any(place::startsWith) -> listOf("Empurrando", "Puxando", "Segurando peso")
    listOf("tornozelo", "canela", "panturrilha", "pé").any(place::startsWith) -> listOf("Correndo", "Pulando", "Agachando")
    else -> listOf("Com carga alta", "No começo do treino", "O tempo todo")
}

private fun pause(profile: Profile): Hunch? {
    val paused = profile[Fields.Paused] ?: return null
    if (paused < 3 || profile.has(Fields.QuitBefore)) return null
    val time = months(paused.toInt())
    return Hunch(
        Fields.QuitBefore, "O que te fez parar", "Parou de treinar faz $time. Descobre o que fez parar, pra não acontecer de novo.",
        "Faz $time que tu parou. O que te fez parar?", listOf("Falta de tempo", "Enjoei", "Me machuquei"),
    )
}

/** Wants a muscle to grow and hates the exercise that grows it. */
private fun dislike(profile: Profile): Hunch? {
    if (profile.has(Fields.Avoids)) return null
    val focus = profile[Fields.Priority].orEmpty()
    val (muscle, exercise) = focus.firstNotNullOfOrNull { muscle ->
        profile[Fields.Hates].orEmpty().find { it in Builders[muscle].orEmpty() }?.let { muscle to it }
    } ?: return null
    val name = muscle.label.lowercase(Portuguese)
    return Hunch(
        Fields.Avoids, "$exercise: dor ou chatice?",
        "Quer focar em $name mas odeia ${exercise.lowercase(Portuguese)}. Descobre se é dor, medo ou se só não gosta.",
        "Tu quer focar em $name, mas odeia ${exercise.lowercase(Portuguese)}. É dor ou é chato mesmo?", listOf("É chato mesmo", "Me dói", "Nunca aprendi direito"),
    )
}

/** In the words of the cards in the onboarding. */
private val Builders = mapOf(
    Muscle.Chest to listOf("Supino reto", "Crossover"),
    Muscle.Back to listOf("Barra fixa", "Puxada alta", "Levantamento terra"),
    Muscle.Quads to listOf("Agachamento livre", "Leg press", "Cadeira extensora"),
    Muscle.Glutes to listOf("Agachamento livre", "Levantamento terra", "Leg press"),
    Muscle.Hamstrings to listOf("Mesa flexora", "Levantamento terra"),
    Muscle.LowerBack to listOf("Levantamento terra"),
    Muscle.Biceps to listOf("Rosca com halter"),
)

private fun eager(profile: Profile): Hunch? {
    val times = profile[Fields.TimesPerWeek] ?: return null
    val months = profile[Fields.Experience] ?: return null
    if (times < 5 || months >= 6 || profile.has(Fields.QuitBefore)) return null
    return Hunch(
        Fields.QuitBefore, "Manter ${times.toInt()} treinos na semana",
        "Está começando e quer ${times.toInt()} treinos por semana, o que muita gente larga. Descobre o que já fez desistir de algo assim.",
        "${times.toInt()} treinos por semana logo no começo é bastante. O que já te fez largar algo assim?",
        listOf("Falta de tempo", "Perdi a vontade", "Nunca larguei"),
    )
}

private fun sleep(profile: Profile): Hunch? {
    val hours = profile[Fields.Sleep] ?: return null
    if (hours > 6 || profile.has(Fields.Sports)) return null
    val time = Fields.Sleep.kind.say(hours)
    val growing = Goal.GainMuscle in profile[Fields.Goals].orEmpty()
    return Hunch(
        Fields.Sports, "Teu descanso",
        "Dorme só $time" + (if (growing) " e quer ganhar massa" else "") + ". Descobre o que mais cansa: trabalho, outro esporte, filho pequeno.",
        "Tu dorme $time. O que mais pesa no teu dia além do treino?", listOf("O trabalho", "Faço outro esporte", "Tenho filho pequeno"),
    )
}

private fun stuck(profile: Profile): Hunch? {
    if ((profile[Fields.Experience] ?: 0.0) < 24 || profile.has(Fields.DidNotWork)) return null
    val bench = profile[Fields.CurrentLifts]?.find { it.exercise == BigLift.BenchPress } ?: return null
    val weight = profile[Fields.Weight] ?: return null
    if (Goal.GetStronger !in profile[Fields.Goals].orEmpty() || bench.kg > weight * if (profile[Fields.SexField] == Sex.Female) 0.45 else 0.8) return null
    return Hunch(
        Fields.DidNotWork, "O que travou tua carga",
        "Treina há bastante tempo, quer ficar mais forte e as cargas ainda são baixas. Descobre o que travou.",
        "Tu já tem estrada e quer mais força. O que travou tua carga até agora?", listOf("Nunca segui um plano", "Falta de constância", "Medo de me machucar"),
    )
}

private fun worked(profile: Profile): Hunch? {
    val months = profile[Fields.Experience] ?: return null
    if (months < 12 || profile.has(Fields.Worked)) return null
    return Hunch(
        Fields.Worked, "O que já deu certo contigo",
        "Treina há ${Fields.Experience.kind.say(months)}. Descobre o que mais deu resultado e que divisão usava.",
        "Com ${Fields.Experience.kind.say(months)} de treino, o que mais te deu resultado?", listOf("Treinar mais pesado", "Ter constância", "Comer melhor"),
    )
}
