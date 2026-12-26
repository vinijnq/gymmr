import { expect, test } from "bun:test";
import { Ai } from "../src/ai";
import { readConfig } from "../src/config";
import { Athlete, limitsFor, equipmentOf } from "../src/data";
import { exercise, refusal } from "../src/catalog";
import { adjustWeek, makeMonth } from "../src/planner";

/** Against the AI itself. Only runs with `AGNES_API_KEY` or `OPENROUTER_API_KEY` set, and the second one spends credits. */
const { AGNES_API_KEY, OPENROUTER_API_KEY } = process.env;
const live = test.skipIf(!AGNES_API_KEY && !OPENROUTER_API_KEY);

const athlete = Athlete.parse({
  profile: {
    id: "p1",
    facts: Object.fromEntries(Object.entries({
      goals: ["GainMuscle"], age: 28, sex: "Male", weightKg: 78, heightCm: 178, days: ["Yes", "Yes", "No", "Yes", "Yes", "No", "No"], timesPerWeek: 4, minutes: 60,
      trainingMonths: 24, pausedMonths: 0, injuries: ["Ombro direito, dói no treino"], avoids: [], priorityMuscles: ["Back"],
      lifts: [{ exercise: "Squat", kg: 80, reps: 8 }],
    }).map(([id, value]) => [id, { value }])),
  },
  gym: { id: "g1", saved: true, equipment: { Dumbbells: "Yes", Barbell: "Yes", Bench: "Yes", SquatRack: "Yes", LatPulldown: "Yes", CableCrossover: "Yes", LegPress: "Yes", LegCurl: "No", ExerciseBike: "Yes" } },
  zone: "America/Sao_Paulo",
});

live("a whole month holds up, and a hard week changes the next one", async () => {
  const ai = new Ai(readConfig({ ...process.env, OPENROUTER_API_KEY: OPENROUTER_API_KEY || "none", SESSION_SECRET: "x".repeat(32) }));
  const facts = { athlete, weights: [], numbersOff: false, today: "2027-01-04", months: [], logs: [], muscles: [] };
  const seen: string[] = [];
  const month = await makeMonth(ai, facts, "2027-01-04", (step) => seen.push(step.step), AbortSignal.timeout(900_000));
  console.log(`${month.title}. ${month.why}`);
  for (const week of month.weeks) {
    console.log(`\nSemana ${week.number}: ${week.focus}`);
    for (const workout of week.workouts) {
      console.log(`  ${workout.day} ${workout.title}, ${workout.minutes} min: ${workout.items.map((item) => `${item.id} ${item.sets}x${item.reps} ${item.kg}/${item.lightKg}kg`).join(", ")}`);
    }
  }
  expect(month.weeks).toHaveLength(4);
  expect(seen.filter((step) => step === "week")).toHaveLength(4);
  for (const week of month.weeks.slice(0, 3)) for (const workout of week.workouts) expect(workout.minutes).toBeGreaterThanOrEqual(54);
  const limits = limitsFor(athlete);
  for (const item of month.weeks.flatMap((week) => week.workouts).flatMap((workout) => workout.items)) {
    expect(refusal(exercise(item.id)!, equipmentOf(athlete), limits)).toBeNull();
  }

  const [first] = month.weeks;
  const logs = first!.workouts.map((workout, index) => ({
    id: `l${index}`, workout: workout.id, week: first!.start, day: `2027-01-0${4 + workout.day}`, title: workout.title, minutes: 60, end: "Done" as const, changes: [],
    pains: index ? [] : [{ place: "Joelho" }],
    entries: workout.items.map((item) => ({ id: item.id, planned: { sets: item.sets, reps: item.reps, kg: item.kg }, sets: Array(item.sets).fill({ kg: item.kg, reps: item.reps - 2, feel: "Hard" }) })),
  }));
  const next = await adjustWeek(ai, { ...facts, today: "2027-01-10", months: [month], logs }, month, 1, AbortSignal.timeout(600_000));
  console.log(`\nDomingo: ${next.note}`);
  expect(next.note).toBeTruthy();
  const sore = limitsFor(athlete, ["Joelho"]);
  for (const item of next.workouts.flatMap((workout) => workout.items)) expect(refusal(exercise(item.id)!, equipmentOf(athlete), sore)).toBeNull();
}, 1_600_000);
