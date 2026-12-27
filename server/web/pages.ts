export const pages = {
  index: {
    title: "gymmr | Aplicativo personalizado para sua academia",
    description:
      "Um app com o nome, o logo e as cores da sua academia. Ofereça treinos, nutrição e coach com IA a partir de R$ 5 por aluno por mês.",
  },
  alunos: {
    title: "gymmr para alunos | Treino e alimentação com IA",
    description: "Treinos sob medida, coach com IA e diário alimentar no Android. Plano individual por R$ 19,90 por mês.",
  },
  guia: {
    title: "Guia técnico para academias | gymmr",
    description:
      "Planeje a implantação do gymmr. Confira os requisitos do Android, simule os equipamentos da unidade e entenda os dados dos alunos e o custo mensal.",
  },
};
export type Page = keyof typeof pages;
