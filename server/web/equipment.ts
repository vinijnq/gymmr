import exercises from "../catalog/exercises.json";

/** What a gym may have, in the catalog's names. Places are in meters on the floor of the room. */
export const equipment = [
  { id: "Dumbbells", model: "dumbbells", name: "Halteres", x: -0.3, z: -3.35, turn: 0, w: 2.5, d: 1 },
  { id: "Bench", model: "bench", name: "Banco regulável", x: -4.4, z: -0.2, turn: 0.5, w: 1.3, d: 1.7 },
  { id: "Barbell", model: "barbell", name: "Barra com pesos", x: -2, z: 0.05, turn: 0, w: 2.5, d: 1 },
  { id: "SquatRack", model: "rack", name: "Rack de agachamento", x: -4.5, z: -3, turn: 0, w: 2.5, d: 1.8 },
  { id: "PullUpBar", model: "pull_up_bar", name: "Barra fixa", x: -2.35, z: -3.3, turn: 0, w: 1.5, d: 1.1 },
  { id: "CableCrossover", model: "crossover", name: "Crossover", x: 4, z: -3.4, turn: 0, w: 4, d: 0.9 },
  { id: "LatPulldown", model: "lat_pulldown", name: "Puxada alta", x: 5.2, z: 1.9, turn: -0.9, w: 1.5, d: 1.7 },
  { id: "LegPress", model: "leg_press", name: "Leg press", x: 0.55, z: -0.4, turn: 0.35, w: 1.7, d: 2.4 },
  { id: "LegExtension", model: "leg_extension", name: "Cadeira extensora", x: 2.75, z: -0.6, turn: -0.2, w: 1.5, d: 1.5 },
  { id: "LegCurl", model: "leg_curl", name: "Mesa flexora", x: 4.9, z: -0.7, turn: -0.35, w: 1.3, d: 2 },
  { id: "Treadmill", model: "treadmill", name: "Esteira", x: -4.8, z: 2.9, turn: 0.55, w: 1.2, d: 2 },
  { id: "ExerciseBike", model: "exercise_bike", name: "Bicicleta", x: -2.7, z: 2.9, turn: 0.55, w: 1, d: 1.4 },
  { id: "Elliptical", model: "elliptical", name: "Elíptico", x: -0.6, z: 2.9, turn: 0.55, w: 1.1, d: 1.7 },
  { id: "Rower", model: "rower", name: "Remo", x: 2.3, z: 2.7, turn: 0.95, w: 1.1, d: 2.5 },
] as const;
export type Equipment = (typeof equipment)[number];
export type EquipmentId = Equipment["id"];

export const muscles: Record<string, string> = {
  Chest: "peito", Back: "costas", Shoulders: "ombro", Biceps: "bíceps", Triceps: "tríceps", Forearms: "antebraço", Traps: "trapézio",
  Abs: "abdômen", Obliques: "oblíquos", LowerBack: "lombar", Glutes: "glúteo", Quads: "quadríceps", Hamstrings: "posterior",
  Adductors: "adutores", Calves: "panturrilha",
};

export const total = exercises.length;
/** Every exercise that needs nothing a room does not have. */
export const possible = (room: readonly string[]) => exercises.filter((one) => one.needs.every((need) => room.includes(need)));

/** What a room can train, what it cannot, and the one thing that would add the most to it. */
export function survey(room: readonly EquipmentId[]) {
  const found = possible(room);
  const missing = Object.keys(muscles).filter((muscle) => !found.some((one) => one.main.includes(muscle)));
  const next = equipment
    .filter(({ id }) => !room.includes(id))
    .map((item) => ({ item, more: possible([...room, item.id]).length - found.length }))
    .sort((a, b) => b.more - a.more)[0];
  return { found, missing: missing.map((muscle) => muscles[muscle]!), next };
}
