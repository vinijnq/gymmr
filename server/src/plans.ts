/**
 * What somebody can choose when signing up. Each has an id that is never reused, since it is what stays with the
 * account. Choosing one charges nothing yet: there is no payment in the site or in the app.
 */
export const plans = [{ id: "individual", name: "Individual", cents: 1990 }] as const;

export type Plan = (typeof plans)[number];
export const planOf = (id: string | null) => plans.find((plan) => plan.id === id);
