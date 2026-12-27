export const pages = {
  index: {
    title: "gymmr | Treino e dieta com um coach de IA",
    description: "O gymmr monta teu treino e tua dieta e muda tudo na hora quando a série pesa. Pra Android, R$ 19,90 por mês.",
  },
  academias: {
    title: "gymmr para academias | O app da sua academia",
    description: "Treino, dieta e um coach com IA no celular de cada aluno, com o nome da sua academia. A partir de R$ 5 por aluno, por mês.",
  },
  sala: {
    title: "Monte a sua sala | gymmr",
    description: "Ligue os aparelhos que a sua academia tem e veja quantos exercícios do app cabem nela.",
  },
};
export type Page = keyof typeof pages;
