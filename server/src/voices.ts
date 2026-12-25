/** The voices to pick from, by the name the app knows them by. The ids are from Fish Audio's public library. */
export const VOICES = {
  feminina: "85c8638781a241f4bb3a866721e8507f",
  masculina1: "225d877aa7c3485eaea3d4ca1fac2a6d",
  masculina2: "817dc801f3054b669e522774e8699d26",
} as const;

export type VoiceName = keyof typeof VOICES;
export const VOICE_NAMES = Object.keys(VOICES) as [VoiceName, ...VoiceName[]];
