import app from "../../bank/app.json";
import { EXERCISES } from "./exercises";
import { capital, feminine, kilos, range, time, words } from "./words";

/** Puts the same direction in front of each, in the brackets that S3 Pro reads as how to say it. */
const said = (manner: string, ...texts: string[]) => texts.map((text) => `[${manner}] ${text}`);

const HARD = "energetic, firm";
const CALM = "calm, warm";
const CLEAR = "clear, confident";
const TEACH = "clear, friendly, instructive";
const GLAD = "happy, proud";
const CARE = "calm, caring, slow";

/**
 * Everything the coach may say that is known beforehand, by the moment it is for. Each moment has several ways
 * to say the same thing, for the app to vary. What comes first is recorded first, so the most useful goes on
 * top. Nobody's gender is assumed, and "tu" goes with the verb in the third person, like in the app.
 */
export const GROUPS: Record<string, string[]> = {
  // What is written inside the app itself: samples, the questions of the onboarding, fixed advice.
  app,

  // Starting and ending
  "start.hard": said(HARD,
    "Bora! Hoje o treino é nosso.", "Chegou a hora. Foco total daqui até o fim.", "Celular no bolso e cabeça no treino. Bora!",
    "Hoje tem trabalho. Começa forte.", "Tá na hora de fazer valer. Vamos!", "Sem enrolar. Primeira série te esperando.",
    "Bora buscar mais que na última.", "Entrou aqui, é pra fazer bem feito. Vamos!", "Acorda esse corpo que hoje tem treino!", "Chega de aquecer o banco. Bora treinar!"),
  "start.calm": said(CALM,
    "Oi. Vamos no teu ritmo hoje.", "Que bom que tu veio. Respira e começa com calma.", "Um exercício de cada vez. Eu te acompanho.",
    "Vamos com atenção na técnica. O resto vem.", "Sem pressa. Tu já fez a parte mais difícil, que era vir.", "Solta o ombro, respira fundo e vamos começar.",
    "Hoje é mais um passo. Bora com calma.", "Pronto? Então vamos começar leve.", "Bom te ver de novo por aqui. Vamos lá.", "Presta atenção em como o corpo tá hoje. A gente ajusta."),
  "end.hard": said("excited, proud",
    "Acabou! Treino fechado.", "É isso! Mais um pra conta.", "Fechou! Tu veio e fez.", "Treino feito. Agora come e descansa.", "Missão cumprida. Amanhã tu vai sentir.",
    "Boa! Foi até o fim.", "Pronto, acabou. Tu mandou bem demais.", "Tá pago!", "Fim de treino. Orgulho desse trabalho.", "Encerrou forte. É assim que se cresce."),
  "end.calm": said("warm, proud",
    "Pronto, treino feito. Muito bom.", "Terminou. Toma uma água e respira.", "Fechamos por hoje. Descansa bem.", "Mais um treino completo. É assim que se constrói.",
    "Tu foi até o fim, no teu ritmo. É isso que conta.", "Muito bem. Agora o corpo faz a parte dele.", "Acabou por hoje. Dorme bem, que o músculo cresce no descanso.",
    "Bom trabalho. Até o próximo.", "Treino completo. Sai daqui leve.", "Foi bonito de ver. Descansa."),

  // Between sets
  "done.hard": said(HARD,
    "Boa!", "Isso! Fechou a série.", "É isso aí!", "Mandou bem!", "Série feita. Próxima!", "Aí sim!", "Forte! Muito forte.", "Tá vendo? Dava.",
    "Boa série. Respira.", "Limpou a série!", "Essa foi bonita.", "Fechou! Guarda energia pra próxima.", "Mais uma no bolso.", "É assim que se faz!", "Show! Recupera."),
  "done.calm": said(CALM,
    "Boa série.", "Muito bem. Respira.", "Isso, com controle.", "Série feita. Descansa um pouco.", "Ficou bom.", "Bonita, essa.", "Perfeito, no teu tempo.", "Boa. Solta os ombros.",
    "Tá indo bem.", "Isso. Agora recupera o fôlego.", "Boa técnica. Continua assim.", "Mais uma feita.", "Tranquilo e bem feito.", "Muito bom. Toma uma água.", "Isso aí, sem pressa."),
  "rest.ten": said(CLEAR,
    "Faltam dez segundos.", "Dez segundos. Te prepara.", "Dez segundos, vai se posicionando.", "Quase lá. Dez segundos.", "Mais dez segundos e a gente volta.", "Dez segundos. Ajeita a pegada."),
  "rest.five": said(CLEAR, "Cinco segundos.", "Faltam cinco.", "Cinco segundos, posiciona."),
  "rest.three": said("rhythmic, building energy", "Três, dois, um, vai!", "Três. Dois. Um. Bora!", "Três, dois, um, valendo!"),
  "rest.thirty": said(CALM, "Faltam trinta segundos.", "Mais trinta segundos de descanso.", "Trinta segundos. Continua respirando."),
  "rest.half": said(CALM, "Metade do descanso já foi.", "Metade do descanso. Respira fundo.", "Já descansou metade."),
  "rest.over.hard": said(HARD,
    "Acabou o descanso. Bora!", "Hora de voltar!", "Descansou? Então vai!", "Tempo! Pega o peso.", "Voltou! Foco nessa.", "Chega de descanso. Vamos!", "É agora. Vai!", "Bora pra próxima!"),
  "rest.over.calm": said(CALM,
    "Descanso feito. Quando quiser, começa.", "Pode voltar, com calma.", "Vamos pra próxima.", "Hora de voltar. Respira e vai.", "Pronto? Vamos de novo.", "Acabou o descanso. Ajeita a postura e começa.", "Bora, no teu ritmo.", "Podemos ir."),
  "rest.start": said(CALM,
    "Descansa.", "Agora descansa.", "Respira pelo nariz e solta pela boca.", "Aproveita e toma uma água.", "Anda um pouco, não precisa sentar.", "Recupera o fôlego. Eu te aviso."),
  ...Object.fromEntries([30, 45, 60, 75, 90, 105, 120, 150, 180, 240, 300].map((s) => [
    `rest:${s}`, said(CALM, `Descansa ${time(s)}.`, `${capital(time(s))} de descanso.`),
  ])),
  "set.last": said(HARD,
    "Última série!", "É a última. Deixa tudo aqui.", "Última série. Capricha.", "Só mais essa e acabou.", "Última! Faz valer.", "Essa é a que conta. Última série."),
  ...Object.fromEntries(["Primeira", "Segunda", "Terceira", "Quarta", "Quinta", "Sexta", "Sétima", "Oitava", "Nona", "Décima"].map((nth, i) => [
    `set:${i + 1}`, said(CLEAR, `${nth} série.`, `Vamos pra ${nth.toLowerCase()} série.`),
  ])),
  ...Object.fromEntries(range(1, 10).map((n) => [
    `left:${n}`, n === 1 ? said(HARD, "Só mais uma!", "Falta uma!", "Mais uma e acabou!") : said(HARD, `Faltam ${feminine(n)}!`, `Mais ${feminine(n)}!`),
  ])),

  // Pushing on
  "cheer.hard": said(HARD,
    "Vai! Não para agora.", "Força! Tu consegue.", "Mais uma! Eu sei que dá.", "Empurra!", "Não me vem dizer que já deu.", "Agora que começa a valer!", "Bora, bora, bora!",
    "Respira e empurra!", "Aguenta firme!", "Não larga esse peso!", "Tá pesado? Então tá certo.", "Essa é a que faz crescer!", "Foco! Só mais um pouco.", "Tu é mais forte que isso!",
    "Vai buscar!", "Segura a técnica e vai!", "Ninguém cresce parando aqui.", "Isso! Continua!", "Não negocia com a preguiça.", "Até o fim!", "Quero ver essa subir!",
    "Sem desculpa, bora!", "Tá quase! Não solta.", "Usa a raiva, se precisar!", "Aperta o músculo e sobe!", "É no difícil que muda.", "Lembra por que tu começou.", "Mais uma por ti!",
    "Olha pra frente e vai!", "Isso é força! Continua!"),
  "cheer.calm": said("warm, encouraging",
    "Tu consegue.", "Tá indo muito bem.", "Continua, com calma.", "Respira. Mais uma.", "Isso, controla a descida.", "Sem pressa, tá bonito.", "Mais um pouquinho.", "Confia, dá pra fazer.",
    "Tá difícil, e tu tá conseguindo.", "Solta o ar na força.", "Presta atenção no músculo.", "Uma repetição de cada vez.", "Bem assim.", "Mantém esse ritmo.", "Tu já fez mais difícil que isso.",
    "Devagar também é forte.", "Fica com a técnica.", "Isso, firme.", "Lembra de respirar.", "Tá quase acabando.", "Se precisar parar, para. Se der, faz mais uma.", "Olha como tu já evoluiu.",
    "Cada uma dessas conta.", "Boa, segue assim.", "Cabeça tranquila e corpo firme."),
  "rep.last.hard": said("intense, shouting encouragement", "Última! Vai!", "Essa é a última, com tudo!", "Mais uma e solta!", "Última repetição! Empurra!", "Tudo nessa!", "Só essa! Vai, vai, vai!"),
  "rep.last.calm": said("warm, encouraging", "Última, com calma.", "Só mais essa.", "Última repetição. Capricha.", "Essa e acabou.", "Mais uma, bem feita."),

  // Counting out loud
  ...Object.fromEntries(range(1, 30).map((n) => [`count.hard:${n}`, said("energetic, counting reps", `${capital(words(n))}!`)])),
  ...Object.fromEntries(range(1, 100).map((n) => [`count:${n}`, said("steady, counting", `${capital(words(n))}.`)])),
  ...Object.fromEntries(range(1, 30).map((n) => [`reps:${n}`, said(CLEAR, `${capital(feminine(n))} ${n === 1 ? "repetição" : "repetições"}.`)])),
  "count.down": said("steady, counting down", "Dez, nove, oito, sete, seis, cinco, quatro, três, dois, um.", "Cinco, quatro, três, dois, um."),

  // Exercises by name, for all of them before the reminders
  ...Object.fromEntries(Object.keys(EXERCISES).map((name) => [
    `exercise:${name.toLowerCase()}`, said(CLEAR, `${name}.`),
  ])),
  ...Object.fromEntries(Object.keys(EXERCISES).map((name) => [
    `next:${name.toLowerCase()}`, said("upbeat, friendly", `Próximo exercício: ${name.toLowerCase()}.`),
  ])),

  // Weights: every step of a plate, and the dumbbells in between
  ...Object.fromEntries([...new Set([...range(2.5, 200, 2.5), ...range(1, 50)])].sort((a, b) => a - b).map((kg) => [
    `load:${kg}`, said(CLEAR, `${capital(kilos(kg))}.`),
  ])),
  ...Object.fromEntries(range(2, 5).flatMap((sets) => [5, 6, 8, 10, 12, 15, 20].map((reps) => [
    `scheme:${sets}x${reps}`, said(CLEAR, `${capital(feminine(sets))} séries de ${feminine(reps)}.`),
  ]))),
  ...Object.fromEntries(range(210, 300, 10).map((kg) => [`load:${kg}`, said(CLEAR, `${capital(kilos(kg))}.`)])),

  "load.up": said("confident, upbeat",
    "Hoje a carga sobe.", "Dá pra botar mais peso. Vamos subir.", "Sobrou repetição. Bora aumentar.", "Um pouco mais pesado agora.", "Subiu a carga. Mesma técnica.", "Mais peso, mesmo capricho."),
  "load.same": said(CALM, "Mesma carga da última.", "Hoje a gente repete o peso e melhora a técnica.", "Mantém a carga.", "Mesmo peso, mais controle."),
  "load.down": said(CALM, "Baixa um pouco o peso. Melhor bem feito.", "Vamos tirar um pouco de carga hoje.", "Menos peso agora, sem problema nenhum.", "Diminui a carga e capricha no movimento.", "Recuar um pouco também é parte do plano."),
  record: said("excited, proud",
    "Recorde! Nunca tinha levantado isso.", "Olha isso! Tua melhor marca.", "Recorde pessoal! Que orgulho.", "Tu acabou de bater teu recorde!", "Carga nova, recorde novo!", "Nunca foi tão forte. Recorde!", "Isso aí é inédito! Parabéns."),
  "reps.missed": said(CALM,
    "Faltou um pouco, e tá tudo bem.", "Não fechou hoje. Na próxima fecha.", "Acontece. Descansa um pouco mais e tenta de novo.", "Falhar no fim quer dizer que tu foi até o limite.", "Sem drama. A gente ajusta a carga."),
  "reps.extra": said(GLAD, "Passou do combinado! Na próxima a carga sobe.", "Sobrou força, hein?", "Fez mais que o previsto. Boa!", "Tava leve pra ti. Bora subir."),
  "effort.ask": said("curious, friendly", "Quantas ainda dava pra fazer?", "Como foi essa?", "Pesou ou sobrou?", "De zero a dez, quanto foi difícil?"),

  // The body
  warmup: said(CALM,
    "Primeiro, aquece.", "Cinco minutos leves pra esquentar.", "Começa só com a barra.", "Faz uma série leve antes, pra acordar o músculo.", "Gira os ombros e solta o quadril.", "Aquece bem a junta que vai trabalhar.", "Metade do peso agora, só pra sentir o movimento."),
  stretch: said(CALM, "Pra fechar, alonga um pouco.", "Segura o alongamento por trinta segundos.", "Alonga sem forçar, até onde for confortável.", "Respira fundo e deixa o músculo soltar.", "Agora o outro lado."),
  technique: said(TEACH,
    "Solta o ar quando fizer força.", "Desce em dois segundos.", "Controla a volta, não deixa o peso cair.", "Movimento completo, do começo ao fim.", "Postura primeiro, peso depois.", "Abdômen firme.",
    "Ombro longe da orelha.", "Punho reto.", "Não trava a respiração.", "Olhar pra frente.", "Segura um segundo no ponto mais difícil.", "Sem embalo.", "Pensa no músculo que tá trabalhando.",
    "Joelho na direção do pé.", "Costas retas.", "Escápulas juntas.", "Pés firmes no chão.", "Mais devagar."),
  pain: said(CARE,
    "Se doer, para.", "Dor na junta não é normal. Para esse exercício.", "Ardência no músculo é uma coisa, dor é outra. Se for dor, para.", "Vamos trocar esse exercício por um que não te machuque.",
    "Não treina por cima da dor.", "Se essa dor continuar, procura um médico.", "Tontura? Senta e respira. Se não passar, pede ajuda.", "Tudo bem parar por aqui hoje."),
  water: said(CALM, "Toma uma água.", "Já bebeu água hoje?", "Um gole de água e a gente continua.", "Hidrata, que rende mais."),
  "hold.start": said(CLEAR, "Segura!", "Posição, e segura.", "Valendo. Segura firme."),
  "hold.end": said(CALM, "Pode soltar.", "Pronto, relaxa.", "Tempo. Solta."),
  ...Object.fromEntries([15, 20, 30, 40, 45, 60, 90, 120].map((s) => [`hold:${s}`, said(CLEAR, `Segura por ${time(s)}.`)])),

  // Moving through the workout
  next: said("upbeat, friendly", "Próximo exercício.", "Esse já foi. Vamos pro próximo.", "Exercício feito. Troca de aparelho.", "Bora pro próximo.", "Mudando de exercício."),
  "exercise.last": said(HARD, "Último exercício do dia!", "Falta só esse exercício.", "Último exercício. Fecha bonito."),
  half: said("upbeat, friendly", "Metade do treino já foi.", "Já passou da metade. Continua.", "Meio caminho andado."),
  busy: said("friendly, casual", "Aparelho ocupado? Faz o próximo e volta depois.", "Pergunta se dá pra revezar.", "Enquanto espera, descansa."),
  pause: said(CALM, "Pausei o treino. Volta quando der.", "Treino pausado.", "Sem problema, eu espero."),
  resume: said("upbeat, friendly", "Voltamos. De onde parou.", "Bora continuar.", "Tá de volta? Então vamos."),
  skip: said(CALM, "Tudo bem, vamos pular esse.", "Pulei. Vamos pro próximo.", "Sem problema, fica pra outro dia."),
  undo: said(CALM, "Voltei uma série.", "Desfeito."),
  early: said(CALM, "Encerrando antes hoje. O que tu fez já conta.", "Por hoje chega. Melhor pouco que nada."),
  short: said("upbeat, friendly", "Hoje é treino curto. Direto ao ponto.", "Pouco tempo? A gente faz render."),
  ...Object.fromEntries([
    "Peito e tríceps", "Costas e bíceps", "Perna completa", "Ombro e abdômen", "Peito", "Costas", "Ombros", "Braços", "Pernas", "Quadríceps", "Posterior e glúteo", "Glúteos",
    "Bíceps e tríceps", "Abdômen", "Corpo todo", "Superior", "Inferior", "Empurrar", "Puxar", "Panturrilha", "Cardio", "Peito e ombro", "Costas e ombro", "Peito e costas",
    "Treino A", "Treino B", "Treino C", "Treino D", "Treino E", "Descanso",
  ].map((title) => [`workout:${title.toLowerCase()}`, said("upbeat, friendly", title === "Descanso" ? "Hoje é dia de descanso." : `Hoje é dia de ${title.replace(/^[A-ZÀ-Ú](?=[a-zà-ú])/, (c) => c.toLowerCase())}.`)])),

  // Coming and going
  "hello.morning": said("warm, upbeat", "Bom dia! Bora começar o dia treinando?", "Bom dia. Já acordou o corpo?", "Bom dia! Treino cedo e o resto do dia rende."),
  "hello.afternoon": said("warm, upbeat", "Boa tarde! Bora treinar?", "Boa tarde. Hora de dar uma pausa no dia e treinar.", "Boa tarde! Vamos nessa?"),
  "hello.night": said("warm, relaxed", "Boa noite! Ainda dá tempo de um bom treino.", "Boa noite. Deixa o dia lá fora e vamos treinar.", "Boa noite! Bora fechar o dia bem?"),
  comeback: said("warm, happy",
    "Olha quem voltou! Bora com calma hoje.", "Que bom te ver de novo. Começamos mais leve.", "Voltar é o mais difícil, e tu voltou.", "Ficou um tempo fora, sem problema. O corpo lembra.", "Senti tua falta. Vamos recomeçar?", "Hoje é pra pegar o ritmo de novo, sem exagerar."),
  streak: said(GLAD, "Mais uma semana completa!", "Tu não faltou nenhum treino essa semana.", "Olha essa constância!", "Semana fechada. É isso que dá resultado.", "Duas semanas seguidas sem falhar. Boa!", "Um mês inteiro de constância. Isso é raro."),
  missed: said("warm, understanding", "Ontem não deu? Hoje dá.", "Perdeu um treino, não perdeu o caminho.", "Bora repor aquele treino?", "Uma falta não apaga o que tu construiu."),
  remind: said("friendly, casual", "Hoje tem treino, hein?", "Separa a roupa, que hoje tem treino.", "Tá chegando a hora do treino.", "Bora? O treino de hoje tá pronto."),
  restday: said(CALM, "Hoje é descanso. Aproveita.", "Descansar também é treinar.", "Dia de descanso. Uma caminhada leve cai bem."),
  food: said("friendly, casual",
    "Não esquece da proteína hoje.", "Come bem depois do treino.", "Já almoçou direito?", "Fruta antes do treino dá um gás.", "Comida de verdade, na maior parte do tempo."),
  sleep: said(CALM, "Dorme bem hoje. É aí que o músculo cresce.", "Tenta dormir uma hora mais cedo.", "Sono também é treino."),

  // How to do each exercise, last because it is the longest
  ...Object.fromEntries(Object.entries(EXERCISES).map(([name, tips]) => [`tip:${name.toLowerCase()}`, said(TEACH, ...tips)])),
};

/** Every line once, in the order to record them. */
export const LINES: string[] = [...new Set(Object.values(GROUPS).flat())];

/** What the app picks from by itself. It has the words of its own lines already. */
export const { app: _, ...PICKS } = GROUPS;
