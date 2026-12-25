import type { Locale } from './accounts.ts';
import { WORDS } from './words.ts';

export interface Mail { to: string; subject: string; text: string; html: string }
export type Post = (mail: Mail) => Promise<void>;

export const byResend = (key: string, from: string): Post => async (mail) => {
  const answer = await fetch('https://api.resend.com/emails', {
    method: 'POST', headers: { authorization: `Bearer ${key}`, 'content-type': 'application/json' },
    body: JSON.stringify({ from, to: [mail.to], subject: mail.subject, text: mail.text, html: mail.html }), signal: AbortSignal.timeout(15_000),
  });
  if (!answer.ok) throw new Error(`mail refused: ${answer.status}`);
};

export function write(kind: 'reset' | 'prove', locale: Locale, to: string, link: string): Mail {
  const t = WORDS[locale].mail;
  const [subject, body, button] = kind === 'reset' ? [t.resetS, t.reset, t.resetB] : [t.proveS, t.prove, t.proveB];
  // The link is ours and the texts too: nothing here was written by somebody else.
  return {
    to, subject, text: `${body}\n\n${link}\n\n${t.ignore}\n\nCadro · contact@kete.digital`,
    html: `<div style="font-family:Arial,sans-serif;font-size:16px;line-height:1.5;color:#1a1a1c;max-width:480px"><p>${body}</p><p><a href="${link}" style="display:inline-block;background:#1a1a1c;color:#fff;padding:14px 20px;border-radius:6px;text-decoration:none">${button}</a></p><p style="color:#5f5f64;font-size:14px">${t.ignore}</p><p style="color:#5f5f64;font-size:14px">Cadro · contact@kete.digital</p></div>`,
  };
}
