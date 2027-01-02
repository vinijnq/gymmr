"""Grava novas tomadas do Reel 05 com as três vozes do catálogo do Gymmr."""

import argparse
import json
from getpass import getpass
from pathlib import Path
from urllib.error import HTTPError
from urllib.request import Request, urlopen

# M = mascote, D = dono do supino, G = terceira voz da galera.
voices = {
    "M": "225d877aa7c3485eaea3d4ca1fac2a6d",
    "D": "817dc801f3054b669e522774e8699d26",
    "G": "85c8638781a241f4bb3a866721e8507f",
}
lines = {
    "choro": [
        "M",
        "[emotional, almost crying] Mano, a gente conseguiu! [breath] Achei que esse dia nunca fosse chegar.",
    ],
    "dono": ["D", "[casual, deadpan] Só mais duas, chefe."],
    "virada": ["M", "[shouting excitedly] Feliz fevereiro, porra!"],
    "peito": [
        "M",
        "[delighted] Olha isso, Léo! [laughing] Eu vou conseguir treinar peito!",
    ],
    "envia": [
        "M",
        "[playful] Manda pro amigo que tá contando os dias pra fevereiro chegar!",
    ],
    "conta": [
        "D",
        "[shouting excitedly] Dez! Nove! Oito! Sete! Seis! Cinco! Quatro! Três! Dois! Um!",
    ],
    "conta2": [
        "G",
        "[shouting excitedly] Dez! Nove! Oito! Sete! Seis! Cinco! Quatro! Três! Dois! Um!",
    ],
    "conta3": [
        "M",
        "[shouting excitedly] Dez! Nove! Oito! Sete! Seis! Cinco! Quatro! Três! Dois! Um!",
    ],
    "grita": ["G", "[shouting joyfully] Feliz fevereiro!"],
    "grita2": ["D", "[shouting joyfully] Feliz fevereiro!"],
}


def gerar(pasta, nomes):
    destino = pasta / "fish"
    destino.mkdir(parents=True, exist_ok=True)
    pendentes = [nome for nome in nomes if not (destino / f"{nome}.mp3").exists()]
    if not pendentes:
        return
    chave = getpass("Chave do OpenRouter: ").strip()
    if not chave:
        raise SystemExit("Informe a chave para gravar novas tomadas.")
    for nome in pendentes:
        voz, texto = lines[nome]
        payload = {
            "model": "fish-audio/s3-pro:free",
            "input": texto,
            "voice": voices[voz],
            "response_format": "mp3",
        }
        pedido = Request(
            "https://openrouter.ai/api/v1/audio/speech",
            data=json.dumps(payload).encode(),
            headers={
                "Authorization": "Bearer " + chave,
                "Content-Type": "application/json",
            },
        )
        try:
            with urlopen(pedido, timeout=80) as res:
                dados = res.read()
        except HTTPError as exc:
            raise SystemExit(
                f"OpenRouter respondeu HTTP {exc.code} para a tomada {nome}."
            ) from None
        if len(dados) < 1024 or not (
            dados.startswith(b"ID3") or dados[0] == 255 and dados[1] & 224 == 224
        ):
            raise SystemExit(f"A resposta para {nome} não contém MP3 válido.")
        alvo = destino / f"{nome}.mp3"
        alvo.write_bytes(dados)
        print(alvo)


if __name__ == "__main__":
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("pasta", type=Path, help="Diretório de produção fora do Git")
    ap.add_argument(
        "tomadas", nargs="*", help="Por padrão grava todas as tomadas ausentes"
    )
    args = ap.parse_args()
    nomes = args.tomadas or list(lines)
    if set(nomes) - set(lines):
        ap.error("Tomadas disponíveis — " + ", ".join(lines))
    gerar(args.pasta, nomes)
