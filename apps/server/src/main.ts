import { join } from 'node:path';
import { serve } from '@hono/node-server';
import { build } from './app.ts';
import { open } from './db.ts';
import { byResend, type Post } from './mail.ts';

const { DATABASE_URL = 'memory', PUBLIC_URL = 'http://localhost:4300', PORT = '4300', ADMINS = '', RESEND_API_KEY, MAIL_FROM = 'Cadro <cadro@mail.kete.digital>', APP_VERSION = 'dev', APP_SCHEME = 'digital.kete.cadro.debug', NODE_ENV } = process.env;
const live = NODE_ENV === 'production';
if (live && (DATABASE_URL === 'memory' || !RESEND_API_KEY || !PUBLIC_URL.startsWith('https://'))) throw new Error('DATABASE_URL, RESEND_API_KEY and an https PUBLIC_URL are needed');

// Without a mail service, on a developer's computer, the letter is read in the terminal.
const aloud: Post = async (mail) => console.log(`mail to ${mail.to}\n${mail.text}`);
process.chdir(join(import.meta.dirname, '..'));
const db = await open(DATABASE_URL);
const app = build({ db, url: PUBLIC_URL.replace(/\/$/, ''), post: RESEND_API_KEY ? byResend(RESEND_API_KEY, MAIL_FROM) : aloud, admins: ADMINS.toLowerCase().split(/[\s,]+/).filter(Boolean), version: APP_VERSION, scheme: APP_SCHEME });
const server = serve({ fetch: app.fetch, port: Number(PORT) }, ({ port }) => console.log(`Cadro listens on ${port}`));
for (const signal of ['SIGTERM', 'SIGINT'] as const) process.on(signal, () => server.close(() => void db.close().then(() => process.exit(0))));
