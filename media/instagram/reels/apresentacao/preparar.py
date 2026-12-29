"""Prepara os prints do Android e a trilha na pasta de render temporária."""

import shutil
import sys
import wave
from pathlib import Path

import numpy as np

here = Path(__file__).resolve().parent
root = here.parents[3]
target = Path(sys.argv[1]).resolve()
if target.is_relative_to(root):
    raise ValueError("Escolha uma pasta fora do repositório.")
target.mkdir(exist_ok=True, parents=True)
source = root / "app/src/test/screenshots"
for name in [
    "today",
    "today-night",
    "onboarding-focus",
    "week-changed",
    "food",
    "food-meal",
    "training-review",
    "history",
    "history-share",
]:
    shutil.copyfile(source / f"{name}.png", target / f"{name}.png")

# 120 bpm. Repete dois compassos e coloca a última nota na entrada da marca.
with wave.open(str(here / "pulso.wav"), "rb") as sound:
    params = sound.getparams()
    rate = params.framerate
    data = np.frombuffer(sound.readframes(params.nframes), dtype="<i2").reshape(-1, 2)
    assert params.sampwidth == 2 and rate == 48000
master = data.copy()
cut = rate * 20
attack = 960
fade = np.linspace(0, 1, attack)[:, None]
master[cut:] = data[rate * 16 : rate * 26]
master[cut - attack : cut] = (
    data[cut - attack : cut] * (1 - fade) + data[rate * 16 - attack : rate * 16] * fade
)
master[-rate:] = master[-rate:] * np.linspace(1, 0, rate)[:, None]
with wave.open(str(target / "ritmo.wav"), "wb") as out:
    out.setparams(params)
    out.writeframes(master.tobytes())
