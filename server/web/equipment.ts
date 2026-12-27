import exercises from "../catalog/exercises.json";

/** What a gym may have, in the catalog's names. The model names the pictures of each one. */
export const equipment = [
  { id: "Dumbbells", model: "dumbbells", name: "Halteres", group: "Peso livre" },
  { id: "Barbell", model: "barbell", name: "Barra com anilhas", group: "Peso livre" },
  { id: "Bench", model: "bench", name: "Banco regulável", group: "Peso livre" },
  { id: "SquatRack", model: "rack", name: "Rack de agachamento", group: "Peso livre" },
  { id: "PullUpBar", model: "pull_up_bar", name: "Barra fixa", group: "Peso livre" },
  { id: "CableCrossover", model: "crossover", name: "Crossover", group: "Máquinas" },
  { id: "LatPulldown", model: "lat_pulldown", name: "Puxada alta", group: "Máquinas" },
  { id: "LegPress", model: "leg_press", name: "Leg press", group: "Máquinas" },
  { id: "LegExtension", model: "leg_extension", name: "Cadeira extensora", group: "Máquinas" },
  { id: "LegCurl", model: "leg_curl", name: "Mesa flexora", group: "Máquinas" },
  { id: "Treadmill", model: "treadmill", name: "Esteira", group: "Cardio" },
  { id: "ExerciseBike", model: "exercise_bike", name: "Bicicleta", group: "Cardio" },
  { id: "Elliptical", model: "elliptical", name: "Elíptico", group: "Cardio" },
  { id: "Rower", model: "rower", name: "Remo", group: "Cardio" },
] as const;
export const groups = ["Peso livre", "Máquinas", "Cardio"] as const;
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

/** How many more exercises a room would have with one more thing in it. */
export const gain = (room: readonly EquipmentId[], id: EquipmentId) => possible([...room, id]).length - possible(room).length;

/** What a room can train, what it cannot, and the one thing that would add the most to it. */
export function survey(room: readonly EquipmentId[]) {
  const found = possible(room);
  const missing = Object.keys(muscles).filter((muscle) => !found.some((one) => one.main.includes(muscle)));
  const next = equipment
    .filter(({ id }) => !room.includes(id))
    .map((item) => ({ item, more: gain(room, item.id) }))
    .sort((a, b) => b.more - a.more)[0];
  return { found, missing: missing.map((muscle) => muscles[muscle]!), next };
}
