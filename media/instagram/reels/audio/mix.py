import numpy as np
from scipy.io import wavfile
from scipy.signal import butter, resample, sosfilt

S = 48000
mix = np.zeros((30 * S, 2))


def read(n):
    r, x = wavfile.read(n + ".wav")
    if r != S:
        raise ValueError(f"{n}.wav precisa estar em {S} Hz")
    return x.astype(float) / 32768


def add(t, x, v, st=0):
    if x.ndim == 1:
        x = np.stack([x * (1 - st), x * (1 + st)], 1)
    a = int(t * S)
    b = min(len(mix), a + len(x))
    mix[a:b] += v * x[: b - a]


def norm(x, level):
    return x * level / np.sqrt(np.mean(x * x))


def speak(n, t, rate=1):
    x = read(n)
    x = resample(x, int(len(x) / rate))
    x = norm(x, 0.165)
    add(t, x, 1)
    add(t + 0.073, x, 0.055, 0.55)
    add(t + 0.119, x, 0.045, -0.45)


speak("inicio", 0.13, 1.035)
speak("duas", 2.65)
speak("agora", 12.47)
speak("duas", 15.18)
speak("reels", 17.13)
speak("final", 22.8)
y = norm(read("score"), 0.1)
T = np.arange(len(y)) / S
vol = np.interp(
    T,
    [
        0,
        0.1,
        3.7,
        4,
        12,
        12.4,
        15.97,
        16.32,
        19.78,
        20,
        22.4,
        22.78,
        28.89,
        29.17,
        29.77,
        29.99,
    ],
    [0, 0.47, 0.47, 0.93, 1, 0.39, 0.39, 0, 0, 0.95, 0.92, 0.42, 0.44, 0.93, 0.85, 0],
)
add(0, y * vol[:, None], 1)
rng = np.random.default_rng(15)


def fx(t, d, f, g, v, p=0, noise=0, attack=0.03):
    a = np.arange(int(S * d)) / S
    u = a / d
    x = np.sin(2 * np.pi * (f * a + (g - f) * a * a / (2 * d)))
    n = sosfilt(
        butter(
            2, [max(60, min(f, g)), max(f, g) + 1000], fs=S, btype="band", output="sos"
        ),
        rng.normal(size=len(a)),
    )
    x = x * (1 - noise) + norm(n, 0.45) * noise
    x *= np.interp(u, [0, attack, 1], [0, 1, 0]) ** 2
    add(t, x, v, p)


for t in [
    0,
    2.38,
    4.14,
    5.14,
    7.07,
    8.85,
    10.52,
    12.18,
    16.31,
    19.93,
    21.8,
    26.03,
    28.3,
]:
    fx(t, 0.30, 400, 110, 0.22, noise=1, attack=0.55)
for j in range(23):
    t = 5.34 + 7 * (1 - (1 - j / 23) ** 1.42)
    fx(t, 0.072, 1250 + 490 * (j % 2), 430, 0.185, 0.28 * (-1) ** j, 0.43)
for t in [4.32, 7.25, 9.05, 10.7, 12.32, 20.39, 21.56, 24.34, 26.31]:
    fx(t, 0.147, 330, 970, 0.155)
for t in [16.48, 20.08, 26.26, 28.57]:
    fx(t, 0.42, 150, 32, 0.34)
for t in [16.62, 16.79, 16.91]:
    fx(t, 0.11, 540, 152, 0.11, noise=0.59)
for t in [24.42, 24.53, 28.57]:
    fx(t, 0.35, 1450, 1452, 0.096)
for t in [26.51, 27.54]:
    fx(t, 0.24, 607, 530, 0.125, noise=0.76)
    fx(t + 0.064, 0.18, 2000, 1995, 0.053)
mix = np.tanh(mix * 1.52) * 0.9
wavfile.write("mix.wav", S, (mix * 32767).astype("int16"))
