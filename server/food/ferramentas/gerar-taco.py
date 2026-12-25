"""Gera taco.json (só o que as ferramentas usam) a partir do taco4.json do IgorFZ/taco-br.
Uso: python3 -I gerar-taco.py taco4.json taco.json
Dados: TACO 4a edição, NEPA/UNICAMP, 2011, que permite reprodução desde que citada a fonte."""
import json, re, sys

raw = json.load(open(sys.argv[1]))["alimentos"]
FISH = "Pescados e frutos do mar"
# (o que marca, onde procurar no nome). Serve pra barrar alergia, então na dúvida marca.
TAGS = {
    "leite": r"leite|queij|iogurte|manteiga|margarina|requeij|creme de leite|láctea|lácteo|ricota|chantilly|capuccino|chocolate|pão, de queijo|estrogonofe|cuxá|quindim|bolo|canjica, com|curau|lasanha|mingau|farinha, láctea|purê|petit|pudim|maria mole|cocada",
    "ovo": r"\bovos?\b|omelete|gema|clara|maionese|bolo|quindim|bife à cavalo|à milanesa|virado|tropeiro|pão, de queijo|macarrão|lasanha|nhoque|pastel|empada|coxinha|croquete|salpicão|bolinho|cuscuz, paulista",
    "gluten": r"trigo|pão, (?!de queijo)|biscoito(?!, polvilho)|bolo|macarrão|lasanha|pastel|torrada|centeio|cevada|aveia|farinha, de rosca|farinha, láctea|à milanesa|nhoque|empada|coxinha|croquete|quibe|almôndega|hambúrguer|cerveja|shoyu|yakisoba|tabule|bolinho|vitamina|mingau|cereal matinal|estrogonofe|charuto|cuxá",
    "amendoim": r"amendoim|paçoca|pé-de-moleque|vatapá|cuxá",
    "castanha": r"castanha|amêndoa|\bnoz\b|chocolate|vatapá",
    "soja": r"soja|tofu|shoyu|yakisoba|margarina|chocolate|hambúrguer|salsicha|mortadela|almôndega",
    "crustaceo": r"camarão|caranguejo|vatapá|acarajé|tacacá|cuxá|cuscuz, paulista",
    "gergelim": r"gergelim",
}
MEAT = r"carne|frango|porco|peru|hambúrguer|ling[uü]iça|mortadela|presunto|salame|toucinho|quibe|bacon|feijoada|tropeiro|barreado|bife|charuto|dobradinha|maniçoba|sarapatel|vaca atolada|virado|yakisoba|estrogonofe|bolognesa|carreteiro|quibebe|caldo de galinha|mocotó|baião|apresuntado|salpicão|coxinha|croquete"
PORK = r"porco|presunto|apresuntado|salame|mortadela|toucinho|feijoada|tropeiro|virado|maniçoba|ling[uü]iça, porco|sarapatel|bacon"
# Medidas caseiras em gramas. "ibge": lida na tabela de medidas do IBGE (POF 2008-2009). "nossa": valor aproximado nosso.
IBGE = {
    r"^Arroz, (integral|tipo \d), cozido": {"colher de sopa cheia": 25, "colher de servir cheia": 45, "escumadeira média cheia": 85, "concha média cheia": 100, "prato fundo cheio": 200},
    r"^Feijão, .*cozido": {"concha média cheia": 140, "colher de sopa cheia": 17, "colher de servir cheia": 35},
    r"^Batata, inglesa, (cozida|sauté)": {"unidade média": 140, "unidade pequena": 70, "colher de sopa cheia": 30, "colher de servir cheia": 60},
    r"^Batata, inglesa, frita": {"colher de sopa cheia": 25, "colher de servir cheia": 50, "porção de palito": 110},
}
OURS = {
    r"^Ovo, de galinha, inteiro": {"unidade": 50}, r"^Ovo, de galinha, clara": {"unidade": 33}, r"^Ovo, de galinha, gema": {"unidade": 17},
    r"^Pão, trigo, francês": {"unidade": 50}, r"^Pão, trigo, forma|^Pão, (aveia|glúten|milho), forma": {"fatia": 25}, r"^Pão, de queijo, assado": {"unidade média": 40},
    r"^Banana, (prata|nanica|maçã), crua": {"unidade média sem casca": 80}, r"^Maçã": {"unidade média": 130}, r"^Laranja, (pêra|baía|lima), crua": {"unidade média sem casca": 130},
    r"^(Azeite|Óleo)": {"colher de sopa": 12, "colher de chá": 4, "fio": 5}, r"^(Manteiga|Margarina)": {"ponta de faca": 5, "colher de sopa": 15},
    r"^Aveia": {"colher de sopa cheia": 15}, r"^Açúcar|^Mel": {"colher de chá": 5, "colher de sopa": 15},
    r"^Mandioca, farofa": {"colher de sopa cheia": 15}, r"^Farinha, de mandioca": {"colher de sopa cheia": 15},
    r"^Frango, peito.*(grelhado|cozido|assado)": {"filé médio": 100, "filé grande": 150}, r"^Carne, bovina, .*(grelhad[oa]|cozido)$": {"bife médio": 100},
    r"^Frango, coxa.*(cozida|assada)": {"unidade sem osso": 50}, r"^Frango, sobrecoxa.*assada": {"unidade sem osso": 80}, r"^Carne, bovina, acém, moído, cozido": {"colher de sopa cheia": 25, "colher de servir cheia": 50}, r"^Queijo, (mozarela|prato)": {"fatia": 20}, r"^Queijo, minas, frescal": {"fatia média": 30},
    r"^Presunto|^Mortadela|^Apresuntado": {"fatia": 15}, r"^Queijo, requeijão": {"colher de sopa": 30}, r"^Amendoim": {"punhado": 30}, r"^Castanha-do-Brasil": {"unidade": 4},
    r"^Batata, doce, cozida": {"unidade média": 150, "colher de servir cheia": 60}, r"^Mandioca, cozida": {"pedaço médio": 100}, r"^Cuscuz, de milho": {"fatia média": 130},
    r"^Macarrão, molho": {"pegador": 110, "prato raso cheio": 300}, r"^Cerveja": {"lata 350 ml": 350, "long neck": 330, "garrafa 600 ml": 600}, r"^Refrigerante": {"lata 350 ml": 350, "copo 200 ml": 200},
    r"^Leite, (de vaca, (integral|desnatado|achocolatado)(?!, pó)|de cabra)|^Iogurte, natural|^Soja, extrato solúvel, natural": {"copo 200 ml": 200}, r"^Leite.*, pó$": {"colher de sopa cheia": 13}, r"^Pastel, .*frito": {"unidade de feira": 100}, r"^Coxinha": {"unidade média": 80},
}
out = []
def add(id, name, group, v, derived=None):
    low = name.lower()
    tags = [t for t, pattern in TAGS.items() if re.search(pattern, low)]
    if low.startswith("leite, de coco"): tags = []
    if group in ("Verduras, hortaliças e derivados", "Frutas e derivados", "Nozes e sementes", "Leguminosas e derivados"):
        # "Couve, manteiga", "Caqui, chocolate" e "Mandioca, torrada" só têm o nome parecido.
        plain = {"leite": "pão, de queijo", "gluten": "nhoque", "ovo": "pão, de queijo|nhoque"}
        tags = [t for t in tags if t not in plain or re.search(plain[t], low)]
    if low.startswith("caqui"): tags = []
    if low.startswith("quibebe"): tags = []
    if low.startswith("biscoito, doce"): tags += ["leite", "soja"]
    if group == FISH: tags.append("crustaceo" if "camar" in low or "carang" in low else "peixe")
    elif group == "Carnes e derivados" or (re.search(MEAT, low) and group != "Verduras, hortaliças e derivados"): tags.append("carne")
    if low.startswith(("tacacá", "vatapá", "acarajé", "cuxá", "camarão", "cuscuz, paulista")): tags.append("peixe")
    if re.search(PORK, low): tags.append("porco")
    if low.startswith(("mel,", "gelatina", "maria mole", "geléia, mocotó")): tags.append("animal")
    food = {"id": id, "nome": name, **v, "tags": sorted(set(tags))}
    for source, table in (("ibge", IBGE), ("nossa", OURS)):
        for pattern, sizes in table.items():
            if re.search(pattern, name): food.setdefault("medidas", {"fonte": source, **sizes})
    if derived: food["conta"] = derived
    out.append(food)

by = {x["id"]: x for x in raw}
val = lambda c, k: c.get(k) if c.get(k) is not None else 0  # traço e "não se aplica" contam como zero
for x in raw:
    c = x["composicao_centesimal"]
    if c["energia_kcal"] is None: continue  # em reavaliação na própria TACO, ou sal
    v = {"kcal": c["energia_kcal"], "p": val(c, "proteina_g"), "c": val(c, "carboidrato_g"), "g": val(c, "lipideos_g"), "f": val(c, "fibra_alimentar_g")}
    if x["id"] == 472: v["alcool"] = 31.1   # g por 100 g, das notas da TACO
    if x["id"] == 474: v["alcool"] = 3.6
    add(x["id"], x["descricao"], x["grupo"], v)
# A TACO deixou o leite líquido em reavaliação. Aqui ele sai do leite em pó dela, reconstituído.
for id, name, powder, grams in ((9001, "Leite, de vaca, integral (em pó reconstituído)", 459, 13), (9002, "Leite, de vaca, desnatado (em pó reconstituído)", 456, 10)):
    c = by[powder]["composicao_centesimal"]
    add(id, name, "Leite e derivados", {k: round(val(c, n) * grams / 100, 1) for k, n in (("kcal", "energia_kcal"), ("p", "proteina_g"), ("c", "carboidrato_g"), ("g", "lipideos_g"))} | {"f": 0},
        f"{grams} g de {by[powder]['descricao']} por 100 ml")
json.dump({"fonte": "TACO, Tabela Brasileira de Composição de Alimentos, 4ª edição, NEPA/UNICAMP, 2011. Valores por 100 g de parte comestível.", "alimentos": out},
          open(sys.argv[2], "w"), ensure_ascii=False, separators=(",", ":"))
print(len(out))
