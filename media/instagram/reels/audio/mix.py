"""Run inside audio/. Export both the soundtrack and the dialogue animation cues."""

import json
import subprocess
from pathlib import Path

import numpy as np
from scipy.io import wavfile
from scipy.signal import butter, sosfilt

S = 48000
LENGTH = 30 * S
mix = np.zeros((LENGTH, 2))
seconds = np.arange(LENGTH) / S
voices = np.zeros((2, LENGTH))
cues = [
    ("inicio", 0.04, 0),
    ("duas", 2.42, 1),
    ("boa", 4.12, 0),
    ("agora", 12.39, 0),
    ("ainda", 15.12, 1),
    ("reels", 16.46, 1),
    ("suspiro", 20.19, 0),
    ("final", 22.73, 0),
]


def load(n):
    r, x = wavfile.read(n + ".wav")
    assert r == S
    return x.astype(float) / 32768


def filt(x, lo, hi):
    return sosfilt(butter(2, [lo, hi], fs=S, btype="bandpass", output="sos"), x, axis=0)


def rms(x):
    return np.sqrt(np.mean(x**2))


for i, (n, t, character) in enumerate(cues):
    x = filt(load(n), 62 if character else 76, 11500)
    # Mild compression. Preserve syllables and breaths.
    x = np.tanh(x * 0.111 / rms(x))
    x *= 0.129 / rms(x) * (0.92 if n == "suspiro" else 1)
    start = round(t * S)
    limit = round(cues[i + 1][1] * S) if i + 1 < len(cues) else LENGTH
    if start + len(x) > LENGTH or np.any(np.abs(x[limit - start :]) > 0.011):
        raise ValueError(
            f"Ajuste a duração de {n}.wav antes de mixar (máximo de {(limit - start) / S:.2f} s)."
        )
    voices[character, start : start + len(x)] = x
    balance = 0.046 if character else (-0.046 if n != "final" else 0)
    mix[start : start + len(x)] += x[:, None] * [1 - balance, 1 + balance]

# 30 fps mouth openings from each voice separately, before music and ambience.
energy = np.sqrt(np.mean(voices.reshape(2, 900, -1) ** 2, axis=2))
cues_by_frame = []
for e in energy:
    a = np.clip((e - 0.011) / 0.22, 0, 1) ** 0.65
    a = np.convolve(a, [0.14, 0.76, 0.1], mode="same")
    cues_by_frame.append(np.round(100 * a).astype(int).tolist())
Path("../bocas.json").write_text(
    json.dumps(cues_by_frame, separators=(",", ":")) + "\n"
)
room = filt(load("academia"), 65, 4900)
room = 0.006 * room / rms(room)
mix += np.tanh(room / 0.049) * 0.049
# A solo guitar only during the time lapse and the transition back to training.
g = filt(load("score"), 75, 7000)
g *= 0.054 / rms(g)
gain = np.interp(
    seconds,
    [
        0,
        4.95,
        5.51,
        11.58,
        12.49,
        20.9,
        21.86,
        22.48,
        22.71,
        29.05,
        29.25,
        29.48,
        29.98,
    ],
    [0, 0, 0.88, 0.88, 0, 0, 0.82, 0.82, 0.39, 0.39, 0.83, 0.78, 0],
)
mix += g * gain[:, None]
mix *= np.interp(seconds, [0, 0.076, 29.84, 30], [0, 1, 1, 0])[:, None]
wavfile.write("mix.wav", S, (np.clip(mix, -0.98, 0.98) * 32767).astype("int16"))
subprocess.run(
    [
        "ffmpeg",
        "-v",
        "error",
        "-y",
        "-i",
        "mix.wav",
        "-af",
        "loudnorm=I=-15:TP=-2:LRA=9",
        "-ar",
        "48000",
        "-b:a",
        "256k",
        "../public/som.mp3",
    ],
    check=True,
)
