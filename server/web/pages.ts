export const pages = {
  index: {
    title: "gymmr | O app da sua academia",
    description:
      "Escreve o nome da sua academia no letreiro e vê o app dela. Treino, dieta e coach com IA pra cada aluno, a partir de R$ 5 por mês.",
  },
  sala: {
    title: "Monta a sua sala | gymmr",
    description: "Põe os aparelhos da sua academia numa sala em 3D e vê quantos exercícios os alunos conseguem fazer com eles.",
  },
  alunos: {
    title: "gymmr pra quem treina | Cada treino, um pouco mais alto",
    description: "O gymmr monta teu treino e tua dieta e muda tudo na hora quando a série pesa. Pra Android, R$ 19,90 por mês.",
  },
};
export type Page = keyof typeof pages;
