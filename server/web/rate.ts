// Unit prices in cents. Round once per student so the bill matches the advertised unit price.
export function rate(students: number) {
  return Math.round(1000 - (500 * (Math.min(150, students) - 1)) / 149);
}
