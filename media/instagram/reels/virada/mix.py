"""Remonta o som a partir das tomadas MP3 do Fish e do WAV estéreo da trilha."""

import json
import subprocess
import sys
from pathlib import Path

import numpy as np
from scipy.io import wavfile
from scipy.signal import butter, sosfilt

here = Path(__file__).resolve().parent
d = Path(sys.argv[1])
fs = 48000
n = 37 * fs
x = np.arange(n) / fs


def ler(file, channels=1):
    cmd = [
        "ffmpeg",
        "-v",
        "error",
        "-i",
        str(file),
        "-ar",
        str(fs),
        "-ac",
        str(channels),
        "-f",
        "f32le",
        "-",
    ]
    a = np.frombuffer(subprocess.check_output(cmd), dtype="<f4").astype(float)
    return a if channels == 1 else a.reshape(-1, channels)


def corta(m, times):
    return np.interp(x, *zip(*times))[:, None] * m


def escala(a, alvo):
    return a * alvo / np.sqrt(np.mean(a**2) + 1e-12)


m = ler(d / "trilha.wav", 2)[:n]
out = corta(
    m,
    [
        (0, 0.71),
        (2.62, 0.88),
        (3, 0.38),
        (7.98, 0.44),
        (8.65, 0.86),
        (11.65, 0.81),
        (11.9, 0.36),
        (13.85, 0.42),
        (14.22, 0.86),
        (19.92, 0.88),
        (20.32, 0.32),
        (23.82, 0.33),
        (24.08, 0.75),
        (25.3, 0),
        (25.98, 0),
        (26.06, 0.42),
        (27.8, 0.42),
        (28, 0.49),
        (29.22, 0),
        (31.97, 0),
        (32.08, 0.57),
        (32.44, 0.34),
        (35.68, 0.41),
        (36.84, 0),
    ],
)
sala = ler(here.parent / "audio/academia.wav", 2)
out += corta(
    escala(np.concatenate([sala, sala])[:n], 0.007),
    [
        (0, 1),
        (2.8, 1),
        (3.22, 0.7),
        (8.7, 0.7),
        (9.12, 1),
        (16.52, 1),
        (18.63, 0.08),
        (24, 0.1),
        (25.1, 0.4),
        (32, 0.38),
        (32.15, 0),
    ],
)
bocas = np.zeros((3, n))


def ler_fala(key):
    raw = ler(d / "fish" / (key + ".mp3"))
    return sosfilt(butter(2, 85, "highpass", fs=fs, output="sos"), raw)


def inserir(a, t, vol, pitch=1, pan=0, room=0, person=None):
    a = np.interp(np.arange(0, len(a), pitch), np.arange(len(a)), a)
    a = np.tanh(escala(a, 0.13) * 1.7)
    a = escala(a, vol)
    a[:160] *= np.linspace(0, 1, 160)
    a[-460:] *= np.linspace(1, 0, 460)
    i = round(t * fs)
    out[i : i + len(a)] += a[:, None] * [1 - pan, 1 + pan]
    if person is not None:
        bocas[person, i : i + len(a)] += a
    if room:
        for j in range(11):
            b = i + round(fs * (0.031 + j * 0.021 + 0.012 * np.sin(j * 3.72)))
            r = (-1) ** j * 0.58
            out[b : b + len(a)] += room * (0.82**j) * a[:, None] * [1 - r, 1 + r]


tempos = [0.09, 1.13, 2.1, 3.33, 4.73, 6.08, 7.49, 8.85, 10.03, 11.1]
cortes = [
    [0, 0.99, 1.97, 2.75, 3.59, 4.46, 5.4, 6.24, 7.05, 7.97, 8.72],
    [0, 1.04, 2.05, 3.03, 3.98, 4.93, 5.8, 6.72, 7.64, 8.66, 9.45],
    [0, 0.95, 1.91, 2.65, 3.51, 4.38, 5.30, 6.14, 6.93, 7.9, 8.62],
]
for j, key in enumerate(["conta", "conta2", "conta3"]):
    a = ler_fala(key)
    for k, t in enumerate(tempos):
        v = a[
            max(0, int((cortes[j][k] - 0.054) * fs)) : int(
                (cortes[j][k + 1] - 0.09) * fs
            )
        ]
        g = 0.012 if 3 <= k <= 6 else 0.068
        inserir(
            v,
            t + [0.018, 0.06, 0][j],
            g,
            [0.93, 1.02, 1.115][j],
            [-0.4, 0.33, 0.01][j],
            0.114,
            2,
        )
        inserir(
            v,
            t + [0.11, -0.043, 0.075][j],
            g * 0.49,
            [1.07, 0.938, 0.88][j],
            [0.3, -0.3, -0.13][j],
            0.136,
        )
for args in [
    ("choro", 3.22, 0.128, 1.077, -0.04, 0.036, 0),
    ("grita", 11.89, 0.044, 1.004, -0.48, 0.14, None),
    ("grita2", 11.99, 0.056, 0.89, 0.48, 0.16, None),
    ("virada", 11.93, 0.156, 1.065, 0, 0.095, 0),
    ("peito", 20.42, 0.132, 1.077, -0.025, 0.04, 0),
    ("dono", 29.56, 0.122, 0.958, 0.02, 0.022, 1),
    ("envia", 32.47, 0.142, 1.037, 0, 0, 0),
]:
    inserir(ler_fala(args[0]), *args[1:])
rms = np.sqrt(np.mean(bocas.reshape(3, -1, 1600) ** 2, axis=2))
boca = [
    np.round(
        np.convolve(
            np.clip((a - 0.008) / 0.185, 0, 1) ** 0.7, [0.21, 0.62, 0.17], "same"
        )
        * 100
    )
    .astype(int)
    .tolist()
    for a in rms
]
(here / "bocas.json").write_text(json.dumps(boca, separators=(",", ":")) + "\n")
wavfile.write(d / "som.wav", fs, np.tanh(out * 1.18).astype("float32"))
subprocess.run(
    [
        "ffmpeg",
        "-v",
        "error",
        "-y",
        "-i",
        str(d / "som.wav"),
        "-af",
        "loudnorm=I=-15:TP=-2:LRA=9",
        "-ar",
        "48000",
        "-b:a",
        "256k",
        str(here.parent / "public" / "virada.mp3"),
    ],
    check=True,
)
