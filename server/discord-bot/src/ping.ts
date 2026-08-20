/**
 * The ping handler: answers a "ping" event (from newhaven-core's /ping command) by calling a basic
 * public API and sending the result back to the player in-game. It's the worked example of the event
 * channel's "call an API from a slash command" path — deliberately trivial. Registered under type
 * "ping" in the dispatcher (dispatch.ts).
 *
 * Failure policy mirrors the tailer's retry contract:
 *  - rate-limited    → tell the player + return (consume)
 *  - API, retryable  → throw (tailer keeps the line and retries when the API is back)
 *  - API, permanent  → log + tell the player + return (consume; don't wedge the queue)
 */
import type { ConsolePipe } from './console-pipe.js';
import type { PackEvent } from './dispatch.js';
import { isPlausibleName } from './mojang.js';
import type { SlidingWindow } from './rate-limit.js';

export class PingError extends Error {
  constructor(
    message: string,
    readonly retryable: boolean,
  ) {
    super(message);
    this.name = 'PingError';
  }
}

/** Fetch a short line from a basic public API — GitHub's unauthenticated "zen" endpoint. */
export async function fetchZen(fetchImpl: typeof fetch = fetch): Promise<string> {
  let res: Response;
  try {
    res = await fetchImpl('https://api.github.com/zen', {
      headers: { 'User-Agent': 'new-haven-discord-bot' },
    });
  } catch (err) {
    // Transport-level failure (DNS, connection reset) — always worth a retry.
    throw new PingError(`ping API request failed: ${(err as Error).message}`, true);
  }
  if (!res.ok) {
    const retryable = res.status >= 500 || res.status === 429;
    throw new PingError(`ping API returned HTTP ${res.status}`, retryable);
  }
  return (await res.text()).trim();
}

/** Best-effort in-game notice; skipped silently if the name is unsafe or the server is down. */
function notify(pipe: ConsolePipe, name: string, message: string, color: string): void {
  if (!isPlausibleName(name)) return; // never write an unvalidated name into a console command
  const component = JSON.stringify({ text: message, color });
  try {
    pipe.writeLine(`tellraw ${name} ${component}`);
  } catch {
    // ServerDownError etc. — the ack is a courtesy.
  }
}

export interface PingDeps {
  pipe: ConsolePipe;
  log: (msg: string) => void;
  limiter: SlidingWindow;
  fetchImpl?: typeof fetch;
}

export function makePingHandler(deps: PingDeps): (ev: PackEvent) => Promise<void> {
  return async (ev: PackEvent): Promise<void> => {
    if (!deps.limiter.tryAcquire(ev.uuid)) {
      deps.log(`ping: rate-limited ${ev.name}`);
      notify(deps.pipe, ev.name, "You're pinging a lot — give it a moment.", 'yellow');
      return;
    }

    try {
      const zen = await fetchZen(deps.fetchImpl);
      deps.log(`ping: answered ${ev.name} — "${zen}"`);
      notify(deps.pipe, ev.name, `New Haven says: ${zen}`, 'aqua');
    } catch (err) {
      const retryable = err instanceof PingError ? err.retryable : true;
      if (retryable) {
        console.warn(`ping: API unreachable, will retry ${ev.name}: ${(err as Error).message}`);
        throw err;
      }
      deps.log(`ping: PERMANENT API failure for ${ev.name}: ${(err as Error).message}`);
      notify(deps.pipe, ev.name, "Couldn't reach the crew right now — try again later.", 'red');
    }
  };
}
