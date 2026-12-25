/** Counts what each person used today. It lives in memory, so a restart starts the day over. */
export class Quota {
  private day = "";
  private used = new Map<string, number>();

  constructor(private readonly limit: number, private readonly today = () => new Date().toISOString().slice(0, 10)) {}

  /** Takes [amount] if there is any left. The last one through may go over, never the one after it. */
  take(person: string, amount: number): boolean {
    const day = this.today();
    if (day !== this.day) {
      this.day = day;
      this.used.clear();
    }
    const used = this.used.get(person) ?? 0;
    if (used >= this.limit) return false;
    this.used.set(person, used + amount);
    return true;
  }
}
