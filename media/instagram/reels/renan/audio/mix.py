"""Trilha, efeitos e voz no tempo do roteiro. Gera audio/mix.wav e public/renan.mp3.

Tudo é posicionado pelo nome do passo, então a mixagem acompanha a voz sem ajuste. Precisa de NumPy, SciPy,
FFmpeg e das notas que audio/gerar.py cria.
"""

import json
import subprocess
from functools import cache
from pathlib import Path

import numpy as np
from scipy.io import wavfile
from scipy.signal import butter, resample_poly, sosfilt

aqui = Path(__file__).resolve().parent
S = 48000
FPS = 30
roteiro = json.loads((aqui.parent / "roteiro.json").read_text())
gravado = json.loads((aqui / "gravado.json").read_text())

ini, fim, cenas, agora = {}, {}, [], 0
for p in roteiro["passos"]:
    d = round(gravado.get(p["id"], p)["dur"] * FPS + 1e-9) / FPS
    if "cena" in p:
        cenas.append((p["cena"], agora))
    ini[p["id"]], fim[p["id"]] = agora, agora + d
    agora += d
TOTAL = agora
N = round(TOTAL * S)
musica, efeitos, voz = np.zeros((N, 2)), np.zeros((N, 2)), np.zeros(N)
rng = np.random.default_rng(2027)


def em(passo: str, k: float = 0) -> float:
    return ini[passo] + (fim[passo] - ini[passo]) * k


@cache
def ler(caminho: str) -> np.ndarray:
    s, x = wavfile.read(aqui / (caminho + ".wav"))
    x = x.astype(float) / np.iinfo(x.dtype).max if x.dtype.kind == "i" else x.astype(float)
    if x.ndim > 1:
        x = x.mean(axis=1)
    return resample_poly(x, S, s) if s != S else x


def por(bus: np.ndarray, x: np.ndarray, t: float, ganho: float = 1, pan: float = 0) -> None:
    i = round(t * S)
    if i < 0:
        x, i = x[-i:], 0
    x = x[: max(0, N - i)]
    bus[i : i + len(x)] += ganho * x[:, None] * [1 - max(pan, 0), 1 + min(pan, 0)]


def som(nome: str, t: float, ganho: float = 1, pan: float = 0, corta: float = 0, tom: float = 1, pico: bool = True) -> None:
    """Toca um efeito com o pico em `t`. `tom` muda altura e velocidade juntas."""
    x = ler("sons/" + nome)
    if tom != 1:
        x = np.interp(np.arange(0, len(x) - 1, tom), np.arange(len(x)), x)
    if corta:
        n = min(len(x), round(corta * S))
        x = x[:n] * np.minimum(1, np.linspace(6, 0, n))
    por(efeitos, x, t - (np.argmax(np.abs(x)) / S if pico else 0), ganho, pan)


@cache
def amostras(inst: str) -> list[int]:
    return sorted(int(p.stem) for p in (aqui / "notas" / inst).glob("*.wav"))


def nota(inst: str, m: int, t: float, dur: float, v: float = 0.5, pan: float = 0) -> None:
    base = min(amostras(inst), key=lambda a: abs(a - m))
    x = ler(f"notas/{inst}/{base}")
    passo = 2 ** ((m - base) / 12)
    n = min(round((dur + 0.12) * S), int(len(x) / passo) - 1)
    x = np.interp(np.arange(n) * passo, np.arange(len(x)), x)
    k = min(n, round(0.12 * S))
    x[-k:] *= np.linspace(1, 0, k)
    por(musica, x, t, v, pan)


def metal(ms: list[int], t: float, dur: float, v: float = 0.2) -> None:
    """Naipe de metais de brinquedo: dentes de serra que abrem e fecham o brilho."""
    n = round((dur + 0.1) * S)
    x = np.arange(n) / S
    y = np.zeros(n)
    for m in ms:
        f = 440 * 2 ** ((m - 69) / 12)
        for des in (-0.004, 0, 0.005):
            fase = f * (1 + des) * x + 0.0016 * np.sin(2 * np.pi * 5.4 * x) * np.minimum(1, x * 3)
            for h in range(1, 9):
                if f * h < 9000:
                    y += np.sin(2 * np.pi * h * fase) / h * np.exp(-h * 0.13 - 1.2 * h * np.exp(-x * 26))
    env = np.minimum(1, x / 0.03) * np.minimum(1, np.maximum(0, (dur + 0.1 - x) / 0.1)) * (0.72 + 0.28 * np.exp(-x * 5))
    por(musica, y * env / (3 * len(ms)), t, v * 2.2)


def bumbo(t: float, v: float = 0.5) -> None:
    x = np.arange(round(0.26 * S)) / S
    por(musica, np.sin(2 * np.pi * (48 * x + 9 * (1 - np.exp(-x * 34)))) * np.exp(-x * 15), t, v)


def caixa(t: float, v: float = 0.3) -> None:
    n = round(0.16 * S)
    x = np.arange(n) / S
    r = sosfilt(butter(2, [900, 7800], fs=S, btype="bandpass", output="sos"), rng.normal(size=n))
    por(musica, r * np.exp(-x * 30) + 0.5 * np.sin(2 * np.pi * 190 * x) * np.exp(-x * 38), t, v)


def chimbal(t: float, v: float = 0.1, pan: float = 0.2) -> None:
    n = round(0.05 * S)
    r = sosfilt(butter(2, 7000, fs=S, btype="highpass", output="sos"), rng.normal(size=n))
    por(musica, r * np.exp(-np.arange(n) / S * 95), t, v, pan)


def compassos(a: float, z: float, bpm: float):
    """Tempos de colcheia entre a e z, com o número de cada um."""
    c = 30 / bpm
    return [(i, a + i * c, c) for i in range(int((z - a) / c + 0.999))]


# ---------- 1. Entrada de herói ----------
som("porta", em("chute") + 0.02, 1.0)
som("impacto", em("chute") + 0.03, 0.34, corta=1.4)
som("pouso", em("chute") + 0.24, 0.8)
som("torcida", em("esquece"), 0.2, corta=em("morreu") - em("esquece") + 0.05, pico=False)
t0 = em("chute") + 0.24
for k, (d, acorde) in enumerate([(0, [60, 64, 67]), (0.17, [60, 64, 67]), (0.34, [65, 69, 72]), (0.68, [67, 71, 74]), (1.02, [72, 76, 79])]):
    if t0 + d < em("morreu") - 0.25:
        metal(acorde, t0 + d, 0.13 if k < 2 else 0.3 if k < 4 else max(0.3, em("morreu") - t0 - d - 0.2), 0.15)
        bumbo(t0 + d, 0.34)
som("fita", em("morreu") - 0.1, 0.22, corta=0.5, pico=False)
som("braam", em("morreu", 0.38), 0.42, corta=2.0)
nota("church_bell", 48, em("morreu", 0.38), 2.2, 0.42)

# ---------- 2. Velório ----------
som("tecido", em("chapeu", 0.25), 0.4, -0.2)
for d, ms, dur in [(0, (41, 53, 56, 60), 0.62), (0.68, (41, 53, 56, 60), 0.34), (1.05, (41, 53, 56, 60), 0.3), (1.38, (36, 52, 55, 60), 1.2)]:
    t = em("chapeu", 0.6) + d
    if t < em("virada") - 0.15:
        for m in ms:
            nota("grand_piano", m, t, min(dur, em("virada") - t), 0.2, 0.1)

# ---------- 3. Promessas ----------
def festa(a: float, z: float, v: float = 1, bpm: float = 148) -> None:
    graves = [36, 36, 41, 43]
    riff = [72, 76, 79, 76, 77, 81, 79, 74]
    for i, t, c in compassos(a, z, bpm):
        if i % 2 == 0:
            bumbo(t, 0.42 * v)
            nota("upright_bass", graves[(i // 8) % 4] + (12 if i % 4 == 2 else 0), t, c, 0.44 * v)
        else:
            chimbal(t, 0.12 * v)
        if i % 4 == 2:
            caixa(t, 0.24 * v)
        nota("marimba", riff[i % 8] + [0, 0, 5, 7][(i // 8) % 4] - (12 if i % 8 == 7 else 0), t, c * 1.4, 0.27 * v, 0.18)
        if i % 2:
            for m in (60, 64, 67):
                nota("pizzicato", m + [0, 0, 5, 7][(i // 8) % 4], t, c, 0.13 * v, -0.25)


festa(em("virada"), em("coxinha") - 0.12)
som("vento", em("virada"), 0.5)
for k in range(7):
    som("check", em("todo-dia", 0.03 + k * 0.125), 0.34, -0.3 + k * 0.1, tom=1 + 0.05 * k)
som("vento", em("cinco-litros"), 0.5)
som("agua", em("cinco-litros", 0.3), 0.34, corta=fim["respira-2"] - em("cinco-litros", 0.3), pico=False)
for k in range(4):
    som("gole", em("cinco-litros", 0.34 + k * 0.17), 0.42, tom=0.72 + 0.05 * k)
meio = em("coxinha", 0.5)
for k, m in enumerate([64, 67, 71, 76, 79]):
    nota("harp", m, em("coxinha") + k * 0.11, max(0.3, meio - em("coxinha") - k * 0.11), 0.3)
som("rasgo", meio + 0.1, 0.85)
metal([48, 55, 60, 63], meio, 0.42, 0.18)
bumbo(meio, 0.6)
som("vento", fim["coxinha"] + 0.1, 0.3, tom=0.7)

# ---------- 4. Bolão ----------
andar = [45, 52, 57, 52, 44, 52, 56, 52]
for i, t, c in compassos(em("quadro"), fim["palpite"] - 0.1, 118):
    if i % 2 == 0:
        nota("upright_bass", andar[(i // 2) % 8] - 12, t, c * 1.5, 0.42)
    if i % 8 in (1, 3, 4, 6, 7):
        nota("pizzicato", [69, 0, 0, 72, 71, 0, 68, 64][i % 8] or 69, t, c, 0.24, 0.22)
    if i % 4 == 2:
        chimbal(t, 0.1)
som("pop", em("semana", 0.5), 0.5, -0.3)
som("caneta", em("escreve", 0.3), 0.55, -0.15, corta=0.62, pico=False)
som("pop", fim["otimista"] + 0.02, 0.7, tom=0.85)

# ---------- 5. Três dias de preguiça ----------
corte = em("hoje-segunda", 0.42)
acordes = [(48, 55, 64, 71), (45, 55, 60, 67), (50, 57, 65, 72), (43, 55, 59, 65)]
for i, t, c in compassos(em("sofa"), corte - 0.05, 96):
    ms = acordes[(i // 8) % 4]
    if i % 8 in (0, 5):
        nota("upright_bass", ms[0] - 12, t, c * 2, 0.4)
    if i % 8 in (1, 3, 4, 6):
        for k, m in enumerate(ms[1:]):
            nota("nylon_guitar", m, t + k * 0.012, c * 1.2, 0.17, -0.18)
    if i % 2:
        chimbal(t, 0.05)
for d, dia in enumerate(["sofa", "gota", "coberta"]):
    som("porta", em(dia) + 0.02, 0.3, tom=1.5 - 0.15 * d, corta=0.3)
som("aviso", em("sofa") + 0.34, 0.62, 0.2)
som("controle", em("controle") + 0.06, 0.85, 0.2)
som("gota", em("gota") + 0.7, 0.95, -0.4)
som("passaro", em("sol"), 0.28, -0.4, corta=1.0, pico=False)
som("coberta", em("coberta") + 0.1, 0.35)
som("fita", corte - 0.04, 0.3, corta=0.6, pico=False)
g = ler("sons/grilos")
n = round((em("a-outra") - corte - 0.15) * S)
por(efeitos, np.resize(g, n) * np.minimum(1, np.minimum(np.linspace(0, 5, n), np.linspace(8, 0, n))), corte + 0.15, 1.5)
som("coberta", em("some", 0.35), 0.6)
som("tecido", em("some", 0.2), 0.3)

# ---------- 6. Um mês em um segundo ----------
t = em("folhas")
for dia in range(1, 28):
    q = em("folhas", (dia / 27) ** (1 / 1.7))
    som("folha", q, 0.3, 0.2 * (-1) ** dia, tom=1 + 0.012 * dia)
    nota("music_box", [72, 76, 79, 84, 83, 79, 76, 74][dia % 8] + 12 * (dia > 16), q, 0.25, 0.24)
for k, m in enumerate([72, 76, 79, 84, 88]):
    nota("harp", m, em("virou-vaso") + 0.06 * k, 1.1, 0.26)
som("pop", em("virou-vaso") + 0.14, 0.7)
som("vento", em("virou-vaso", 0.93), 0.35, tom=0.8)

# ---------- 7. Padaria ----------
som("sino", em("sininho") + 0.12, 0.42, -0.5)
som("passos", em("sininho") + 0.14, 0.5, -0.3, pico=False)
valsa = [(53, 57, 60), (52, 55, 60), (50, 53, 57), (48, 52, 55)]
for i, t, c in compassos(em("sininho"), em("renan") - 0.05, 168):
    ms = valsa[(i // 6) % 4]
    if i % 6 == 0:
        nota("upright_bass", ms[0] - 12, t, c * 2, 0.34)
    elif i % 2 == 0:
        for m in ms:
            nota("nylon_guitar", m + 12, t, c, 0.13, 0.2)
som("risco", em("renan") + 0.02, 0.42, corta=0.5)
som("vento", em("vira", 0.45), 0.35, 0.2, tom=0.75)
som("mordida", em("vira", 0.8), 0.45, 0.2)
for k in (0.2, 0.6):
    som("mordida", em("engole", k * 0.4), 0.2, 0.2, tom=1.3)
som("gole", em("engole", 0.55), 0.7, 0.2, tom=0.55)
for d, ms in [(0, (60, 64, 67)), (0.15, (60, 64, 67)), (0.3, (65, 69, 72))]:
    if em("antigo", 0.55) + d < fim["antigo"] + 0.3:
        for m in ms:
            nota("marimba", m, em("antigo", 0.55) + d, 0.5, 0.22)
som("tecido", em("chapeu-2", 0.3), 0.35, -0.3)
calor = [(48, 55, 64, 67), (45, 52, 60, 64), (41, 53, 60, 69), (43, 55, 59, 67)]
passo = max(0.42, (fim["amanha"] - em("outra-pessoa")) / 8)
for i in range(8):
    t = em("outra-pessoa") + i * passo
    if t < fim["pensa"]:
        ms = calor[(i // 2) % 4]
        nota("grand_piano", ms[0], t, passo * 1.6, 0.2) if i % 2 == 0 else None
        for k, m in enumerate(ms[1:]):
            nota("nylon_guitar", m, t + 0.03 * k, passo * 1.5, 0.17, 0.15)
som("pop", em("fechado") + 0.05, 0.45, 0.3)
som("fita", em("fechado", 0.55), 0.24, corta=0.5, pico=False)
n = round((fim["camera"] - em("camera", 0.05)) * S)
por(efeitos, np.resize(g, n) * np.minimum(1, np.minimum(np.linspace(0, 6, n), np.linspace(8, 0, n))), em("camera", 0.05), 1.3)

# ---------- 8. Fecho ----------
som("vento", em("cartao") + 0.04, 0.5)
festa(em("cartao"), fim["assina"] - 0.42, 0.85)
som("pop", em("manda") + 0.06, 0.5)
som("pop", em("manda", 0.55) + 0.06, 0.6, tom=0.85)
som("vento", em("cartao") + 1.35, 0.35, 0.3, tom=1.2)
for m in (60, 64, 67, 72):
    nota("marimba", m + 12, fim["assina"] - 0.4, 0.4, 0.25)
metal([60, 67, 72], fim["assina"] - 0.4, 0.26, 0.13)
bumbo(fim["assina"] - 0.4, 0.5)

# ---------- Voz e equilíbrio ----------
tem_voz = False
for p in roteiro["passos"]:
    if p["id"] in gravado:
        tem_voz = True
        x = sosfilt(butter(2, [85, 13500], fs=S, btype="bandpass", output="sos"), ler("vozes/" + p["id"]))
        ativo = x[np.abs(x) > 0.02]
        x = np.tanh(0.16 * x / np.sqrt(np.mean(ativo**2)) * 1.25) / 1.25
        i = round(ini[p["id"]] * S)
        voz[i : i + len(x)] += x[: N - i] * p.get("ganho", 1)
falando = np.zeros(N)
for p in roteiro["passos"]:
    if "quem" in p:
        falando[round(ini[p["id"]] * S) : round(fim[p["id"]] * S)] = 1
k = round(0.09 * S)
falando = np.convolve(falando, np.ones(k) / k, "same")[:, None]
abaixa = 0.55 if tem_voz else 0.2
mix = musica * 0.62 * (1 - abaixa * falando) + efeitos * 0.55 * (1 - 0.35 * abaixa * falando) + voz[:, None]
ar = sosfilt(butter(2, [90, 900], fs=S, btype="bandpass", output="sos"), rng.normal(size=N))
mix += 0.0016 * (ar / ar.std())[:, None]  # ar da sala, pra pausa não virar silêncio digital
mix = np.tanh(mix * 1.05) / 1.05
k = round(0.03 * S)
mix[-k:] *= np.linspace(1, 0, k)[:, None]
wavfile.write(aqui / "mix.wav", S, np.rint(np.clip(mix, -0.98, 0.98) * 32767).astype("int16"))
subprocess.run(
    ["ffmpeg", "-v", "error", "-y", "-i", aqui / "mix.wav", "-af", "loudnorm=I=-15:TP=-2:LRA=10",
     "-ar", "48000", "-b:a", "192k", aqui.parent.parent / "public/renan.mp3"],
    check=True,
)
print(f"{TOTAL:.2f} s, {'com' if tem_voz else 'sem'} voz")
