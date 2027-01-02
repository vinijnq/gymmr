import type { Config } from "./config";
import { type OpenRouter, pause, Trouble } from "./openrouter";
import type { Store, Task } from "./store";

/** The free ones may take turns. The ones that cost go one at a time, so that what each took is known before the next. */
const AT_ONCE = { free: 3, paid: 1 };
/** A text longer than this also comes as a file, since it would fill the conversation. */
const LONG_TEXT = 20_000;
const LOST = "O servidor reiniciou no meio, e não deu pra saber se o modelo respondeu. Cria de novo se ainda precisar.";

/** Takes the tasks out of the queue and sees each one through. */
export class Runner {
  private readonly busy = new Map<string, { stop: AbortController; paid: boolean }>();
  /** How long to wait before asking again, each time OpenRouter says it is too busy. */
  waits = [5_000, 20_000, 60_000];

  constructor(private readonly config: Config, private readonly store: Store, private readonly openrouter: OpenRouter) {}

  get left() {
    return Math.max(0, this.config.DAILY_USD - this.store.spent().usd);
  }

  /** What was running when the server went down. Free ones just run again, and a video goes on from where it was. */
  resume() {
    for (const task of this.store.running()) {
      if (task.job) void this.see(task);
      else if (!task.paid) this.store.move(task.id, "rodando", "na_fila");
      else {
        this.unknown(task);
        this.store.move(task.id, "rodando", "falhou", LOST);
      }
    }
    this.pump();
  }

  pump() {
    for (const paid of [false, true]) {
      while ([...this.busy.values()].filter((one) => one.paid === paid).length < (paid ? AT_ONCE.paid : AT_ONCE.free)) {
        const task = this.store.next(paid);
        if (!task) break;
        if (paid && this.left <= 0) {
          this.store.move(task.id, "na_fila", "falhou", this.closed());
          continue;
        }
        this.store.move(task.id, "na_fila", "rodando");
        void this.see(task);
      }
    }
  }

  /** Why a model that costs money will not run now. */
  closed = () => this.config.DAILY_USD
    ? `O teto de hoje, US$ ${this.config.DAILY_USD}, já foi gasto. Volta às 21h de Brasília, ou com um DAILY_USD maior no servidor.`
    : "Esse modelo é pago, e os pagos estão desligados. Pra ligar, é só pôr um teto em dólar por dia em DAILY_USD no servidor.";

  /** Calls it off. One that costs money and already started is let go on, since it will be charged anyway. */
  cancel(id: string): "cancelada" | "tarde" | null {
    const task = this.store.task(id);
    if (!task) return null;
    if (this.store.move(id, "na_fila", "cancelada")) return "cancelada";
    if (!this.store.move(id, "rodando", "cancelada", task.paid ? "Já tinha começado, então o modelo ainda vai cobrar." : null)) return "tarde";
    if (!task.paid) this.busy.get(id)?.stop.abort(new Trouble("Cancelada."));
    return "cancelada";
  }

  /** As if it had taken all there was for today, which is the only way to be sure not to go over. */
  private unknown(task: Task) {
    this.store.spend(this.left, 0);
    console.warn(`task ${task.id} nobody knows what it cost, so today is closed for paid models`);
  }

  private async see(task: Task) {
    const stop = new AbortController();
    this.busy.set(task.id, { stop, paid: task.paid });
    try {
      const { text, made, cost } = await this.ask(task, stop.signal);
      if (cost === null) this.unknown(task);
      else {
        this.store.setCost(task.id, cost);
        if (cost) this.store.spend(cost, 0);
      }
      if (text && text.length > LONG_TEXT) made.push({ id: await this.store.keep(text, /^[[{]/.test(text) ? "json" : "txt"), seconds: null, bytes: Buffer.byteLength(text) });
      this.store.finish(task.id, text, made);
    } catch (error) {
      const known = error instanceof Trouble;
      // Anything that is not a trouble, like running out of time, may have been answered and lost on the way.
      const cost = known ? error.cost : null;
      if (typeof cost === "number") {
        this.store.setCost(task.id, cost);
        this.store.spend(cost, 0);
      } else if (cost === null && task.paid) this.unknown(task);
      if (!known) console.error(`task ${task.id} ${task.ask.kind} ${(error as Error).name}`);
      this.store.move(task.id, "rodando", "falhou", known ? error.message : (error as Error).name === "TimeoutError" ? "O modelo demorou demais." : "Deu erro no servidor.");
    } finally {
      this.busy.delete(task.id);
      this.pump();
    }
  }

  private async ask(task: Task, signal: AbortSignal) {
    for (let tries = 0; ; tries++) {
      try {
        return await this.openrouter.run(task.ask, { left: task.paid ? this.left : null, job: task.job, signal, onJob: (job) => (task.job = job, this.store.setJob(task.id, job)) });
      } catch (error) {
        const wait = this.waits[tries];
        if (!(error instanceof Trouble) || !error.passing || wait === undefined) throw error;
        // A limit for the whole day does not pass by waiting a minute.
        if ((error.wait ?? 0) > 120_000) throw error;
        // It may be on its way already, and asking again would pay twice. A video that has started is only looked at again.
        if (error.cost === null && task.paid && !task.job) throw error;
        await pause(Math.max(wait, error.wait ?? 0), signal);
      }
    }
  }
}
