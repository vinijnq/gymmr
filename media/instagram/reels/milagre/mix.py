"""Mixagem do Reel 04 e abertura de boca por quadro. Rode com Python, NumPy, SciPy e FFmpeg."""

import json
import subprocess
from pathlib import Path

import numpy as np
from scipy.io import wavfile
from scipy.signal import butter, sosfilt

here = Path(__file__).resolve().parent
s = 48000
n = 39 * s
t = np.arange(n) / s
mix = np.zeros((n, 2))
vozes = np.zeros((2, n))
falas = [
    ("ex", 0.04, 1),
    ("superei", 3.66, 0),
    ("story", 6.03, 1),
    ("volta", 13.48, 0),
    ("novo", 15.49, 1),
    ("convenio", 17.47, 0),
    ("porque", 21.62, 1),
    ("cura", 23.02, 0),
    ("sentar", 28.41, 0),
    ("duas", 32.05, 1),
    ("envia", 34.49, 0),
]


def ler(nome):
    folder = here.parent if nome in ("duas", "academia") else here
    fs, x = wavfile.read(folder / "audio" / (nome + ".wav"))
    assert fs == s
    return x.astype(float) / 32768


def filtrar(x, a, b):
    return sosfilt(butter(2, [a, b], fs=s, btype="bandpass", output="sos"), x, axis=0)


def nivel(x, alvo):
    return alvo * x / np.sqrt(np.mean(x * x))


for nome, tempo, ator in falas:
    x = filtrar(ler(nome), 75, 13000)
    x = nivel(
        np.tanh(nivel(x, 0.125)),
        {"cura": 0.147, "sentar": 0.104, "convenio": 0.134, "duas": 0.117}.get(
            nome, 0.122
        ),
    )
    start = round(s * tempo)
    vozes[ator, start : start + len(x)] += x
    pan = 0.046 if ator else -0.042 if nome != "envia" else 0
    mix[start : start + len(x)] += x[:, None] * [1 - pan, 1 + pan]
energia = np.sqrt(np.mean(vozes.reshape(2, 39 * 30, -1) ** 2, axis=2))
bocas = []
for v in energia:
    a = np.clip((v - 0.014) / 0.21, 0, 1) ** 0.64
    bocas.append(
        np.rint(100 * np.convolve(a, [0.15, 0.73, 0.12], "same")).astype(int).tolist()
    )
(here / "bocas.json").write_text(json.dumps(bocas, separators=(",", ":")) + "\n")
sala = filtrar(ler("academia"), 74, 5800)
sala = nivel(np.r_[sala, sala[: 9 * s]], 0.007)
mix += (
    np.tanh(sala / 0.06)
    * 0.06
    * np.interp(
        t,
        [0, 8.6, 9, 13.1, 13.6, 22.6, 23, 27.5, 28.3, 34.4, 34.7],
        [1, 1, 0.46, 0.46, 1, 1, 0.21, 0.26, 1, 1, 0],
    )[:, None]
)
musica = ler("trama")


def trecho(inicio, fim, quando, ganho):
    x = musica[round(inicio * s) : round(fim * s)]
    i = round(quando * s)
    mix[i : i + len(x)] += x * np.interp(t[i : i + len(x)], *zip(*ganho))[:, None]


trecho(0, 9.65, 0, [(0, 2.45), (5, 2.25), (8, 1.47), (8.8, 1.85), (9.65, 0)])
trecho(
    13.33,
    23.48,
    8.63,
    [
        (8.63, 0),
        (9.15, 0.86),
        (11.2, 0.76),
        (13.32, 0.97),
        (13.56, 0.27),
        (15.3, 0.45),
        (17.39, 0.35),
        (17.59, 0),
    ],
)
trecho(
    26.7, 30.12, 27.68, [(27.68, 0), (28.01, 1.3), (29, 0.8), (30.34, 0.9), (30.87, 0)]
)
trecho(
    30.25,
    35.5,
    33.75,
    [(33.75, 0), (33.94, 1.77), (34.42, 1.13), (35.2, 0.83), (37.39, 1.3), (38.85, 0)],
)
mix *= np.interp(t, [0, 0.03, 38.65, 38.97], [0, 1, 1, 0])[:, None]
wavfile.write(
    here / "audio/mix.wav",
    s,
    np.rint(np.clip(mix, -0.98, 0.98) * 32767).astype("int16"),
)
subprocess.run(
    [
        "ffmpeg",
        "-v",
        "error",
        "-y",
        "-i",
        here / "audio/mix.wav",
        "-af",
        "loudnorm=I=-15:TP=-2:LRA=10",
        "-ar",
        "48000",
        "-b:a",
        "256k",
        here.parent / "public/milagre.mp3",
    ],
    check=True,
)
