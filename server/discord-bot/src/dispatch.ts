/**
 * The event channel's dispatcher. newhaven-core writes one JSON line per in-game command to
 * events.jsonl (shared via the ./data mount); each line is an envelope
 * {id, ts, type, uuid, name, payload}. This turns the raw line the tailer hands us into a parsed event
 * and routes it to the handler registered for its `type`. New behavior = a new handler here, no
 * Minecraft restart.
 *
 * Failure policy is the tailer's retry contract (see outbox-tail.ts):
 *  - unparseable / unknown type → log + return (consume; it never fixes itself — don't wedge the queue)
 *  - handler throws             → propagate (tailer keeps the line and retries — at-least-once)
 */

export interface PackEvent {
  id: string;
  ts: number;
  type: string;
  uuid: string;
  name: string;
  payload: Record<string, unknown>;
}

export type EventHandler = (ev: PackEvent) => Promise<void>;
export type HandlerRegistry = Record<string, EventHandler>;

/** Parse one outbox line into an event envelope. Returns null (skip) for anything malformed. */
export function parseEnvelope(line: string): PackEvent | null {
  let raw: unknown;
  try {
    raw = JSON.parse(line);
  } catch {
    return null;
  }
  if (typeof raw !== 'object' || raw === null) return null;
  const r = raw as Record<string, unknown>;
  if (typeof r.type !== 'string' || !r.type) return null;
  if (typeof r.uuid !== 'string' || typeof r.name !== 'string') return null;
  const payload =
    typeof r.payload === 'object' && r.payload !== null ? (r.payload as Record<string, unknown>) : {};
  return {
    id: typeof r.id === 'string' ? r.id : '',
    ts: typeof r.ts === 'number' ? r.ts : 0,
    type: r.type,
    uuid: r.uuid,
    name: r.name,
    payload,
  };
}

/** Build the `onLine` the tailer calls: parse the envelope, then route it by type. */
export function makeDispatcher(
  registry: HandlerRegistry,
  log: (msg: string) => void,
): (line: string) => Promise<void> {
  return async (line: string): Promise<void> => {
    const ev = parseEnvelope(line);
    if (!ev) {
      log('events: skipped an unparseable outbox line');
      return;
    }
    const handler = registry[ev.type];
    if (!handler) {
      log(`events: no handler for type "${ev.type}" (skipped)`);
      return;
    }
    await handler(ev); // a throw propagates so the tailer keeps + retries this line
  };
}
