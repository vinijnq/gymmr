import { readFileSync } from "node:fs";
import { createHash } from "node:crypto";
import { z } from "zod";
import { NOTICE } from "./data";

export const documents = {
  termos: readFileSync(import.meta.dir + "/legal/termos.md", "utf8"),
  privacidade: readFileSync(import.meta.dir + "/legal/privacidade.md", "utf8"),
};

const choices = {
  terms: "Tenho 18 anos ou mais, aceito os Termos de Uso e estou ciente da Política de Privacidade.",
  health: "Autorizo o gymmr a tratar meus dados de saúde, incluindo dores, medicamentos, peso e restrições, para acompanhar meu progresso e personalizar treinos e alimentação.",
  ai: "Autorizo o envio de dados de saúde, mensagens, fotos e voz aos fornecedores de IA indicados na política para gerar sugestões e revisões automáticas. Modelos de reserva podem guardar esses dados e usá-los para treinamento.",
};
export const snapshot = JSON.stringify({ documents, choices, notice: NOTICE });
export const version = createHash("sha256").update(snapshot).digest("hex");
export const legal = { version, choices };
export const acceptance = z.object({
  version: z.literal(version), terms: z.literal(true), health: z.literal(true), ai: z.literal(true),
});

/**
 * What whoever turns on their profile says yes to, on top of the rest. It has a version of its own, so that changing it
 * asks again only those who are in the feed and closes the app for nobody.
 */
export const rules = readFileSync(import.meta.dir + "/legal/comunidade.md", "utf8");
export const rulesVersion = createHash("sha256").update(rules).digest("hex").slice(0, 16);
