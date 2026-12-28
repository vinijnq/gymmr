"""Opcional. Gera as falas do Reel em uma pasta nova, sem alterar os originais."""

import json
import subprocess
import sys
from getpass import getpass
from pathlib import Path
from urllib.request import Request, urlopen

MASCOTE = "85c8638781a241f4bb3a866721e8507f"
ALUNO = "817dc801f3054b669e522774e8699d26"
FALAS = [
    (
        "inicio",
        MASCOTE,
        "[bright, friendly, curious] Ô, irmão! Faltam quantas séries aí?",
    ),
    ("boa", MASCOTE, "[cheerful] Ah, beleza!"),
    (
        "agora",
        MASCOTE,
        "[exhausted, old lady, raspy] E agora, meu filho? Falta quanto?",
    ),
    (
        "final",
        MASCOTE,
        "[smiling, conversational] O aparelho tá ocupado? Seu treino não precisa ficar parado. Troca o exercício no Jímmer e bora treinar!",
    ),
    ("duas", ALUNO, "[deep voice, distracted, deadpan] Só mais duas, chefe."),
    ("ainda", ALUNO, "[low male voice, distracted, flat] Só mais duas."),
    (
        "reels",
        ALUNO,
        "[low male voice, slightly confused] Duas séries? [pause] Não, pô. Dois vídeos.",
    ),
    ("suspiro", MASCOTE, "[sighs deeply] Ai, meu Deus..."),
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
