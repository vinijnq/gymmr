"""Opcional. Gera as falas do Reel em uma pasta nova, sem alterar os originais."""

import json
import subprocess
import sys
from getpass import getpass
from pathlib import Path
from urllib.request import Request, urlopen

MASCOTE = "225d877aa7c3485eaea3d4ca1fac2a6d"
ALUNO = "817dc801f3054b669e522774e8699d26"
FALAS = [
    ("inicio", MASCOTE, "[friendly, curious] Ô, irmão! Faltam quantas séries aí?"),
    ("duas", ALUNO, "[casual] Só mais duas, chefe."),
    ("agora", MASCOTE, "[old man, tired, raspy] E agora, meu filho? Falta quanto?"),
    (
        "final",
        MASCOTE,
        "[upbeat] O aparelho tá ocupado? Seu treino não precisa ficar parado. Troca o exercício no Jímmer e bora treinar!",
    ),
    ("reels", ALUNO, "[casual] Duas séries? Não, pô. Dois vídeos."),
]


def gerar(destino: Path):
    destino.mkdir(parents=True, exist_ok=False)
    chave = getpass("Chave temporária da OpenRouter: ").strip()
    for nome, voz, texto in FALAS:
        pedido = Request(
            "https://openrouter.ai/api/v1/audio/speech",
            headers={
                "Authorization": f"Bearer {chave}",
                "Content-Type": "application/json",
            },
            data=json.dumps(
                {
                    "model": "fish-audio/s3-pro:free",
                    "input": texto,
                    "voice": voz,
                    "response_format": "mp3",
                }
            ).encode(),
        )
        with urlopen(pedido, timeout=60) as resposta:
            subprocess.run(
                [
                    "ffmpeg",
                    "-v",
                    "error",
                    "-i",
                    "pipe:0",
                    "-ar",
                    "48000",
                    "-ac",
                    "1",
                    str(destino / f"{nome}.wav"),
                ],
                input=resposta.read(),
                check=True,
            )


if __name__ == "__main__":
    gerar(Path(sys.argv[1]))
