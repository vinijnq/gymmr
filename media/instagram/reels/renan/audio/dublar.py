"""Grava as falas do roteiro com o Fish Audio S3 Pro, pela OpenRouter, e mede cada uma.

    OPENROUTER_API_KEY=... python audio/dublar.py            grava o que falta e mede
    OPENROUTER_API_KEY=... python audio/dublar.py morreu     grava de novo só as falas citadas
    python audio/dublar.py --medir                           só mede os WAVs de audio/vozes

A chave vem só do ambiente. O script para no primeiro erro e não troca de modelo nem de voz. A duração e a
abertura da boca vão pra gravado.json, e o filme inteiro se ajusta sozinho.
"""

import json
import os
import re
import sys
import urllib.error
import urllib.request
from pathlib import Path

import numpy as np
from scipy.io import wavfile
from scipy.signal import resample_poly

aqui = Path(__file__).resolve().parent
vozes = aqui / "vozes"
roteiro = json.loads((aqui.parent / "roteiro.json").read_text())
falas = [p for p in roteiro["passos"] if "quem" in p]
S = 48000
FPS = 30


def gravar(fala: dict, chave: str) -> np.ndarray:
    voz = roteiro["vozes"][fala["quem"]]
    if not voz:
        sys.exit(f"Falta escolher a voz de {fala['quem']} em roteiro.json.")
    pedido = urllib.request.Request(
        "https://openrouter.ai/api/v1/audio/speech",
        data=json.dumps(
            {
                "model": roteiro["modelo"],
                "input": f"{fala['tom']} {fala['texto']}",
                "voice": voz,
                "response_format": "pcm",
            }
        ).encode(),
        headers={"Authorization": f"Bearer {chave}", "Content-Type": "application/json"},
    )
    try:
        with urllib.request.urlopen(pedido, timeout=60) as r:
            tipo, dados = r.headers.get("content-type", ""), r.read()
    except urllib.error.HTTPError as erro:
        sys.exit(f"A OpenRouter recusou a fala {fala['id']}: {erro.code} {erro.read()[:300].decode(errors='replace')}")
    taxa = re.search(r"rate=(\d+)", tipo)
    if not taxa or not dados:
        sys.exit(f"Áudio inesperado na fala {fala['id']}: {tipo or 'sem tipo'}, {len(dados)} bytes.")
    x = np.frombuffer(dados[: len(dados) // 2 * 2], dtype="<i2") / 32768
    return resample_poly(x, S, int(taxa[1]))


def aparar(x: np.ndarray) -> np.ndarray:
    """Tira o silêncio das pontas e deixa um respiro curto."""
    n = S // 100
    e = np.sqrt(np.mean(x[: len(x) // n * n].reshape(-1, n) ** 2, axis=1))
    som = np.flatnonzero(e > max(0.004, 0.035 * e.max()))
    a, z = max(0, som[0] * n - S // 50), min(len(x), (som[-1] + 1) * n + S // 14)
    x = x[a:z].copy()
    k = S // 200
    x[:k] *= np.linspace(0, 1, k)
    x[-k:] *= np.linspace(1, 0, k)
    return x


def medir(x: np.ndarray) -> dict:
    n = S // FPS
    quadros = int(np.ceil(len(x) / n))
    y = np.pad(x, (0, quadros * n - len(x))).reshape(-1, n)
    e = np.sqrt(np.mean(y**2, axis=1))
    a = np.clip((e / max(np.percentile(e, 92), 1e-6) - 0.1) / 0.9, 0, 1) ** 0.7
    a = np.convolve(a, [0.12, 0.76, 0.12], "same")
    return {"dur": round(len(x) / S, 3), "boca": np.rint(100 * a).astype(int).tolist()}


def main() -> None:
    args = sys.argv[1:]
    vozes.mkdir(exist_ok=True)
    if "--medir" not in args:
        chave = os.environ.get("OPENROUTER_API_KEY")
        if not chave:
            sys.exit("Defina OPENROUTER_API_KEY no ambiente.")
        conhecidas = {f["id"] for f in falas}
        if set(args) - conhecidas:
            sys.exit(f"Fala desconhecida: {', '.join(set(args) - conhecidas)}")
        for f in falas:
            destino = vozes / f"{f['id']}.wav"
            if f["id"] in args or (not args and not destino.exists()):
                x = aparar(gravar(f, chave))
                x = 0.9 * x / np.abs(x).max()
                wavfile.write(destino, S, np.rint(x * 32767).astype("int16"))
                print(f["id"], round(len(x) / S, 2), "s")
    medidas = {}
    for f in falas:
        arquivo = vozes / f"{f['id']}.wav"
        if arquivo.exists():
            s, x = wavfile.read(arquivo)
            assert s == S and x.ndim == 1, f"{arquivo.name}: use WAV mono de 48 kHz"
            medidas[f["id"]] = medir(x / 32768)
    (aqui / "gravado.json").write_text(json.dumps(medidas, separators=(",", ":")) + "\n")
    falta = [f["id"] for f in falas if f["id"] not in medidas]
    print("Falta gravar: " + ", ".join(falta) if falta else "Todas as falas medidas.")


if __name__ == "__main__":
    main()
