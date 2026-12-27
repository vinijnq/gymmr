import { pages, type Page } from "./pages";
import { cpSync, rmSync } from "node:fs";
import { renderToString } from "react-dom/server";
import { App } from "./App";
import { hideClosedStrip } from "./strip";
import { WAY } from "./Way";

rmSync("dist", { recursive: true, force: true });
cpSync("web/assets", "dist/assets", { recursive: true });
const built = await Bun.build({
  entrypoints: ["web/client.tsx", "web/site.css", "web/phone/phone.css", "web/panel/start.tsx", "web/panel.css"],
  outdir: "dist/assets",
  target: "browser",
  minify: true,
  splitting: true,
  format: "esm",
  naming: "[name]-[hash].[ext]",
  publicPath: "/assets/",
  external: ["/assets/*"],
  define: { "process.env.NODE_ENV": '"production"' },
});
if (!built.success) throw new AggregateError(built.logs, "Site build failed");
function asset(name: string, ext: string) {
  const found = built.outputs.map((file) => file.path.split("/").pop()!).find((file) => file.startsWith(name + "-") && file.endsWith(ext));
  if (!found) throw new Error(`The build has no ${name}${ext}`);
  return "/assets/" + found;
}
for (const page of Object.keys(pages) as Page[]) {
  const { title, description } = pages[page];
  await Bun.write(
    `dist/${page}.html`,
    `<!doctype html>
<html lang="pt-BR">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="theme-color" content="${page === "sala" ? "#ffffff" : "#c9c8c5"}">
<title>${title}</title>
${page === "index" ? `<script>${hideClosedStrip}</script>
` : ""}<script src="${WAY}"></script>
<meta name="description" content="${description}">
<meta property="og:title" content="${title}">
<meta property="og:description" content="${description}">
<link rel="icon" href="/assets/logo.svg">
<link rel="preload" href="/assets/sans.woff2" as="font" type="font/woff2" crossorigin>
<link rel="stylesheet" href="${asset("phone", ".css")}">
<link rel="stylesheet" href="${asset("site", ".css")}">
<script type="module" src="${asset("client", ".js")}"></script>
</head>
<body><div id="root">${renderToString(<App page={page} />)}</div></body></html>`,
  );
}

// Behind the sign-in there is nothing to show before the server says who is there.
for (const [page, title] of [["entrar", "Entrar"], ["cadastro", "Criar conta"], ["plano", "Plano"], ["app", "Baixar o app"], ["painel", "Painel"]] as const) {
  await Bun.write(
    `dist/${page}.html`,
    `<!doctype html>
<html lang="pt-BR">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="robots" content="noindex">
<meta name="theme-color" content="${page === "painel" ? "#ffffff" : "#c9c8c5"}">
<title>${title} | gymmr</title>
<link rel="icon" href="/assets/logo.svg">
<link rel="preload" href="/assets/sans.woff2" as="font" type="font/woff2" crossorigin>
<link rel="stylesheet" href="${asset("site", ".css")}">
<link rel="stylesheet" href="${asset("panel", ".css")}">
<script type="module" src="${asset("start", ".js")}"></script>
</head>
<body><div id="root"></div></body></html>`,
  );
}
