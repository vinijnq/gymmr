/** Roda as ferramentas pela linha de comando, pra testar as skills com qualquer IA: bun estado.ts <estado.json> <ferramenta> '<entrada>' */
import { readFileSync, writeFileSync } from "node:fs";
import { run } from "../ferramentas/ferramentas";
const [file, name, input] = process.argv.slice(2);
const state = JSON.parse(readFileSync(file!, "utf8"));
console.log(run(state, name!, JSON.parse(input || "{}")));
writeFileSync(file!, JSON.stringify(state));
