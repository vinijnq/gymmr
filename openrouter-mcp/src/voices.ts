/** Brazilian voices out of Fish Audio's public library, the same ones gymmr's coach has in server/src/voices.ts. */
export const VOICES = {
  feminina: { fish: "85c8638781a241f4bb3a866721e8507f", about: "Mulher, português do Brasil" },
  masculina: { fish: "225d877aa7c3485eaea3d4ca1fac2a6d", about: "Homem, português do Brasil" },
  grave: { fish: "817dc801f3054b669e522774e8699d26", about: "Homem de voz grave, português do Brasil" },
} as const;

export type VoiceName = keyof typeof VOICES;
export const VOICE_NAMES = Object.keys(VOICES) as [VoiceName, ...VoiceName[]];
