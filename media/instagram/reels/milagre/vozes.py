"""Gera as falas em uma pasta nova, com as vozes do primeiro episódio."""

import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "audio"))
import vozes as inworld

M = inworld.MASCOTE
D = inworld.ALUNO
inworld.FALAS = [
    (
        "ex",
        D,
        "[say casually, amused and curious] Ué, esse aí não é aquele teu antigo parceiro de treino?",
    ),
    (
        "superei",
        M,
        "[say confidently but trying to hide the hurt] É, mano. Mas já superei.",
    ),
    (
        "story",
        D,
        "[say in a low, concerned tone, warning a close friend] Então não vê o próximo story...",
    ),
    ("volta", M, "[say abruptly in a startled voice] Pera, pera... volta esse vídeo!"),
    (
        "novo",
        D,
        "[say in a casual, conversational tone, speaking quickly] Esse aí deve ser o novo parceiro dele.",
    ),
    (
        "convenio",
        M,
        "[say incredulously and with sarcasm] Parceiro?! [say with indignation] Pergunta se esse cara aceita convênio, porra!",
    ),
    ("porque", D, "[say genuinely confused] Ué, por quê?"),
    (
        "cura",
        M,
        "[say in an angry loud voice, in disbelief, emphasizing the last two words] Em dois treinos, curou o joelho que doía há dois ANOS!",
    ),
    (
        "sentar",
        M,
        "[say quietly, defeated and heartbroken] Mano... deixa eu sentar um pouquinho?",
    ),
    (
        "envia",
        M,
        "[say with a mischievous friendly smile] Manda pro amigo que só sente o joelho no dia de perna!",
    ),
]
if __name__ == "__main__":
    inworld.gerar(Path(sys.argv[1]))
