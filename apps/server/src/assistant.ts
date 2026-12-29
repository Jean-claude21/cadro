import { z } from 'zod';
import type { Db } from './db.ts';
import type { Bearer } from './door.ts';
import { Change, change, Create, create, publish, Publish, sheets, suggest, type Sheet } from './videos.ts';

const PROTOCOL = '2025-06-18';
const INSTRUCTIONS = `Cadro films short videos section by section on the person's phone. You read and write the words of their videos: plans, scripts, texts on screen, title and description. You never see pictures or sound, and you cannot remove anything.
What you write reaches the phone the next time Cadro is opened there. Read a video before you change it. Write in the language the person uses for their videos. Keep what a request (field "request") imposes word for word: sentences to say, length, things to avoid.`;

const seconds = (sheet: Sheet) => sheet.sections.reduce((sum, section) => sum + section.seconds, 0);
const Id = z.object({ id: z.string().describe('Id of the video') });
const LATER = 'It will be on the phone the next time Cadro is opened there.';

interface Tool { title: string; about: string; input: z.ZodType; writes: boolean; run(db: Db, who: Bearer, input: any): Promise<string> }

const tools: Record<string, Tool> = {
  list_videos: {
    title: 'List the videos', about: 'Lists the videos of the person: id, title, number of sections, how many are filmed, planned length, and whether title and description are written.', input: z.object({}), writes: false,
    run: async (db, who) => JSON.stringify((await sheets(db, who.account)).map((sheet) => ({
      id: sheet.id, title: sheet.title, brand: sheet.brand, sections: sheet.sections.length, filmed: sheet.sections.filter((one) => one.filmed).length, seconds: seconds(sheet), post: sheet.post !== undefined, waitingForPhone: sheet.waiting,
    }))),
  },
  read_video: {
    title: 'Read a video', about: 'Reads the words of one video: sections in order, the request it answers, the corrections asked for, its title and description.', input: Id, writes: false,
    run: async (db, who, { id }) => JSON.stringify((await sheets(db, who.account)).find((sheet) => sheet.id === id) ?? missing()),
  },
  create_video: {
    title: 'Prepare a video', about: 'Prepares a new video, ready to be filmed: a title and sections in order. Give each section its length, a tip on how to film it, and what to say if somebody speaks.', input: Create, writes: true,
    run: async (db, who, input) => { const sheet = await create(db, who.account, who.name, input); return `Video "${sheet.title}" prepared, ${sheet.sections.length} sections, ${seconds(sheet)} seconds, id ${sheet.id}. ${LATER}`; },
  },
  change_video: {
    title: 'Change a video', about: 'Changes the words of a video or adds sections. Only what is given changes. Nothing is removed and no take is touched; the person can undo it.', input: Change, writes: true,
    run: async (db, who, input) => { const sheet = (await change(db, who.account, who.name, input)) ?? missing(); return `"${sheet.title}" changed: ${sheet.sections.length} sections, ${seconds(sheet)} seconds. ${LATER}`; },
  },
  write_post: {
    title: 'Write the title and description', about: 'Writes the title and the description used when the video is published. They replace the previous ones; the person copies them from Cadro.', input: Publish, writes: true,
    run: async (db, who, input) => ((await publish(db, who.account, who.name, input)) ? `Title and description written. ${LATER}` : missing()),
  },
  add_idea: {
    title: 'Keep an idea', about: "Adds an idea to the person's ideas list, to be made into a video later.", input: z.object({ text: z.string().trim().min(1).max(2000) }), writes: true,
    run: async (db, who, { text }) => { await suggest(db, who.account, who.name, text); return `Idea kept. ${LATER}`; },
  },
};

function missing(): never { throw new Error('No video with this id. List the videos to find it.'); }

export const listed = Object.entries(tools).map(([name, tool]) => {
  const { $schema, ...inputSchema } = z.toJSONSchema(tool.input, { io: 'input' });
  return { name, title: tool.title, description: tool.about, inputSchema, annotations: { title: tool.title, readOnlyHint: !tool.writes, destructiveHint: false, openWorldHint: false } };
});

const text = (value: string, isError = false) => ({ content: [{ type: 'text', text: value }], isError });

async function call(db: Db, who: Bearer, name: unknown, input: unknown) {
  const tool = Object.hasOwn(tools, String(name)) ? tools[String(name)] : undefined;
  if (!tool) return text(`No tool named ${String(name).slice(0, 40)}.`, true);
  const read = tool.input.safeParse(input ?? {});
  if (!read.success) return text(`This was not understood: ${z.prettifyError(read.error)}`, true);
  try { return text(await tool.run(db, who, read.data)); } catch (error) {
    if (error instanceof Error && error.constructor === Error && /^No /.test(error.message)) return text(error.message, true);
    throw error;
  }
}

/** One message of the Model Context Protocol; null when it asks for no answer. */
export async function speak(db: Db, who: Bearer, message: any) {
  if (!message || typeof message !== 'object' || message.id === undefined) return null;
  const say = (result: unknown) => ({ jsonrpc: '2.0', id: message.id, result });
  switch (message.method) {
    case 'initialize': return say({ protocolVersion: PROTOCOL, capabilities: { tools: {} }, serverInfo: { name: 'cadro', title: 'Cadro', version: '1' }, instructions: INSTRUCTIONS });
    case 'ping': return say({});
    case 'tools/list': return say({ tools: listed });
    case 'tools/call': return say(await call(db, who, message.params?.name, message.params?.arguments));
    default: return { jsonrpc: '2.0', id: message.id, error: { code: -32601, message: 'unknown method' } };
  }
}
