import { cpSync, copyFileSync, rmSync } from "node:fs";
import { renderToString } from "react-dom/server";
import { App } from "./App";

rmSync("dist", { recursive: true, force: true });
cpSync("web/assets", "dist/assets", { recursive: true });
const font = "node_modules/@fontsource/caveat";
copyFileSync(font + "/files/caveat-latin-600-normal.woff2", "dist/assets/caveat.woff2");
copyFileSync(font + "/LICENSE", "dist/assets/Caveat-OFL.txt");
const built = await Bun.build({
  entrypoints: ["web/client.tsx", "web/site.css"],
  outdir: "dist/assets",
  target: "browser",
  minify: true,
  naming: "[name]-[hash].[ext]",
  external: ["/assets/*"],
  define: { "process.env.NODE_ENV": '"production"' },
});
if (!built.success) throw new AggregateError(built.logs, "Site build failed");
const asset = (ext: string) =>
  "/assets/" +
  built.outputs
    .find((file) => file.path.endsWith(ext))!
    .path.split("/")
    .pop();
for (const student of [false, true]) {
  const title = student
    ? "gymmr para alunos | Treino e alimentação com IA"
    : "gymmr | Aplicativo personalizado para sua academia";
  const description = student
    ? "Treinos sob medida, coach com IA e diário alimentar no Android. Plano individual por R$ 19,90 por mês."
    : "Um app com o nome, o logo e as cores da sua academia. Ofereça treinos, nutrição e coach com IA a partir de R$ 5 por aluno por mês.";
  await Bun.write(
    `dist/${student ? "alunos" : "index"}.html`,
    `<!doctype html>
<html lang="pt-BR">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="theme-color" content="#140d21">
<title>${title}</title>
<meta name="description" content="${description}">
<meta property="og:title" content="${title}">
<meta property="og:description" content="${description}">
<link rel="icon" href="/assets/logo.svg">
<link rel="preload" href="/assets/mona.ttf" as="font" type="font/ttf" crossorigin>
<link rel="preload" href="/assets/serra.webp" as="image">
<link rel="stylesheet" href="${asset(".css")}">
<script type="module" src="${asset(".js")}"></script>
</head>
<body><div id="root">${renderToString(<App student={student} />)}</div></body></html>`,
  );
}
