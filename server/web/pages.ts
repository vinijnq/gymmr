export const pages = {
  index: {
    title: "gymmr | Treino e dieta com um coach de IA",
    description: "Planeje treinos, ajuste a carga entre séries e registre refeições no Android. Plano de R$ 19,90 por mês, ainda sem cobrança.",
  },
  academias: {
    title: "gymmr para academias | O app da sua academia",
    description: "Treino, dieta e um coach com IA no celular de cada aluno, com o nome da sua academia. A partir de R$ 5 por aluno, por mês.",
  },
  sala: {
    title: "Monte a sua sala | gymmr",
    description: "Selecione os aparelhos disponíveis e veja quais exercícios os alunos podem fazer na academia.",
  },
};
export type Page = keyof typeof pages;
