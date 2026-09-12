import { readFile } from 'node:fs/promises';
import { dirname, join } from 'node:path';
import type { BotDb } from './db.js';
import type { ConsolePipe } from './console-pipe.js';
import { FeedbackStore } from './feedback-store.js';
import { PlayerDelivery } from './player-delivery.js';
import { isPlausibleName } from './mojang.js';

/** Fresh server-authored online snapshot, not historical login events or saved names. */
export async function flushOnline(db: BotDb, pipe: ConsolePipe, snapshotPath: string, now = Date.now()): Promise<void> {
  let raw: string;
  try {
    raw = await readFile(snapshotPath, 'utf8');
  } catch (err) {
    if ((err as NodeJS.ErrnoException).code === 'ENOENT') return;
    throw err;
  }
  if (raw.length > 65536) throw new Error('Online snapshot too large');
  const snapshot = JSON.parse(raw);
  if (snapshot.v !== 1 || !Number.isFinite(snapshot.ts) || now - snapshot.ts > 15000 || snapshot.ts > now + 1000
      || !Array.isArray(snapshot.players) || snapshot.players.length > 200) return;
  const delivery = new PlayerDelivery(db);
  for (const p of snapshot.players) {
    if (typeof p.uuid !== 'string' || !/^[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(p.uuid)
        || typeof p.name !== 'string' || !isPlausibleName(p.name)) throw new Error('Invalid online identity');
    delivery.flush(p.uuid, p.name, pipe);
  }
}

export function startFeedbackMaintenance(db: BotDb, store: FeedbackStore, pipe: ConsolePipe, statusPath: string): () => void {
  let stopped = false;
  let timer: ReturnType<typeof setTimeout>;
  async function poll(): Promise<void> {
    try {
      await store.writeProjection(statusPath);
      await flushOnline(db, pipe, join(dirname(statusPath), 'feedback-online.json'));
    } catch (err) {
      console.error(`feedback maintenance retained pending work: ${(err as Error).message}`);
    }
    if (!stopped) timer = setTimeout(() => void poll(), 5000);
  }
  void poll();
  return () => {
    stopped = true;
    clearTimeout(timer);
  };
}
