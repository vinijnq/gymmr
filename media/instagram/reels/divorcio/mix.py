"""Cria a mixagem e os movimentos de boca do episódio 02."""

import json
import subprocess
from pathlib import Path

import numpy as np
from scipy.io import wavfile
from scipy.signal import butter, sosfilt

root = Path(__file__).resolve().parent
rate = 48000
length = 30 * rate
seconds = np.arange(length) / rate
# Gravações em pt-BR, inworld/inworld-tts-2-realtime:free, 48 kHz.
lines = [
    ("papo", 0.00, "Leandro"),
    ("ih", 2.29, "Enzo"),
    ("pessoa", 3.98, "Leandro"),
    ("como", 6.64, "Enzo"),
    ("hora", 7.97, "Leandro"),
    ("anos", 9.95, "Enzo"),
    ("promessa", 12.24, "Enzo"),
    ("pote", 15.78, "Enzo"),
    ("quem", 18.29, "Enzo"),
    ("guarda", 20.35, "Leandro"),
    ("terca", 23.89, "Enzo"),
    ("fim", 25.94, "Enzo"),
]


def read(name):
    sr, x = wavfile.read(root / "audio" / f"{name}.wav")
    assert sr == rate
    return x / 32768.0


def rms(x):
    return np.sqrt(np.mean(x**2))


def filter_audio(x, lo, hi):
    return sosfilt(
        butter(2, [lo, hi], fs=rate, btype="bandpass", output="sos"), x, axis=0
    )


def level(x, loud):
    return x * loud / rms(x)


voices = np.zeros((2, length))
mix = np.zeros((length, 2))
for name, start, who in lines:
    phone = who == "Leandro" and name != "guarda"
    x = filter_audio(read(name), 125 if phone else 65, 5450 if phone else 11500)
    x = level(
        np.tanh(level(x, 0.116)), 0.114 if name in ("anos", "pote", "papo") else 0.129
    )
    s = round(start * rate)
    voices[int(who == "Leandro"), s : s + len(x)] = x
    pan = 0.046 if who == "Leandro" else -0.034 if name != "fim" else 0
    mix[s : s + len(x)] += x[:, None] * [1 - pan, 1 + pan]
mouth = []
for x in voices:
    power = np.sqrt(np.mean(x.reshape(900, -1) ** 2, axis=1))
    v = np.clip((power - 0.011) / 0.22, 0, 1) ** 0.68
    mouth.append(
        np.rint(100 * np.convolve(v, [0.17, 0.71, 0.12], "same")).astype(int).tolist()
    )
(root / "bocas.json").write_text(json.dumps(mouth, separators=(",", ":")) + "\n")


def bed(name, loud, curve):
    x = level(filter_audio(read(name), 65, 14000), loud)
    return x * np.interp(seconds, *zip(*curve))[:, None]


mix += bed(
    "chuva",
    0.009,
    [
        (0, 0.8),
        (9.4, 0.85),
        (10, 0.12),
        (15.3, 0.15),
        (15.9, 0.87),
        (20.2, 0.7),
        (20.5, 0.24),
        (23.6, 0.24),
        (24, 0.6),
        (25.85, 0.65),
        (26.4, 0),
    ],
)
mix += bed(
    "novela",
    0.036,
    [
        (0, 0.4),
        (2.9, 0.5),
        (6, 0.76),
        (8, 0.49),
        (9.5, 1.23),
        (10.5, 0.74),
        (14, 0.83),
        (15.55, 1.18),
        (16.2, 0.7),
        (17.7, 0.74),
        (18.15, 0),
        (24.85, 0),
        (25.83, 1.2),
        (26.2, 0.83),
        (29.5, 1.15),
    ],
)
mix *= np.interp(seconds, [0, 0.032, 29.69, 29.988], [0, 1, 1, 0])[:, None]
wavfile.write(
    root / "audio" / "mix.wav",
    rate,
    np.rint(np.clip(mix, -0.98, 0.98) * 32767).astype("int16"),
)
subprocess.run(
    [
        "ffmpeg",
        "-v",
        "error",
        "-y",
        "-i",
        str(root / "audio" / "mix.wav"),
        "-af",
        "loudnorm=I=-15:TP=-2:LRA=9",
        "-ar",
        "48000",
        "-b:a",
        "256k",
        str(root.parent / "public" / "divorcio.mp3"),
    ],
    check=True,
)
