# As fotos da academia no site

Tudo sai dos mesmos aparelhos do app (`app/src/main/assets/equipment`, créditos em `licenses/EQUIPMENT.md`), numa sala montada no Blender.

1. `bun models.mjs` abre os modelos do app em `glb/` (precisa de `@gltf-transform/core`, `@gltf-transform/extensions`, `@gltf-transform/functions` e `meshoptimizer`).
2. `python room.py wide feet` e `python room.py wide layers` fazem a sala vazia, cada aparelho e a sombra de cada um. O mesmo vale para `tall`, a versão de celular. `hero final` e `low final` são as fotos do topo das páginas (precisa de `bpy`).
3. `python cut.py wide tall hero low` recorta tudo em `server/web/assets` e escreve `server/web/layers.json`.
4. `python bake.py` junta a sala cheia numa imagem só, para a página das academias.

O estofado é renderizado em vermelho puro e vira uma máscara. É por isso que ele muda para a cor da academia no navegador.
