import { pages, type Page } from "./pages";
import { cpSync, rmSync } from "node:fs";
import { renderToString } from "react-dom/server";
import { App } from "./App";
import { hideClosedStrip } from "./strip";

rmSync("dist", { recursive: true, force: true });
cpSync("web/assets", "dist/assets", { recursive: true });
const built = await Bun.build({
  entrypoints: ["web/client.tsx", "web/site.css"],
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
const asset = (ext: string) =>
  "/assets/" +
  built.outputs
    .find((file) => file.kind !== "chunk" && file.path.endsWith(ext))!
    .path.split("/")
    .pop();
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
` : ""}<meta name="description" content="${description}">
<meta property="og:title" content="${title}">
<meta property="og:description" content="${description}">
<link rel="icon" href="/assets/logo.svg">
<link rel="preload" href="/assets/sans.woff2" as="font" type="font/woff2" crossorigin>
<link rel="stylesheet" href="${asset(".css")}">
<script type="module" src="${asset(".js")}"></script>
</head>
<body><div id="root">${renderToString(<App page={page} />)}</div></body></html>`,
  );
}
