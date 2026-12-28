"""Gera novas tomadas em português pelo Inworld TTS-2 Realtime via OpenRouter."""

import base64
import json
import sys
import wave
from getpass import getpass
from pathlib import Path
from urllib.parse import quote

import numpy as np
from scipy.signal import resample_poly
from websockets.sync.client import connect

MODELO = "inworld/inworld-tts-2-realtime:free"
URL = "wss://openrouter.ai/api/alpha/realtime?model=" + quote(MODELO, safe="")
MASCOTE = "Enzo"
ALUNO = "Leandro"
FALAS = [
    (
        "inicio",
        MASCOTE,
        "[say in a lively and curious tone] Ô irmão, faltam quantas séries aí?",
    ),
    ("duas", ALUNO, "[say in a low, calm and distracted tone] Só mais duas chefe."),
    ("boa", MASCOTE, "[say in a happy and relieved tone] Ah, beleza!"),
    (
        "agora",
        MASCOTE,
        "[say in a tired raspy old man's voice] E agora meu filho, falta quanto?",
    ),
    ("ainda", ALUNO, "[say in a calm distracted tone] Só mais duas."),
    (
        "reels",
        ALUNO,
        "[say in a genuinely puzzled tone] Duas séries? [say casually, amused] Não, pô. Dois VÍDEOS.",
    ),
    ("suspiro", MASCOTE, "[say with exasperation] Ai meu Deus!"),
    (
        "final",
        MASCOTE,
        "[say with a friendly, playful smile, talking to a gym buddy] O aparelho tá ocupado? Seu treino não precisa ficar parado. Troca o exercício no Jímer. E bora treinar!",
    ),
]


def falar(chave: str, voz: str, texto: str) -> bytes:
    config = {
        "voiceId": voz,
        "language": "pt-BR",
        "audioConfig": {"audioEncoding": "PCM", "sampleRateHertz": 24000},
        "autoMode": True,
        "autoModeStrategy": "SENTENCE_BOUNDARY",
    }
    pcm = bytearray()
    with connect(
        URL,
        additional_headers={"Authorization": f"Bearer {chave}"},
        open_timeout=15,
        close_timeout=3,
    ) as ws:
        for pedido in [
            {"create": config},
            {"sendText": {"text": texto + " "}},
            {"closeContext": {}},
        ]:
            ws.send(json.dumps(pedido))
        while True:
            evento = json.loads(ws.recv(timeout=30))
            resposta = evento.get("result", evento)
            if "error" in evento or resposta.get("status", {}).get("code"):
                raise RuntimeError(f"O Inworld recusou a tomada de {voz}.")
            if "audioChunk" in resposta:
                pcm.extend(
                    base64.b64decode(resposta["audioChunk"].get("audioContent", ""))
                )
            if "contextClosed" in resposta:
                break
    if not pcm or len(pcm) % 2:
        raise RuntimeError(f"Áudio incompleto de {voz}.")
    amostras = np.frombuffer(pcm, dtype="<i2").astype(float)
    return (
        np.rint(resample_poly(amostras, 2, 1))
        .clip(-32768, 32767)
        .astype("<i2")
        .tobytes()
    )


def gerar(destino: Path):
    destino.mkdir(parents=True, exist_ok=False)
    chave = getpass("Chave temporária da OpenRouter: ").strip()
    for nome, voz, texto in FALAS:
        audio = falar(chave, voz, texto)
        with wave.open(str(destino / f"{nome}.wav"), "wb") as arquivo:
            arquivo.setparams((1, 2, 48000, 0, "NONE", "NONE"))
            arquivo.writeframes(audio)


if __name__ == "__main__":
    gerar(Path(sys.argv[1]))
