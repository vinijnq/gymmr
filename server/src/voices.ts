/**
 * The voices to pick from, by the name the app knows them by, which is stored on phones and never changes. All
 * of them are Brazilian. `inworld` is the one the person picks, and `fish` the closest there is in Fish
 * Audio's public library, for when Inworld does not answer.
 */
const FISH = { woman: "85c8638781a241f4bb3a866721e8507f", man: "225d877aa7c3485eaea3d4ca1fac2a6d", deep: "817dc801f3054b669e522774e8699d26" };

export const VOICES = {
  feminina: { inworld: "Larissa", fish: FISH.woman },
  livia: { inworld: "Lívia", fish: FISH.woman },
  juliana: { inworld: "Juliana", fish: FISH.woman },
  masculina1: { inworld: "Enzo", fish: FISH.man },
  masculina2: { inworld: "Leandro", fish: FISH.deep },
  davi: { inworld: "Davi", fish: FISH.deep },
} as const;

export type VoiceName = keyof typeof VOICES;
export const VOICE_NAMES = Object.keys(VOICES) as [VoiceName, ...VoiceName[]];
