import { Refused } from './accounts.ts';

/** Counts tries in memory: enough for one program, and the base is left asleep. */
export class Limits {
  private readonly seen = new Map<string, number[]>();
  check(key: string, most: number, minutes: number, now = Date.now()) {
    const from = now - minutes * 60_000;
    const recent = (this.seen.get(key) ?? []).filter((at) => at > from);
    if (recent.length >= most) throw new Refused('often');
    recent.push(now);
    this.seen.set(key, recent);
    if (this.seen.size > 20_000) this.seen.clear();
  }
}
