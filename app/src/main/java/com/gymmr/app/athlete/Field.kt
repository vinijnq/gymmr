package com.gymmr.app.athlete

import com.gymmr.app.home.formatted
import com.gymmr.app.home.kilos

enum class Topic(val label: String) {
    Goal("Meta"), Body("Corpo"), Week("Semana"), Experience("Experiência"), Limits("Limites"),
    Routine("Rotina"), Strength("Força"), Taste("Gosto"), Food("Comida"), Health("Saúde"), Mind("Cabeça"),
}

/**
 * One thing to know about somebody. The whole app hangs off this list: what is stored, what the AI may
 * fill in, what gets validated, which control asks for it and how the summary shows it.
 *
 * @param id what it is called in storage and for the AI. Never change it.
 * @param question how the app asks when the AI is not around.
 * @param guide what the AI should know about it, beyond the label.
 * @param essential whether a workout can be put together without it.
 * @param noAnswer how to say that there is none, or that they do not know, where [kind] has no value for it. Skipping the field then is an answer.
 */
class Field<T : Any>(
    val id: String,
    val topic: Topic,
    val label: String,
    val kind: Kind<T>,
    val question: String,
    val guide: String = "",
    val essential: Boolean = false,
    val noAnswer: String? = null,
)

enum class Goal(override val label: String, val means: String) : Option {
    LoseFat("Perder gordura", "Baixar o peso sem perder força"),
    GainMuscle("Ganhar massa", "Crescer e encher a camiseta"),
    GetStronger("Ficar mais forte", "Colocar mais carga na barra"),
    FeelGood("Ter mais saúde", "Disposição, postura e fôlego"),
}

enum class Sex(override val label: String) : Option { Female("Mulher"), Male("Homem"), Unsaid("Prefiro não dizer") }

enum class Split(override val label: String) : Option {
    None("Nunca segui divisão"), FullBody("Corpo todo"), UpperLower("Superior e inferior"), PushPullLegs("Empurrar, puxar, perna"),
    AB("AB"), ABC("ABC"), ABCD("ABCD"), ABCDE("ABCDE"),
}

/** How many sets somebody likes to do. The server reads the names, see `server/src/planner.ts`. */
enum class Volume(override val label: String, val means: String) : Option {
    Low("Poucas", "Menos séries, todas bem puxadas."),
    Medium("Na média", "O tanto que a tua meta pedir."),
    High("Muitas", "Mais séries e mais exercícios."),
}

/** Whether they would rather lift more or lift it more times. The server reads these names too. */
enum class RepStyle(override val label: String, val means: String) : Option {
    Light("Leve", "Carga menor, de 12 a 20 repetições."),
    Mixed("Média", "Um pouco de cada, de 6 a 12 repetições."),
    Heavy("Pesada", "Carga lá em cima, de 4 a 6 repetições."),
}

enum class TimeOfDay(override val label: String) : Option {
    EarlyMorning("Bem cedo"), Morning("De manhã"), Midday("Na hora do almoço"), Afternoon("De tarde"), Night("De noite"), Varies("Varia"),
}

enum class Job(override val label: String) : Option {
    Sitting("Mais sentado"), Mixed("Um pouco de cada"), Standing("Mais em pé"), Heavy("Trabalho pesado"),
}

enum class Clearance(override val label: String) : Option {
    Cleared("Liberado"), WithLimits("Liberado com restrição"), NotChecked("Não passou por médico"), NeedsDoctor("Precisa passar no médico"),
}

/** What can be trained on its own. Names are stored, and each one is a group of pieces on the figure (see body/Body.kt). */
enum class Muscle(override val label: String) : Option {
    Chest("Peito"), Back("Costas"), Shoulders("Ombros"), Biceps("Bíceps"), Triceps("Tríceps"), Abs("Abdômen"),
    Glutes("Glúteos"), Quads("Quadríceps"), Hamstrings("Posterior"), Calves("Panturrilha"),
    Traps("Trapézio"), Forearms("Antebraço"), Obliques("Oblíquos"), LowerBack("Lombar"), Adductors("Adutores"),
}

enum class Cooks(override val label: String) : Option { Always("Cozinha sempre"), Sometimes("Cozinha às vezes"), Never("Não cozinha") }
enum class Budget(override val label: String) : Option { Tight("Gastar pouco"), Medium("Gastar o normal"), Free("Pode gastar mais") }
enum class Pregnancy(override val label: String) : Option { No("Não"), Pregnant("Gravidez"), Breastfeeding("Amamentando") }

/** Only what changes a diet. [None] is an answer, and never comes with another. */
enum class Condition(override val label: String) : Option {
    None("Nenhuma"), Kidneys("Rins"), Diabetes("Diabetes"), Heart("Coração"), Liver("Fígado"), Gut("Intestino"), Bariatric("Bariátrica"), Gout("Gota"),
}
enum class Medicine(override val label: String) : Option {
    None("Nenhum"), Insulin("Insulina"), GlucosePill("Comprimido pra diabetes"), WeightLoss("Pra emagrecer"), BloodThinner("Anticoagulante"), Lithium("Lítio"),
}
enum class Eating(override val label: String) : Option { Fine("Tranquila"), Guilt("Às vezes com culpa"), Disorder("Tenho ou já tive transtorno") }
enum class DietCare(override val label: String) : Option { Cleared("Sim, liberou"), NotYet("Ainda não") }

enum class Tone(override val label: String) : Option { Hard("Puxa forte"), Calm("Vai na calma") }

object Fields {
    // Quick to tap, so they come before the chat.
    val Goals = Field("goals", Topic.Goal, "Meta", Choices(Goal.entries, max = 2), "Qual é a tua meta?", "A primeira é a principal.", essential = true)
    val Age = Field("age", Topic.Body, "Idade", Number(16.0..90.0, 1.0, start = 25.0) { "${it.toInt()} anos" }, "Quantos anos tu tem?", essential = true)
    val SexField = Field("sex", Topic.Body, "Sexo", Choice(Sex.entries), "Qual o teu sexo? Entra na conta das calorias.", essential = true)
    val Weight = Field("weightKg", Topic.Body, "Peso", Number(35.0..250.0, 0.5, start = 75.0, say = ::kilos), "Quanto tu pesa?", essential = true)
    val Height = Field("heightCm", Topic.Body, "Altura", Number(130.0..220.0, 1.0, start = 170.0) { "${(it / 100).formatted()}\u00A0m" }, "Qual a tua altura?", essential = true)
    val Days = Field("days", Topic.Week, "Dias", Week, "Em que dias dá pra treinar?", essential = true)
    val TimesPerWeek = Field(
        "timesPerWeek", Topic.Week, "Treinos por semana",
        Number(1.0..7.0, 1.0, presets = (1..7).map { it.toDouble() }) { if (it == 1.0) "1 vez" else "${it.toInt()} vezes" },
        "Quantas vezes por semana tu quer treinar?", essential = true,
    )

    // Everything from here on is what the chat is for, in the order it matters.
    val Experience = Field(
        "trainingMonths", Topic.Experience, "Tempo de treino",
        Number(0.0..720.0, 1.0, presets = listOf(0.0, 3.0, 6.0, 12.0, 24.0, 36.0, 60.0, 120.0)) { if (it == 0.0) "Nunca treinou" else months(it.toInt()) },
        "Há quanto tempo tu treina, somando tudo?", "Total de meses de musculação na vida. 0 se nunca treinou.", essential = true,
    )
    val Paused = Field(
        "pausedMonths", Topic.Experience, "Ritmo",
        Number(0.0..720.0, 1.0, presets = listOf(0.0, 1.0, 3.0, 6.0, 12.0, 24.0)) { if (it == 0.0) "Treinando agora" else "Parado há ${months(it.toInt())}" },
        "Tá treinando agora ou faz tempo que parou?", "Meses parado até hoje. 0 se está treinando.", essential = true,
    )
    val Injuries = Field(
        "injuries", Topic.Limits, "Lesões e dores", Words("Nenhuma"), "Tem alguma lesão ou dor? Onde, e quando aparece?",
        "Uma por item, com o lugar e quando dói. Lista vazia se disse que não tem.", essential = true,
    )
    val Clear = Field(
        "clearance", Topic.Limits, "Liberação médica", Choice(Clearance.entries), "Algum médico já te liberou pra treinar?",
        "Pergunta se tiver lesão, cirurgia, dor ou doença. NeedsDoctor se algo que contou pede médico antes.",
        essential = true,
    )
    val Avoids = Field(
        "avoids", Topic.Limits, "Movimentos que evita", Words("Nenhum"), "Tem algum movimento que tu evita?",
        "Movimentos evitados por dor, medo ou ordem médica.", essential = true,
    )
    val Surgeries = Field("surgeries", Topic.Limits, "Cirurgias", Words("Nenhuma"), "Já fez alguma cirurgia que mexe com o treino?", "Com o ano, se souber.")
    val Minutes = Field(
        "minutes", Topic.Routine, "Tempo por treino",
        Number(15.0..180.0, 5.0, presets = listOf(30.0, 45.0, 60.0, 75.0, 90.0)) { "${it.toInt()} minutos" },
        "Quanto tempo tu tem por treino?", essential = true,
    )
    val Time = Field("timeOfDay", Topic.Routine, "Horário", Choice(TimeOfDay.entries), "Que horas tu costuma treinar?", essential = true)
    val CurrentLifts = Field(
        "lifts", Topic.Strength, "Cargas de hoje", Lifts, "Quanto tu levanta hoje? Põe só o que souber.",
        "Só quando disser carga e repetições. Não pergunta pra quem nunca treinou.", essential = true, noAnswer = "Não sei minhas cargas",
    )
    val PastSplit = Field("split", Topic.Experience, "Divisão que já fez", Choice(Split.entries), "Que divisão de treino tu já seguiu?")
    val Worked = Field("worked", Topic.Experience, "O que funcionou", Words("Nada em especial"), "O que já deu certo nos teus treinos?")
    val DidNotWork = Field("didNotWork", Topic.Experience, "O que não funcionou", Words("Nada em especial"), "E o que não deu certo?")
    val HowMuch = Field(
        "volume", Topic.Taste, "Séries que prefere", Choice(Volume.entries), "Tu gosta de treino com poucas ou muitas séries?",
        "Low é pouca série bem puxada, High é bastante série. Disse que tanto faz é Medium.",
    )
    val HowHeavy = Field(
        "repStyle", Topic.Taste, "Carga que prefere", Choice(RepStyle.entries), "Tu prefere carga pesada com poucas repetições, ou leve com muitas?",
        "Heavy é carga alta e pouca repetição, Light é o contrário. Disse que tanto faz é Mixed. É gosto de agora, não o que já fez.",
    )
    val Loves = Field("loves", Topic.Taste, "Exercícios que ama", Words("Nenhum em especial"), "Que exercício tu ama fazer?")
    val Hates = Field("hates", Topic.Taste, "Exercícios que odeia", Words("Nenhum"), "E qual tu odeia?")
    val Priority = Field("priorityMuscles", Topic.Taste, "Prioridade", Choices(Muscle.entries, max = 5), "Que músculo tu quer priorizar? Escolhe até cinco.", noAnswer = "Treinar tudo igual")
    val TargetWeight = Field(
        "targetWeightKg", Topic.Goal, "Peso que quer", Number(35.0..250.0, 0.5, start = 75.0, say = ::kilos), "Tem um peso em mente?",
        "Só um peso saudável pra altura.", noAnswer = "Sem peso em mente",
    )
    val TargetDate = Field("targetMonth", Topic.Goal, "Prazo", Deadline(), "Até quando tu quer chegar lá?", noAnswer = "Sem prazo")
    val Work = Field("job", Topic.Routine, "Trabalho", Choice(Job.entries), "No trabalho, tu fica mais sentado ou em pé?")
    val Sleep = Field(
        "sleepHours", Topic.Routine, "Sono", Number(3.0..12.0, 0.5, presets = listOf(5.0, 6.0, 7.0, 8.0, 9.0), say = ::hours),
        "Quantas horas tu dorme por noite?",
    )
    val Sports = Field("sports", Topic.Routine, "Outros esportes", Words("Nenhum"), "Faz algum outro esporte?", "Com quantas vezes por semana, se souber.")
    val Meals = Field(
        "mealsPerDay", Topic.Food, "Refeições por dia", Number(1.0..8.0, 1.0, presets = listOf(2.0, 3.0, 4.0, 5.0, 6.0)) { "${it.toInt()}" },
        "Quantas vezes tu come por dia?",
    )
    val Allergies = Field("allergies", Topic.Food, "Alergia e restrição", Words("Nenhuma"), "Tem alergia ou restrição com comida?", "Inclui vegetariano, vegano, lactose e glúten.")
    val WillNotEat = Field("willNotEat", Topic.Food, "O que não come", Words("Come de tudo"), "Tem comida que tu não come de jeito nenhum?")
    val Cooking = Field("cooks", Topic.Food, "Cozinha", Choice(Cooks.entries), "Tu cozinha?")
    val FoodBudget = Field("foodBudget", Topic.Food, "Gasto com comida", Choice(Budget.entries), "Quanto dá pra gastar com comida?")
    val WhyNow = Field("whyNow", Topic.Mind, "Por que agora", Note, "Por que começar agora?", "O motivo, em uma frase curta, nas palavras da pessoa.")
    val QuitBefore = Field("quitBefore", Topic.Mind, "O que já fez desistir", Words("Nunca desistiu"), "O que já te fez parar outras vezes?")
    val CoachTone = Field("tone", Topic.Mind, "Tom do treinador", Choice(Tone.entries), "Tu prefere que eu puxe forte ou vá na calma?")

    // Asked right before the first diet and not a moment sooner. The server reads the names, see `server/src/health.ts`.
    val Pregnant = Field("pregnancy", Topic.Health, "Gravidez ou amamentação", Choice(Pregnancy.entries), "Tá grávida ou amamentando?", "Só se ela disse.")
    val Conditions = Field("conditions", Topic.Health, "Doença", Choices(Condition.entries, max = Condition.entries.size), "Tem alguma destas?", "Só se ela disse. None se disse que não tem nenhuma.")
    val Medicines = Field("medicines", Topic.Health, "Remédio", Choices(Medicine.entries, max = Medicine.entries.size), "Usa algum destes remédios?", "Só se ela disse. None se disse que não usa nenhum.")
    val EatingField = Field("eating", Topic.Health, "Relação com comida", Choice(Eating.entries), "Como é tua relação com comida?", "Só se ela disse. Disorder pra transtorno alimentar de agora ou do passado.")
    val HealthNote = Field("healthNote", Topic.Health, "Outra coisa de saúde", Note, "Tem outra coisa que muda o que tu come?", "Outra doença ou remédio, em uma frase curta.")
    val DietCleared = Field("dietCleared", Topic.Health, "Liberação pra dieta", Choice(DietCare.entries), "Quem te acompanha liberou fazer dieta?", "Só se ela disse que médico ou nutricionista liberou a dieta.")

    val Quick: List<Field<*>> = listOf(Goals, Age, SexField, Weight, Height, Days, TimesPerWeek)
    val Chat: List<Field<*>> = listOf(
        Experience, Paused, Injuries, Avoids, Minutes, Time, CurrentLifts, CoachTone,
        Clear, Priority, TargetWeight, TargetDate, Surgeries, HowMuch, HowHeavy, Loves, Hates, Work, Sleep, Sports,
        Allergies, Meals, WillNotEat, Cooking, FoodBudget, WhyNow, QuitBefore, PastSplit, Worked, DidNotWork,
    )
    val Health: List<Field<*>> = listOf(Pregnant, Conditions, Medicines, EatingField, HealthNote, DietCleared)

    /** What somebody who is better off without numbers does not get to see, nor the AI that talks to them. */
    val Numbers: List<Field<*>> = listOf(Weight, TargetWeight)

    /** What the app asks everybody. */
    val Asked = Quick + Chat
    val All = Asked + Health
    private val byId = All.associateBy { it.id }

    operator fun get(id: String?): Field<*>? = byId[id]
}
