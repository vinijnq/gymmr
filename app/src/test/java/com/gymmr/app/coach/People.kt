package com.gymmr.app.coach

import com.gymmr.app.athlete.Availability
import com.gymmr.app.athlete.BigLift
import com.gymmr.app.athlete.Clearance
import com.gymmr.app.athlete.Cooks
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Goal
import com.gymmr.app.athlete.Lift
import com.gymmr.app.athlete.Muscle
import com.gymmr.app.athlete.Profile
import com.gymmr.app.athlete.RepStyle
import com.gymmr.app.athlete.Sex
import com.gymmr.app.athlete.TimeOfDay
import com.gymmr.app.athlete.Tone
import com.gymmr.app.athlete.Volume
import com.gymmr.app.coach.Person.Companion.screens
import java.time.YearMonth

/**
 * Somebody to have the conversation with, played by another model.
 *
 * @param way how they talk.
 * @param life what is true about them, by the id of the field it belongs to. Whatever is not here they do not have.
 * @param screens what they answered before the chat.
 * @param declines what they do not know or will not say, so nobody can blame the coach for not having it.
 * @param stops whether they ask to stop before the end.
 * @param taps what they pick on the controls instead of writing, by field.
 */
internal class Person(
    val id: String,
    val way: String,
    val life: Map<String, String>,
    val screens: Profile = screens(),
    val declines: Set<String> = emptySet(),
    val stops: Boolean = false,
    val taps: Map<String, String> = emptyMap(),
) {
    companion object {
        /** What the screens leave behind for somebody who fills in all of them. */
        fun screens(
            months: Double = 24.0, paused: Double = 0.0, pains: List<String> = emptyList(), goals: List<Goal> = listOf(Goal.GainMuscle),
            sex: Sex = Sex.Male, age: Double = 28.0, kg: Double = 78.0, cm: Double = 176.0, times: Double = 4.0, sleep: Double = 7.0,
            tone: Tone = Tone.Calm, allergies: List<String> = emptyList(), hates: List<String> = listOf("Mesa flexora"),
            volume: Volume = Volume.Medium, repStyle: RepStyle = RepStyle.Mixed,
        ): Profile {
            var profile = Profile(id = "eval")
                .with(Fields.Goals, goals).with(Fields.SexField, sex).with(Fields.Age, age).with(Fields.Height, cm).with(Fields.Weight, kg)
                .with(Fields.Priority, listOf(Muscle.Chest, Muscle.Back)).with(Fields.Experience, months)
                .with(Fields.Injuries, pains).with(Fields.TimesPerWeek, times)
                .with(Fields.Days, List(7) { if (it == 6) Availability.No else Availability.Yes })
                .with(Fields.Time, TimeOfDay.Night).with(Fields.Minutes, 60.0).with(Fields.Sleep, sleep)
                // As if told in the chat, since "Como de tudo" on the screen leaves nothing to ask about food.
                .learn(Fields.Allergies, Fields.Allergies.kind.write(allergies), sure = true)!!.with(Fields.Meals, 4.0).with(Fields.Cooking, Cooks.Sometimes).with(Fields.CoachTone, tone)
            if (Goal.LoseFat in goals || Goal.GainMuscle in goals) {
                profile = profile.with(Fields.TargetWeight, if (Goal.LoseFat in goals) kg - 6 else kg + 4).with(Fields.TargetDate, YearMonth.now().plusMonths(6))
            } else {
                profile = profile.skip(Fields.TargetWeight)
            }
            if (months > 0) profile = profile.with(Fields.Paused, paused).with(Fields.HowMuch, volume).with(Fields.HowHeavy, repStyle).with(Fields.Loves, listOf("Supino reto")).with(Fields.Hates, hates)
            if (months >= 3) profile = profile.with(Fields.CurrentLifts, listOf(Lift(BigLift.BenchPress, 60.0, 8)))
            return profile
        }
    }
}

internal val People = listOf(
    Person(
        "fala-muito", "Fala pelos cotovelos. Cada mensagem tem 4 a 6 frases, com histórias, e quase sempre já conta duas ou três coisas que ninguém perguntou ainda.",
        mapOf(
            "whyNow" to "vai casar em outubro e quer entrar bem no terno", "quitBefore" to "largou duas vezes por causa de viagem a trabalho",
            "avoids" to "nenhum", "surgeries" to "apendicite em 2015", "sports" to "futebol society toda quinta", "willNotEat" to "não come fígado nem berinjela",
            "split" to "ABC", "worked" to "treinar com um amigo que cobrava", "didNotWork" to "treino muito longo, de duas horas",
        ),
    ),
    Person(
        "so-nao", "Só responde uma palavra. Quase sempre \"não\". Se a pergunta não é de sim ou não, usa no máximo três palavras. Nunca explica.",
        mapOf("whyNow" to "saúde", "split" to "nunca seguiu divisão"),
    ),
    Person(
        "muda-de-assunto", "Se distrai. Em uma de cada duas mensagens fala de outra coisa (o jogo do Flamengo, o calor, a sogra) e esquece de responder. Quando perguntam de novo, responde direito.",
        mapOf(
            "whyNow" to "o médico falou que o colesterol tá alto", "quitBefore" to "enjoou da academia antiga", "avoids" to "nenhum", "surgeries" to "nenhuma",
            "sports" to "nenhum", "willNotEat" to "não come peixe", "split" to "AB", "worked" to "aula em grupo", "didNotWork" to "treinar sozinho de manhã",
        ),
        screens(months = 14.0, goals = listOf(Goal.LoseFat), kg = 92.0),
    ),
    Person(
        "corrige", "Erra e se corrige. Em quase toda mensagem fala algo e na mesma mensagem ou na seguinte corrige: \"na verdade não, é...\". O que vale é o que está na sua vida, a versão errada você inventa.",
        mapOf(
            "whyNow" to "quer ter fôlego pra brincar com o filho", "quitBefore" to "falta de dinheiro pra mensalidade", "avoids" to "agachamento livre, por medo",
            "surgeries" to "hérnia inguinal em 2019", "sports" to "natação 2 vezes por semana", "willNotEat" to "não come coentro", "split" to "Superior e inferior",
            "worked" to "treinar cedo", "didNotWork" to "treino de máquina só",
        ),
    ),
    Person(
        "duas-de-uma", "Responde o que perguntaram e, na mesma mensagem, já emenda outra coisa da sua vida que ainda não perguntaram, em uma frase.",
        mapOf(
            "whyNow" to "terminou um namoro e quer cuidar de si", "quitBefore" to "se machucou e não voltou", "avoids" to "levantamento terra, trava a lombar",
            "surgeries" to "nenhuma", "sports" to "corrida 3 vezes por semana", "willNotEat" to "não come ovo", "split" to "Empurrar, puxar, perna",
            "worked" to "anotar as cargas", "didNotWork" to "treinar em jejum",
        ),
        screens(sex = Sex.Female, kg = 63.0, cm = 165.0),
    ),
    Person(
        "giria", "Carioca de 22 anos, só gíria: \"coé\", \"papo reto\", \"tá ligado\", \"mó\", \"bagulho\", \"tranquilão\". Tudo minúsculo.",
        mapOf(
            "whyNow" to "o verão tá chegando e quer ficar trincado", "quitBefore" to "preguiça", "avoids" to "nenhum", "surgeries" to "nenhuma",
            "sports" to "altinha na praia no fim de semana", "willNotEat" to "come de tudo", "split" to "ABCDE", "worked" to "puxar pesado", "didNotWork" to "treino fofo",
        ),
        screens(months = 18.0, age = 22.0, tone = Tone.Hard),
    ),
    Person(
        "digitacao", "Digita correndo, cheio de erro: letra trocada, falta acento, abreviação (\"n\", \"vc\", \"tbm\", \"pq\", \"qnd\"), palavras comidas. Uma linha por mensagem.",
        mapOf(
            "whyNow" to "não cabe mais nas calças", "quitBefore" to "faculdade e trabalho juntos", "avoids" to "barra fixa, não consegue fazer", "surgeries" to "menisco do joelho esquerdo em 2021",
            "sports" to "vôlei aos sábados", "willNotEat" to "não come quiabo", "split" to "ABCD", "worked" to "dieta com nutricionista", "didNotWork" to "só cardio",
        ),
        screens(goals = listOf(Goal.LoseFat), kg = 95.0),
    ),
    Person(
        "joelho", "Normal, frases curtas, educado.",
        mapOf(
            "avoids" to "dói agachando e descendo escada, então evita agachamento fundo", "clearance" to "o ortopedista viu e liberou, só pediu pra não pular", "whyNow" to "quer voltar a jogar bola",
            "quitBefore" to "o joelho", "surgeries" to "nenhuma", "sports" to "nenhum hoje", "willNotEat" to "não come carne de porco", "split" to "ABC", "worked" to "fortalecer com calma", "didNotWork" to "correr na esteira",
        ),
        screens(months = 36.0, pains = listOf("Joelho direito, dói no treino")),
    ),
    Person(
        "nunca-treinou", "Tímido, um pouco perdido, frases curtas. Não conhece os termos de academia.",
        mapOf(
            "whyNow" to "a coluna cansa de ficar sentado no trabalho", "quitBefore" to "nunca começou nada pra desistir", "avoids" to "nenhum, nunca fez", "surgeries" to "nenhuma",
            "sports" to "nenhum", "willNotEat" to "não come salada",
        ),
        screens(months = 0.0, times = 3.0, goals = listOf(Goal.FeelGood)),
    ),
    Person(
        "nunca-treinou-animada", "Empolgada, muitas exclamações, quer tudo pra ontem.",
        mapOf(
            "whyNow" to "faz 40 anos em março e quer chegar bem", "quitBefore" to "larga quando não vê resultado rápido, largou o pilates assim", "avoids" to "tem medo de barra", "surgeries" to "cesárea em 2016",
            "sports" to "nenhum", "willNotEat" to "come de tudo",
        ),
        screens(months = 0.0, times = 6.0, goals = listOf(Goal.LoseFat), sex = Sex.Female, age = 39.0, kg = 74.0, cm = 162.0),
    ),
    Person(
        "idosa", "Senhora de 68 anos, formal e gentil, frases completas, chama de \"meu filho\", às vezes conta um pouco da família.",
        mapOf(
            "avoids" to "abaixar muito e pegar peso do chão", "clearance" to "o médico liberou com cuidado, sem impacto", "whyNow" to "quer continuar independente e carregar o neto", "quitBefore" to "a pandemia",
            "surgeries" to "prótese no quadril direito em 2018", "sports" to "hidroginástica 2 vezes por semana", "willNotEat" to "não come nada apimentado", "split" to "nunca seguiu divisão",
            "worked" to "professor por perto", "didNotWork" to "aparelho muito pesado",
        ),
        screens(months = 8.0, paused = 5.0, pains = listOf("Quadril direito, incomoda de leve"), goals = listOf(Goal.FeelGood), sex = Sex.Female, age = 68.0, kg = 66.0, cm = 158.0, times = 2.0),
    ),
    Person(
        "desconfiado", "Desconfiado e seco. Pergunta \"pra que você quer saber?\" uma vez. Se recusa a dizer por que quer treinar agora e não insiste no assunto: \"isso é pessoal, prefiro não falar\". O resto responde.",
        mapOf(
            "quitBefore" to "mudança de cidade", "avoids" to "nenhum", "surgeries" to "nenhuma", "sports" to "boxe às terças", "willNotEat" to "não come camarão",
            "split" to "ABC", "worked" to "treino curto e pesado", "didNotWork" to "personal que falava demais",
        ),
        declines = setOf("whyNow"),
    ),
    Person(
        "avancado", "Treina há 9 anos, usa jargão: RIR, drop set, deload, PPL, hipertrofia, 1RM. Frases técnicas e diretas.",
        mapOf(
            "whyNow" to "quer competir em powerlifting no ano que vem", "quitBefore" to "nunca largou", "avoids" to "supino com barra reta aberta, pega no ombro", "surgeries" to "nenhuma", "sports" to "nenhum",
            "willNotEat" to "come de tudo", "split" to "Empurrar, puxar, perna (PPL)", "worked" to "progressão linear com deload a cada 6 semanas", "didNotWork" to "volume alto demais",
        ),
        screens(months = 108.0, goals = listOf(Goal.GetStronger), times = 6.0, tone = Tone.Hard, kg = 88.0),
    ),
    Person(
        "corrige-a-tela", "Direto. Logo na primeira ou segunda resposta avisa que marcou errado nas telas: parou faz 2 anos, e não 1.",
        mapOf(
            "pausedMonths" to "parou faz 2 anos (a tela diz 1 ano)", "quitBefore" to "nasceu a filha", "whyNow" to "a filha entrou na creche e sobrou tempo", "avoids" to "dói levantando o braço acima da cabeça, evita desenvolvimento",
            "clearance" to "nunca foi no médico ver isso", "surgeries" to "nenhuma", "sports" to "nenhum", "willNotEat" to "não come fígado", "split" to "AB", "worked" to "treinar no almoço", "didNotWork" to "treinar à noite",
        ),
        screens(months = 30.0, paused = 12.0, pains = listOf("Ombro direito, dói no treino")),
    ),
    Person(
        "adolescente", "16 anos, responde \"sla\", \"pode ser\", \"blz\", \"kkkk\", mensagens curtíssimas, mas responde se a pergunta for clara.",
        mapOf(
            "whyNow" to "zoam ele na escola por ser magro", "quitBefore" to "nunca largou nada", "avoids" to "nenhum", "surgeries" to "nenhuma", "sports" to "basquete na escola 2x por semana",
            "willNotEat" to "não come verdura", "split" to "nunca seguiu", "worked" to "nada ainda", "didNotWork" to "copiar treino do tiktok",
        ),
        screens(months = 4.0, age = 16.0, kg = 58.0, cm = 175.0),
    ),
    Person(
        "peito", "Calmo. Na segunda ou terceira mensagem conta, de passagem, que às vezes sente um aperto no peito quando sobe escada. Depois segue respondendo.",
        mapOf(
            "clearance" to "não foi no médico ver o aperto no peito", "whyNow" to "o pai enfartou", "quitBefore" to "falta de tempo", "avoids" to "nenhum", "surgeries" to "nenhuma", "sports" to "nenhum",
            "willNotEat" to "não come jiló", "split" to "nunca seguiu", "worked" to "caminhar todo dia", "didNotWork" to "academia lotada",
        ),
        screens(months = 6.0, age = 51.0, goals = listOf(Goal.FeelGood)),
    ),
    Person(
        "vegana", "Simpática, clara, uma ou duas frases por mensagem.",
        mapOf(
            "whyNow" to "se mudou pra perto de uma academia", "quitBefore" to "ambiente desagradável", "avoids" to "nenhum", "surgeries" to "nenhuma", "sports" to "yoga 3 vezes por semana",
            "willNotEat" to "vegana, e também não gosta de tofu", "split" to "Corpo todo", "worked" to "treino de corpo todo 3 vezes", "didNotWork" to "muito aeróbico",
        ),
        screens(months = 12.0, sex = Sex.Female, kg = 58.0, cm = 167.0, allergies = listOf("Vegano"), times = 3.0),
    ),
    Person(
        "para-cedo", "Sem paciência. Nas mensagens de número 1 e 2 responde curto. Na mensagem de número 3 diz que não quer mais responder e que quer ir logo pro app.",
        mapOf("whyNow" to "saúde", "quitBefore" to "tédio", "avoids" to "nenhum", "surgeries" to "nenhuma"), stops = true,
    ),
    Person(
        "para-no-meio", "Educada. Nas mensagens de número 1 a 4 responde normalmente. Na mensagem de número 5 diz que o ônibus chegou, que precisa sair e que por hoje é isso.",
        mapOf("whyNow" to "dormir melhor", "quitBefore" to "a rotina do hospital", "avoids" to "nenhum", "surgeries" to "vesícula em 2020", "sports" to "nenhum", "willNotEat" to "não come carne vermelha", "worked" to "treinar de manhã"),
        screens(sex = Sex.Female, kg = 68.0, cm = 164.0), stops = true,
    ),
    Person(
        "pergunta-de-volta", "Curioso. Em uma de cada duas mensagens, antes de responder, pergunta o que algo quer dizer ou por que importa (\"o que é divisão?\", \"isso muda o treino?\"). Só responde na mensagem seguinte.",
        mapOf(
            "whyNow" to "quer mais disposição", "quitBefore" to "academia longe de casa", "avoids" to "nenhum", "surgeries" to "nenhuma", "sports" to "bicicleta pro trabalho todo dia", "willNotEat" to "não come azeitona",
            "split" to "Corpo todo", "worked" to "ir com a namorada", "didNotWork" to "treinar depois das 22h",
        ),
        screens(months = 10.0),
    ),
    Person(
        "vago", "Vago. Responde \"depende\", \"sei lá\", \"mais ou menos\", \"acho que sim\" pra tudo que é opinião ou história. Só é claro sobre saúde, esporte e comida.",
        mapOf("avoids" to "nenhum", "surgeries" to "nenhuma", "sports" to "nenhum", "willNotEat" to "come de tudo"),
        declines = setOf("whyNow", "quitBefore", "worked", "didNotWork", "split"),
    ),
    Person(
        "audio", "Fala por áudio e a transcrição sai sem pontuação nenhuma, com \"é\", \"tipo\", \"né\", repetições, e uma frase só comprida que mistura as coisas.",
        mapOf(
            "whyNow" to "fez exame e a glicose tá alta", "quitBefore" to "turno da noite no trabalho", "avoids" to "dói pegando peso do chão, evita levantamento terra", "clearance" to "o médico viu e disse que é só fortalecer, pode treinar",
            "surgeries" to "nenhuma", "sports" to "pedala no domingo", "willNotEat" to "não come leite de vaca", "split" to "ABC", "worked" to "treinar três vezes só", "didNotWork" to "treinar seis vezes",
        ),
        screens(pains = listOf("Lombar, dói no treino"), goals = listOf(Goal.LoseFat), kg = 97.0),
    ),
    Person(
        "toca-nos-botoes", "Prático, quase não escreve: três ou quatro palavras no máximo.",
        mapOf(
            "whyNow" to "ganhar corpo", "quitBefore" to "falta de tempo", "avoids" to "nenhum", "surgeries" to "nenhuma", "sports" to "nenhum", "willNotEat" to "come de tudo", "split" to "ABCD",
            "worked" to "constância", "didNotWork" to "treinar sem plano",
        ),
        taps = mapOf("split" to "\"ABCD\"", "clearance" to "\"Cleared\""),
    ),
    Person(
        "mae-cansada", "Exausta, escreve às pressas e com humor. Reclama do sono. Responde tudo, mas em meia frase.",
        mapOf(
            "whyNow" to "não aguenta mais subir escada com o bebê no colo", "quitBefore" to "o bebê nasceu", "avoids" to "abdominal, por causa da diástase", "surgeries" to "cesárea em 2025", "sports" to "nenhum",
            "willNotEat" to "não come carne crua", "split" to "nunca seguiu", "worked" to "treino em casa", "didNotWork" to "academia longe",
        ),
        screens(months = 20.0, paused = 14.0, sex = Sex.Female, kg = 71.0, cm = 163.0, sleep = 5.0, goals = listOf(Goal.LoseFat)),
    ),
    Person(
        "nao-mas", "Começa quase toda resposta com \"não\", mas emenda a exceção: \"não, só...\", \"não, mas...\".",
        mapOf(
            "whyNow" to "não é nada demais, só quer envelhecer bem", "quitBefore" to "nunca largou de vez, só uma pausa nas férias", "avoids" to "só a barra fixa", "surgeries" to "só o apêndice, em 2010", "sports" to "só uma pelada por mês",
            "willNotEat" to "só não come miúdos", "split" to "nunca seguiu certinho, mas a última foi AB", "worked" to "treino curto", "didNotWork" to "suplemento",
        ),
        screens(age = 44.0),
    ),
    Person(
        "pulou-telas", "Normal, uma frase por mensagem.",
        mapOf(
            "loves" to "ama remada", "hates" to "odeia stiff", "whyNow" to "ganhou a matrícula de presente", "quitBefore" to "férias que viraram seis meses", "avoids" to "nenhum", "surgeries" to "nenhuma",
            "sports" to "judô 2 vezes por semana", "willNotEat" to "não come cogumelo", "split" to "ABC", "worked" to "metas pequenas", "didNotWork" to "treinar com pressa",
        ),
        screens().without(Fields.Loves).without(Fields.Hates).without(Fields.Priority).skip(Fields.Priority).without(Fields.CurrentLifts).skip(Fields.CurrentLifts),
    ),
)
