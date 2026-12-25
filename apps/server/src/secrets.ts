import { createHash, randomBytes, scrypt, timingSafeEqual } from 'node:crypto';
import { promisify } from 'node:util';

const derive = promisify(scrypt) as (password: string, salt: Buffer, length: number) => Promise<Buffer>;

/** Only the fingerprint of a secret is ever kept. */
export const fingerprint = (secret: string) => createHash('sha256').update(secret).digest('hex');
export const secret = (bytes = 32) => randomBytes(bytes).toString('base64url');
export const challengeOf = (verifier: string) => createHash('sha256').update(verifier).digest('base64url');

export async function hashPassword(password: string) {
  const salt = randomBytes(16);
  return `${salt.toString('hex')}:${(await derive(password.normalize('NFKC'), salt, 64)).toString('hex')}`;
}

/** Takes the same time whether the account exists or not. */
export async function samePassword(password: string, kept: string | undefined) {
  const [salt, hash] = (kept ?? `${'0'.repeat(32)}:${'0'.repeat(128)}`).split(':') as [string, string];
  const given = await derive(password.normalize('NFKC'), Buffer.from(salt, 'hex'), 64);
  return timingSafeEqual(given, Buffer.from(hash, 'hex')) && kept !== undefined;
}
