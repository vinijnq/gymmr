package com.gymmr.app.coach

import com.gymmr.app.athlete.Ache
import com.gymmr.app.athlete.BigLift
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
 * One question, about one thing or two that go together. The best ones come from something in the answers
 * that a good coach would bring up without being told to: a pain, two answers that pull against each other, a
 * plan that usually goes wrong. The app finds them, so they are always true, and the AI turns them into a
 * conversation.
 *
 * @param fields what the answer fills in.
 * @param topic a few words for the person, before the chat.
 * @param note what the AI should know and find out.
 * @param opener how to bring it up when there is no AI to put it in words.
 * @param replies likely answers to tap, each of them enough to fill in every one of [fields].
 * @param again whether it was asked already and the answer was not one.
 */
class Hunch(
    val fields: List<Field<*>>, val topic: String, val note: String, val opener: String, val replies: List<String> = emptyList(), val again: Boolean = false,
)

/**
 * Everything left to ask, in order. What the person already said or turned down is not here, so the
 * conversation is over when this is empty. Choosing is done here and not by the AI: it takes no time, and it
 * never goes around in circles.
 *
 * @param asked the ids of what came up already. If it is still open the answer was not understood, so it goes
 * first, by itself.
 * @param aside the ids of what is left for the end.
 * @param back whether this is the end, when those come back.
 */
fun plan(profile: Profile, asked: Set<String> = emptySet(), aside: Set<String> = emptySet(), back: Boolean = false): List<Hunch> {
    val (again, open) = profile.missing().filter { it.id !in aside }.partition { it.id in asked }
    val left = open.toMutableList()
    val led = mutableListOf<Hunch>()
    for (find in listOf(::pain, ::pause, ::dislike, ::eager, ::why, ::sleep, ::stuck, ::worked)) {
        val hunch = find(profile, left) ?: continue
        led += hunch
        left -= hunch.fields.toSet()
    }
    while (left.isNotEmpty()) {
        val field = left.first()
        val pair = Pairs.find { field in it.fields && left.containsAll(it.fields) }
        led += pair ?: Hunch(listOf(field), field.label, field.question, field.question, Replies[field].orEmpty())
        left -= (pair?.fields ?: listOf(field)).toSet()
    }
    // One good question to open with, and then what a workout cannot do without.
    val opening = if (asked.isEmpty()) 1 else 0
    val rest = led.drop(opening).sortedBy { hunch -> hunch.fields.none { it.essential } }
    return again.map { field ->
        val replies = pain(profile, listOf(field))?.replies ?: Replies[field].orEmpty()
        Hunch(listOf(field), field.label, field.question, "${if (back) "Voltando numa que ficou" else "Deixa eu perguntar de outro jeito"}. ${field.question}", replies, again = true)
    } + led.take(opening) + rest
}

/** Things that take one breath to answer together. A bare "no" has to make sense for both. */
private val Pairs = listOf(
    Hunch(listOf(Fields.Experience, Fields.Paused), "Teu tempo de treino", "Há quanto tempo treina somando tudo, e se está treinando agora ou parou.", "Há quanto tempo tu treina, e tá treinando agora?"),
    Hunch(
        listOf(Fields.Clear, Fields.Surgeries), "Médico e cirurgias", "Se algum médico já viu a dor que ela marcou e liberou o treino, e se já fez alguma cirurgia.",
        "Algum médico já viu isso? E cirurgia, tu já fez alguma?", listOf("Médico liberou, sem cirurgia", "Nenhum dos dois"),
    ),
    Hunch(
        listOf(Fields.Avoids, Fields.Surgeries), "O que teu corpo não curte", "Se evita algum movimento, por dor ou medo, e se já fez alguma cirurgia.",
        "Tem algum movimento que tu evita, ou alguma cirurgia que eu precise saber?", listOf("Nenhum dos dois"),
    ),
    Hunch(listOf(Fields.Minutes, Fields.Time), "Teu horário", "Quanto tempo tem por treino e em que parte do dia treina.", "Que horas tu treina, e quanto tempo tu tem?", listOf("De noite, 1 hora", "Bem cedo, 45 minutos")),
    Hunch(
        listOf(Fields.HowMuch, Fields.HowHeavy), "Teu jeito de treinar", "Se gosta de poucas ou muitas séries, e de carga pesada com poucas repetições ou leve com muitas.",
        "Tu gosta de poucas séries bem pesadas, ou de bastante série com menos carga?", listOf("Poucas e pesadas", "Bastante, mais leve", "Tanto faz"),
    ),
    Hunch(listOf(Fields.Loves, Fields.Hates), "O que tu curte treinar", "Que exercício ama e qual odeia.", "Que exercício tu ama fazer, e qual tu odeia?", listOf("Curto todos")),
    Hunch(listOf(Fields.Allergies, Fields.WillNotEat), "O que tu não come", "Se tem alergia ou restrição, e o que não come por gosto.", "Tem alergia ou alguma comida que tu não come?", listOf("Como de tudo", "Não como carne")),
    Hunch(listOf(Fields.Meals, Fields.Cooking), "Tua comida", "Quantas vezes come por dia e se cozinha.", "Quantas vezes tu come por dia, e tu cozinha?", listOf("4 vezes, e cozinho", "3 vezes, não cozinho")),
)

/** Likely answers to the questions that have no control. */
private val Replies = mapOf<Field<*>, List<String>>(
    Fields.WhyNow to listOf("Por saúde", "Quero me sentir melhor", "Quero mudar meu corpo"),
    Fields.QuitBefore to listOf("Falta de tempo", "Perdi a vontade", "Nunca larguei"),
    Fields.Avoids to listOf("Nenhum", "Agachamento", "Acima da cabeça"),
    Fields.Surgeries to listOf("Nenhuma", "No joelho", "Na barriga"),
    Fields.Sports to listOf("Nenhum", "Futebol", "Corrida"),
    Fields.WillNotEat to listOf("Como de tudo", "Peixe", "Verdura"),
    Fields.Worked to listOf("Treinar mais pesado", "Ter constância", "Nada em especial"),
    Fields.DidNotWork to listOf("Treino longo demais", "Treinar sem plano", "Nada em especial"),
    Fields.Loves to listOf("Supino", "Agachamento", "Nenhum em especial"),
    Fields.Hates to listOf("Agachamento", "Abdominal", "Nenhum"),
    Fields.Allergies to listOf("Nenhuma", "Lactose", "Sou vegetariano"),
    Fields.Injuries to listOf("Nenhuma", "Ombro", "Joelho"),
)

private fun pain(profile: Profile, open: List<Field<*>>): Hunch? {
    if (Fields.Avoids !in open) return null
    // Only a place whose pain nobody has explained yet: the screen knows how much it hurts, but not when.
    val (where, details) = profile[Fields.Injuries].orEmpty().map(::placeAndDetail).groupBy({ it.first }, { it.second }).entries
        .find { (_, details) -> details.all { it.isEmpty() || Ache.entries.any { ache -> ache.words == it } } } ?: return null
    val pain = listOf(where, details.first()).filter(String::isNotEmpty).joinToString(", ")
    val place = where.replaceFirstChar { it.lowercase(Portuguese) }
    return Hunch(
        listOf(Fields.Avoids), "Quando dói: $place",
        "Já sabe da dor ($pain). Falta em que movimento dói. A resposta vai em avoids e também completa injuries.",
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

private fun pause(profile: Profile, open: List<Field<*>>): Hunch? {
    val paused = profile[Fields.Paused] ?: return null
    if (paused < 3 || Fields.QuitBefore !in open) return null
    val time = months(paused.toInt())
    val both = Fields.WhyNow in open
    return Hunch(
        listOfNotNull(Fields.QuitBefore, Fields.WhyNow.takeIf { both }), "O que te fez parar",
        "Já sabe que parou de treinar faz $time. Falta o que fez parar, pra não acontecer de novo" + if (both) ", e por que quer voltar agora." else ".",
        "Faz $time que tu parou. O que te fez parar" + if (both) ", e o que te trouxe de volta?" else "?",
        if (both) listOf("Faltou tempo, volto por saúde", "Enjoei, mas sinto falta") else listOf("Falta de tempo", "Enjoei", "Me machuquei"),
    )
}

/** Wants a muscle to grow and hates the exercise that grows it. */
private fun dislike(profile: Profile, open: List<Field<*>>): Hunch? {
    if (Fields.Avoids !in open) return null
    val focus = profile[Fields.Priority].orEmpty()
    val (muscle, exercise) = focus.firstNotNullOfOrNull { muscle ->
        profile[Fields.Hates].orEmpty().find { it in Builders[muscle].orEmpty() }?.let { muscle to it }
    } ?: return null
    val name = muscle.label.lowercase(Portuguese)
    return Hunch(
        listOf(Fields.Avoids), "$exercise: dor ou chatice?",
        "Já sabe que quer focar em $name e odeia ${exercise.lowercase(Portuguese)}. Falta se é dor, medo ou só chatice. Se for só chatice, avoids é [].",
        "Tu quer focar em $name, mas odeia ${exercise.lowercase(Portuguese)}. É dor ou é chato mesmo?", listOf("É chato mesmo", "Me dói", "Tenho medo"),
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

private fun eager(profile: Profile, open: List<Field<*>>): Hunch? {
    val times = profile[Fields.TimesPerWeek] ?: return null
    val months = profile[Fields.Experience] ?: return null
    if (times < 5 || months >= 6 || Fields.QuitBefore !in open) return null
    return Hunch(
        listOf(Fields.QuitBefore), "Manter ${times.toInt()} treinos na semana",
        "Já sabe que está começando e quer ${times.toInt()} treinos por semana, o que muita gente larga. Falta o que já fez desistir de algo assim.",
        "${times.toInt()} treinos por semana logo no começo é bastante. O que já te fez largar algo assim?",
        listOf("Falta de tempo", "Perdi a vontade", "Nunca larguei"),
    )
}

private fun why(profile: Profile, open: List<Field<*>>): Hunch? {
    if (Fields.WhyNow !in open) return null
    val trained = (profile[Fields.Experience] ?: 0.0) > 0
    val both = Fields.QuitBefore in open
    return Hunch(
        listOfNotNull(Fields.WhyNow, Fields.QuitBefore.takeIf { both }), "O que te trouxe pra cá",
        "Falta por que quer isso justo agora: o que aconteceu, e não a meta, que já se sabe." + if (both) " E o que já fez largar ${if (trained) "o treino" else "academia ou algo assim"} outras vezes." else "",
        when {
            both && trained -> "Me conta: o que te trouxe pra cá agora, e o que já te fez largar o treino antes?"
            both -> "Me conta: o que te fez querer começar agora, e o que já te fez largar algo assim antes?"
            trained -> "Me conta: o que te trouxe pra cá agora?"
            else -> "Me conta: o que te fez querer começar agora?"
        },
        if (both) listOf("Saúde, e nunca larguei", "Mudar o corpo, faltava tempo") else Replies.getValue(Fields.WhyNow),
    )
}

private fun sleep(profile: Profile, open: List<Field<*>>): Hunch? {
    val hours = profile[Fields.Sleep] ?: return null
    if (hours > 6 || Fields.Sports !in open) return null
    val time = Fields.Sleep.kind.say(hours)
    return Hunch(
        listOf(Fields.Sports), "Teu descanso", "Já sabe que dorme só $time. Falta se faz outro esporte, que cansa junto com o treino.",
        "Tu dorme $time. Além da academia, tu faz algum esporte que também te cansa?", Replies.getValue(Fields.Sports),
    )
}

private fun stuck(profile: Profile, open: List<Field<*>>): Hunch? {
    if ((profile[Fields.Experience] ?: 0.0) < 24 || Fields.DidNotWork !in open) return null
    val bench = profile[Fields.CurrentLifts]?.find { it.exercise == BigLift.BenchPress } ?: return null
    val weight = profile[Fields.Weight] ?: return null
    if (Goal.GetStronger !in profile[Fields.Goals].orEmpty() || bench.kg > weight * if (profile[Fields.SexField] == Sex.Female) 0.45 else 0.8) return null
    return Hunch(
        listOf(Fields.DidNotWork), "O que travou tua carga",
        "Já sabe que treina há bastante tempo, quer ficar mais forte e a carga podia render mais. Falta o que travou. Não julga as cargas.",
        "Tu já tem estrada e quer mais força. O que travou tua carga até agora?", listOf("Nunca segui um plano", "Falta de constância", "Medo de me machucar"),
    )
}

private fun worked(profile: Profile, open: List<Field<*>>): Hunch? {
    if (Fields.Worked !in open) return null
    val months = profile[Fields.Experience]?.takeIf { it >= 12 }
    val both = Fields.DidNotWork in open
    val since = months?.let { "Com ${Fields.Experience.kind.say(it)} de treino, o" } ?: "O"
    return Hunch(
        listOfNotNull(Fields.Worked, Fields.DidNotWork.takeIf { both }), "O que já deu certo contigo",
        "Falta o que mais deu resultado nos treinos dela" + if (both) ", e o que não rendeu." else ".",
        "$since que mais te deu resultado" + if (both) ", e o que não rendeu?" else "?",
        if (both) listOf("Constância sim, treino longo não", "Nada em especial") else Replies.getValue(Fields.Worked),
    )
}
