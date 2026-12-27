// Monthly price per student, in cents. The first enrollments unlock more of the discount.
export function rate(students: number) {
  if (students >= 150) return 500;
  const remaining = (150 - Math.max(1, students)) / 149;
  // Rounding to cents must not unlock the R$ 5 price before the 150th student.
  return Math.max(501, Math.round(500 + 500 * remaining ** 2));
}
