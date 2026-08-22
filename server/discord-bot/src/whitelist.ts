/**
 * Read-only view of the Minecraft server's whitelist.json. The bot never writes
 * this file — the server owns it. We read it to (a) confirm a console write
 * actually landed, and (b) reconcile the bot's link table against ground truth.
 */
import { readFile } from 'node:fs/promises';

export interface WhitelistEntry {
  uuid: string;
  name: string;
}

/** Parse whitelist.json content. Returns [] for an empty/missing/blank file. */
export function parseWhitelist(content: string): WhitelistEntry[] {
  const trimmed = content.trim();
  if (trimmed === '') return [];
  const data = JSON.parse(trimmed) as unknown;
  if (!Array.isArray(data)) {
    throw new Error('whitelist.json is not a JSON array');
  }
  return data.map((raw) => {
    const e = raw as { uuid?: unknown; name?: unknown };
    if (typeof e.uuid !== 'string' || typeof e.name !== 'string') {
      throw new Error('whitelist.json entry missing uuid/name');
    }
    return { uuid: e.uuid.toLowerCase(), name: e.name };
  });
}

export async function readWhitelist(path: string): Promise<WhitelistEntry[]> {
  let content: string;
  try {
    content = await readFile(path, 'utf8');
  } catch (err) {
    if ((err as NodeJS.ErrnoException).code === 'ENOENT') return [];
    throw err;
  }
  return parseWhitelist(content);
}

export function hasUuid(entries: WhitelistEntry[], dashedUuid: string): boolean {
  const target = dashedUuid.toLowerCase();
  return entries.some((e) => e.uuid === target);
}

const sleep = (ms: number): Promise<void> => new Promise((r) => setTimeout(r, ms));

/**
 * Poll whitelist.json until `dashedUuid`'s presence matches `shouldExist`, or
 * the timeout elapses. Returns true if the desired state was observed.
 * Injectable clock/reader keep this unit-testable without real files or timers.
 */
export async function confirmPresence(
  opts: {
    path: string;
    dashedUuid: string;
    shouldExist: boolean;
    timeoutMs: number;
    intervalMs?: number;
  },
  deps: {
    read?: (path: string) => Promise<WhitelistEntry[]>;
    now?: () => number;
    wait?: (ms: number) => Promise<void>;
  } = {},
): Promise<boolean> {
  const read = deps.read ?? readWhitelist;
  const now = deps.now ?? Date.now;
  const wait = deps.wait ?? sleep;
  const interval = opts.intervalMs ?? 500;
  const deadline = now() + opts.timeoutMs;

  for (;;) {
    const present = hasUuid(await read(opts.path), opts.dashedUuid);
    if (present === opts.shouldExist) return true;
    if (now() >= deadline) return false;
    await wait(interval);
  }
}
