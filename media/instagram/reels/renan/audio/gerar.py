"""Gera os efeitos e as notas da trilha com o earshot. Rode uma vez, antes de mix.py.

A ferramenta vem do GitHub (github.com/Leonxlnx/earshot), porque o nome no PyPI é de outro projeto.
"""

from pathlib import Path

from earshot import api

aqui = Path(__file__).resolve().parent
SONS = {
    "porta": ("impact/slam", "a wooden door slammed hard"),
    "impacto": ("boom/wide", "a cinematic impact"),
    "braam": ("braam/hit", "a cinematic braam"),
    "pouso": ("land/soft", "a soft landing"),
    "torcida": ("crowd/cheer", "a crowd cheering"),
    "tecido": ("cloth/rustle", "cloth rustle"),
    "check": ("check", "a ballpoint pen clicked"),
    "agua": ("drink/pour", "water poured into a mug"),
    "gole": ("water/plop", "a plop in water"),
    "rasgo": ("paper/rip", "a sheet of paper torn off"),
    "caneta": ("marker/whiteboard", "a marker on a whiteboard"),
    "pop": ("pop/soft", "a soft pop"),
    "aviso": ("notify/knock", "a notification"),
    "controle": ("switch/push", "a push button"),
    "gota": ("water/drop", "a water drop"),
    "passaro": ("chirp/robin", "a robin chirping"),
    "coberta": ("whoosh/cloth", "a flag of cloth flapping once"),
    "folha": ("paper/card", "a playing card dealt"),
    "fita": ("stop/tape", "a tape stop"),
    "risco": ("record/scratch", "a record scratch"),
    "grilos": ("night/crickets", "crickets"),
    "sino": ("bell/shop", "a shop door bell"),
    "passos": ("step/tile", "footsteps on tile"),
    "mordida": ("apple/bite", "biting an apple"),
    "vento": ("whoosh/fast", "a fast whoosh"),
    "rufo": ("drum/roll", "a snare drum roll"),
}
NOTAS = {
    "pizzicato": range(48, 82, 3),
    "marimba": range(48, 88, 4),
    "upright_bass": range(28, 52, 3),
    "grand_piano": range(36, 80, 4),
    "nylon_guitar": range(45, 80, 3),
    "music_box": range(67, 97, 4),
    "church_bell": (48,),
    "harp": range(48, 92, 4),
}

TOM = "C C# D D# E F F# G G# A A# B".split()

if __name__ == "__main__":
    pedidos = [
        {"name": n, "sound": "pen/ballpoint" if s == "check" else s, "want": w}
        for n, (s, w) in SONS.items()
    ]
    api.make_set({"sounds": pedidos}, out=str(aqui / "sons"), mono=True)
    for nome, alturas in NOTAS.items():
        api.make_set(
            {
                "sounds": [
                    {"name": str(m), "sound": "note/" + nome, "want": nome + " note",
                     "pitch": TOM[m % 12] + str(m // 12 - 1)}
                    for m in alturas
                ]
            },
            out=str(aqui / "notas" / nome),
            mono=True,
        )
