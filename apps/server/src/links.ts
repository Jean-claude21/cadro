import { z } from 'zod';
import type { Db } from './db.ts';
import { secret } from './secrets.ts';

const Pace = z.object({ ms: z.number().int().min(200).max(1500).optional(), strength: z.number().int().min(0).max(200).optional(), direction: z.enum(['LEFT', 'RIGHT', 'UP', 'DOWN']).optional() });
const Kind = z.string().regex(/^[A-Z_]{2,20}$/).optional();
const said = (most: number) => z.object({ fr: z.string().max(most).default(''), en: z.string().max(most).default('') });
const Step = z.object({
  name: said(60), seconds: z.number().int().min(1).max(60), shortSeconds: z.number().int().min(1).max(60).nullish(), tip: said(600).optional(),
  text: said(160).optional(), script: said(600).optional(), place: said(40).optional(), part: z.enum(['START', 'CORE', 'END']).optional(), filmLast: z.boolean().optional(), pictureFits: z.boolean().optional(), textPosition: z.enum(['TOP', 'BOTTOM']).optional(), arrival: z.object({ kind: Kind, pace: Pace.optional() }).nullish(),
});
/** What another phone can use of a look: never a brand, a logo or a music, which stay on the phone that has them. */
const Dressing = z.object({ transition: Kind, captionMotion: Kind, pace: Pace.optional(), format: z.enum(['VERTICAL', 'HORIZONTAL']).optional(), tint: z.number().int().nullish() });
/** The file of a template, as one phone writes it and another reads it. */
export const TemplateFile = z.object({ cadro: z.literal(1), template: z.object({ id: z.string().max(80), name: said(80), steps: z.array(Step).min(1).max(60), textStyle: z.enum(['BAND', 'CLEAN', 'LABEL', 'LARGE']).optional(), look: Dressing.nullish() }) });
export type TemplateFile = z.infer<typeof TemplateFile>;
const MOST = 100;

export async function share(db: Db, account: string, file: TemplateFile): Promise<string | null> {
  const id = secret(9);
  return db.run(account, async (query) => {
    const [count] = await query('select count(*)::int as n from links');
    if (count!.n >= MOST) return null;
    await query('insert into links (id, account_id, template) values ($1, $2, $3)', [id, account, JSON.stringify(file)]);
    return id;
  });
}

/** Whoever has the link reads the template, not who made it. */
export async function shared(db: Db, id: string, count = false): Promise<TemplateFile | null> {
  if (!/^[\w-]{6,30}$/.test(id)) return null;
  const [row] = await db.run(null, (query) => query(`select l.template from links l join accounts a on a.id = l.account_id where l.id = $1 and a.suspended_at is null`, [id]));
  if (row && count) await db.run(null, (query) => query('update links set opened = opened + 1 where id = $1', [id]));
  return (row?.template as TemplateFile) ?? null;
}

export const mine = (db: Db, account: string) => db.run(account, (query) => query<{ id: string; template: TemplateFile; opened: number; created_at: Date }>('select id, template, opened, created_at from links order by created_at desc'));
export const withdraw = (db: Db, account: string, id: string) => db.run(account, (query) => query('delete from links where id = $1', [id]));
