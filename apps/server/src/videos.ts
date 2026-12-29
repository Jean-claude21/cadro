import { randomUUID } from 'node:crypto';
import { z } from 'zod';
import type { Db } from './db.ts';

const line = (most: number) => z.string().trim().max(most);

/** The words of a section. Nothing here can hold a picture, a sound or the name of a file. */
export const Words = z.object({
  name: line(60).min(1).describe('Short name of the shot'),
  seconds: z.number().int().min(1).max(60).describe('Planned length in seconds'),
  tip: line(600).describe('Advice for the person filming, never shown on the video'),
  script: line(600).describe('What the person says, shown near the lens while filming'),
  text: line(160).describe('Text shown on the video'),
  place: line(40).describe('Where it is filmed, to group what shares a set'),
  part: z.enum(['START', 'CORE', 'END']).describe('Several STARTs and ENDs make several versions of the video, one per pair'),
});
export const TRANSITIONS = ['CUT', 'FADE', 'FLASH', 'CROSSFADE', 'ZOOM', 'WHIP', 'SLIDE', 'SPIN', 'IRIS', 'SPLIT', 'WIPE', 'BLUR', 'LEAK', 'BURN', 'GLITCH'] as const;
const NewSection = Words.partial().required({ name: true });
const Section = z.object({
  id: line(80).min(1), name: line(200), seconds: z.number().min(0).max(600), tip: line(2000).default(''), script: line(2000).default(''),
  text: line(1000).default(''), place: line(200).default(''), part: Words.shape.part.default('CORE'), filmed: z.boolean().default(false),
  transition: line(20).optional(),
});
const Post = z.object({ title: line(200), description: line(5000) });

/** The sheet of a video: what the phone sends, and all that an assistant can read. */
export const Sheet = z.object({
  id: line(80).min(1), title: line(200), format: z.enum(['VERTICAL', 'HORIZONTAL']).default('VERTICAL'), brand: line(200).optional(), transition: line(20).optional(), series: z.object({ id: line(80).min(1), name: line(80) }).optional(),
  sections: z.array(Section).max(200),
  request: z.object({ text: line(20_000), minSeconds: z.number().int().optional(), maxSeconds: z.number().int().optional(), say: z.array(line(1000)).max(50).default([]), avoid: z.array(line(1000)).max(50).default([]), tags: z.array(line(200)).max(50).default([]) }).optional(),
  corrections: z.array(z.object({ text: line(1000), done: z.boolean() })).max(200).default([]),
  post: Post.optional(),
});
export type Sheet = z.infer<typeof Sheet>;

/** What an assistant may ask. None of these removes anything. */
export const Create = z.object({ title: line(80).min(1), sections: z.array(NewSection).min(1).max(60), horizontal: z.boolean().optional().describe('True for a lying video; vertical otherwise') });
export const Change = z.object({
  id: line(80).min(1).describe('Id of the video'), title: line(80).min(1).optional(),
  sections: z.array(Words.partial().extend({ id: line(80).min(1).describe('Id of the section') })).max(60).optional().describe('Only the fields to change'),
  add: z.array(NewSection.extend({ after: line(80).optional().describe('Id of the section before it; at the end otherwise') })).max(60).optional(),
});
const Names = z.array(line(80).min(1)).min(1).max(30);
export const Series = z.object({
  name: line(80).min(1).describe('Name of the series'), names: Names.describe('One video is made per name, in this order'),
  sections: z.array(NewSection).min(1).max(60).optional().describe('The shots, the same for every video. Write [name] where its name must appear'),
  like: line(80).optional().describe('Id of a video whose shots are taken instead of giving sections'),
  horizontal: Create.shape.horizontal,
}).refine((input) => (input.sections === undefined) !== (input.like === undefined), 'Give either sections or like');
/** Names are checked against what exists, to answer with the list. */
export const Look = z.object({
  ids: z.array(line(80).min(1)).min(1).max(30).describe('Ids of the videos'),
  transition: line(20).optional().describe(`Between all the sections. One of ${TRANSITIONS.join(', ')}`),
  passages: z.array(z.object({ section: line(80).min(1).describe('Id of the section it leads to'), transition: line(20) })).max(60).optional().describe('One passage only; with a single video'),
  format: z.enum(['VERTICAL', 'HORIZONTAL']).optional(), brand: line(200).optional().describe('Name of a brand kept in Cadro'),
});
export const Publish = Post.extend({ id: line(80).min(1).describe('Id of the video') });

export type Asked =
  | { kind: 'create'; sheet: Sheet }
  | { kind: 'change'; title?: string; sections: z.infer<typeof Change>['sections']; add: { after?: string; section: Sheet['sections'][number] }[] }
  | { kind: 'look'; transition?: string; format?: Sheet['format']; brand?: string; sections: { id: string; transition: string }[] }
  | { kind: 'post'; post: z.infer<typeof Post> }
  | { kind: 'idea'; text: string };

const DEFAULTS = { seconds: 5, tip: '', script: '', text: '', place: '', part: 'CORE' as const, filmed: false };
const fresh = (words: z.infer<typeof NewSection>) => ({ ...DEFAULTS, ...words, id: randomUUID() });

/** The sheet once a change is taken. The phone does the same with its own video. */
export function after(sheet: Sheet, asked: Asked): Sheet {
  if (asked.kind === 'post') return { ...sheet, post: asked.post };
  if (asked.kind === 'look') return {
    ...sheet, transition: asked.transition ?? sheet.transition, format: asked.format ?? sheet.format, brand: asked.brand ?? sheet.brand,
    // A transition for the whole video replaces those of its passages, as on the phone.
    sections: sheet.sections.map(({ transition, ...section }) => ({ ...section, transition: asked.sections.find((one) => one.id === section.id)?.transition ?? (asked.transition ? undefined : transition) })),
  };
  if (asked.kind !== 'change') return sheet;
  const sections = sheet.sections.map((section) => {
    const { id, ...words } = asked.sections?.find((one) => one.id === section.id) ?? { id: '' };
    // A filmed section keeps its real length.
    return { ...section, ...words, ...(section.filmed ? { seconds: section.seconds } : {}) };
  });
  for (const { after, section } of asked.add) {
    const at = sections.findIndex((one) => one.id === after);
    sections.splice(at < 0 ? sections.length : at + 1, 0, section);
  }
  return { ...sheet, title: asked.title ?? sheet.title, sections };
}

/** Every video as it will be once the phone has taken what waits for it. */
export async function sheets(db: Db, account: string): Promise<(Sheet & { waiting: boolean })[]> {
  const [kept, waiting] = await db.run(account, async (query) => [
    await query<{ sheet: Sheet }>('select sheet from videos order by updated_at desc, id'),
    await query<{ video_id: string | null; change: Asked }>('select video_id, change from changes order by id'),
  ] as const);
  const made = waiting.flatMap(({ change }) => (change.kind === 'create' ? [change.sheet] : []));
  return [...made.reverse(), ...kept.map((row) => row.sheet).filter((sheet) => !made.some((one) => one.id === sheet.id))].map((sheet) => {
    const own = waiting.filter((row) => row.video_id === sheet.id);
    return { ...own.reduce((now, row) => after(now, row.change), sheet), waiting: own.length > 0 };
  });
}

const keep = (db: Db, account: string, author: string, video: string | null, asked: Asked) =>
  db.run(account, (query) => query('insert into changes (account_id, video_id, author, change) values ($1, $2, $3, $4)', [account, video, author, JSON.stringify(asked)]));

export async function create(db: Db, account: string, author: string, input: z.infer<typeof Create>): Promise<Sheet> {
  const sheet = Sheet.parse({ id: randomUUID(), title: input.title, format: input.horizontal ? 'HORIZONTAL' : 'VERTICAL', sections: input.sections.map(fresh) });
  await keep(db, account, author, sheet.id, { kind: 'create', sheet });
  return sheet;
}

export async function change(db: Db, account: string, author: string, input: z.infer<typeof Change>): Promise<Sheet | null> {
  const sheet = (await sheets(db, account)).find((one) => one.id === input.id);
  if (!sheet) return null;
  const known = new Set(sheet.sections.map((section) => section.id));
  const lost = [...(input.sections ?? []).map((one) => one.id), ...(input.add ?? []).flatMap((one) => one.after ?? [])].find((id) => !known.has(id));
  if (lost) throw new Error(`No section ${lost} in this video. Read the video again.`);
  const asked: Asked = { kind: 'change', title: input.title, sections: input.sections ?? [], add: (input.add ?? []).map(({ after, ...words }) => ({ after, section: fresh(words) })) };
  await keep(db, account, author, input.id, asked);
  return after(sheet, asked);
}

/** One video per name, the same shots in each. */
export async function series(db: Db, account: string, author: string, input: z.infer<typeof Series>): Promise<Sheet[] | null> {
  const model = input.like ? (await sheets(db, account)).find((one) => one.id === input.like) : undefined;
  if (input.like && !model) return null;
  const shots = model ? model.sections.map((one) => ({ ...one, seconds: Math.min(60, Math.max(1, Math.round(one.seconds))) })) : input.sections!;
  const names = input.names.filter((name, i) => input.names.findIndex((one) => one.toLowerCase() === name.toLowerCase()) === i);
  const group = { id: randomUUID(), name: input.name };
  const all = names.map((name) => {
    const filled = (text?: string) => text?.replace(/\[\s*(?:nom|name)\s*\]/gi, () => name);
    return Sheet.parse({
      id: randomUUID(), title: name, series: group, format: model ? model.format : input.horizontal ? 'HORIZONTAL' : 'VERTICAL',
      sections: shots.map((one) => fresh({ name: filled(one.name)!.slice(0, 60), seconds: one.seconds ?? DEFAULTS.seconds, tip: filled(one.tip) ?? '', script: filled(one.script) ?? '', text: filled(one.text) ?? '', place: one.place ?? '', part: one.part ?? DEFAULTS.part })),
    });
  });
  await db.run(account, async (query) => {
    for (const sheet of all) await query('insert into changes (account_id, video_id, author, change) values ($1, $2, $3, $4)', [account, sheet.id, author, JSON.stringify({ kind: 'create', sheet })]);
  });
  return all;
}

/** Null while no phone has said its brands: that one would not understand a look. */
export const brands = async (db: Db, account: string): Promise<string[] | null> =>
  (await db.run(account, (query) => query<{ names: string[] }>('select names from brands')))[0]?.names ?? null;

export async function dress(db: Db, account: string, author: string, input: z.infer<typeof Look>): Promise<Sheet[] | null> {
  const known = await brands(db, account);
  if (!known) throw new Error('No phone with this setting yet: Cadro must be updated there, then opened once.');
  const kind = (name: string) => TRANSITIONS.find((one) => one === name.toUpperCase()) ?? never(`No transition "${name}". There are: ${TRANSITIONS.join(', ')}.`);
  const brand = input.brand && (known.find((one) => one.toLowerCase() === input.brand!.toLowerCase()) ?? never(`No brand "${input.brand}". ${known.length ? `There are: ${known.join(', ')}.` : 'None is kept in Cadro yet; the person creates it there.'}`));
  const all = await sheets(db, account);
  const chosen = [...new Set(input.ids)].map((id) => all.find((one) => one.id === id));
  if (chosen.some((one) => !one)) return null;
  if (input.passages?.length && chosen.length > 1) never('No single passage can be set on several videos at once. Give one id.');
  const sections = (input.passages ?? []).map(({ section, transition }) => ({ id: section, transition: kind(transition) }));
  const lost = sections.find(({ id }) => !chosen[0]!.sections.some((one) => one.id === id));
  if (lost) never(`No section ${lost.id} in this video. Read the video again.`);
  const asked: Asked = { kind: 'look', transition: input.transition && kind(input.transition), format: input.format, brand, sections };
  await db.run(account, async (query) => {
    for (const sheet of chosen) await query('insert into changes (account_id, video_id, author, change) values ($1, $2, $3, $4)', [account, sheet!.id, author, JSON.stringify(asked)]);
  });
  return chosen.map((sheet) => after(sheet!, asked));
}
function never(why: string): never { throw new Error(why); }

export async function publish(db: Db, account: string, author: string, { id, ...post }: z.infer<typeof Publish>): Promise<boolean> {
  if (!(await sheets(db, account)).some((one) => one.id === id)) return false;
  await keep(db, account, author, id, { kind: 'post', post });
  return true;
}

export const suggest = (db: Db, account: string, author: string, text: string) => keep(db, account, author, null, { kind: 'idea', text });

/** Forgets a video here: one of a phone that is no longer used, for example. The phone keeps its own. */
export const forget = (db: Db, account: string, id: string) => db.run(account, async (query) => {
  await query('delete from videos where id = $1', [id]);
  await query(`delete from changes where video_id = $1`, [id]);
});

/** What the phone says when it is opened or left: its sheets that changed, what is gone, and what it took. */
export const Exchange = z.object({
  videos: z.array(Sheet).max(200).default([]), gone: z.array(line(80)).max(1000).default([]), taken: z.array(z.number().int()).max(1000).default([]),
  brands: z.array(line(200)).max(200).optional(),
});

export const trade = (db: Db, account: string, input: z.infer<typeof Exchange>) => db.run(account, async (query) => {
  if (input.taken.length) await query('delete from changes where id = any($1::bigint[])', [input.taken]);
  if (input.brands) await query('insert into brands (account_id, names) values ($1, $2) on conflict (account_id) do update set names = excluded.names where brands.names <> excluded.names', [account, input.brands]);
  if (input.gone.length) {
    await query('delete from videos where id = any($1::text[])', [input.gone]);
    await query('delete from changes where video_id = any($1::text[])', [input.gone]);
  }
  for (const sheet of input.videos)
    await query(`insert into videos (account_id, id, sheet) values ($1, $2, $3) on conflict (account_id, id) do update set sheet = excluded.sheet, updated_at = now()`, [account, sheet.id, JSON.stringify(sheet)]);
  const rows = await query('select id, video_id, author, change from changes order by id limit 200');
  return { changes: rows.map((row) => ({ id: Number(row.id), video: row.video_id as string | null, author: row.author as string, ...(row.change as Asked) })) };
});
