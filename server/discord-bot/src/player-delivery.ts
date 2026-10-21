/**
 * UUID-keyed durable in-game notification delivery. Status updates are queued when
 * they happen (player may be offline) and flushed from fresh server online snapshots.
 * Successful pipe acceptance is recorded in SQLite; a crash before that record can
 * repeat a message. This transport has no client acknowledgment.
 *
 * Privacy: messages contain only issue number and status text — no other player's
 * data or private session details. Names are validated with isPlausibleName before
 * being passed to tellraw.
 */
import type { BotDb } from './db.js';
import type { ConsolePipe } from './console-pipe.js';
import { isPlausibleName } from './mojang.js';

export class PlayerDelivery {
  constructor(private readonly db: BotDb) {}

  /**
   * Queue a message for delivery to a player. Safe to call whether or not they are online;
   * the message is persisted and will be sent on their next login.
   */
  enqueue(playerUuid: string, playerName: string, message: string, now: number): void {
    this.db.enqueueDelivery(playerUuid.toLowerCase(), playerName, message, now);
  }

  /**
   * Coalesce pending deliveries into one notice, at most once per thirty seconds for a verified online identity.
   * Sends each message via tellraw and marks it delivered. Skips sending if the name
   * fails the safety check (never inject unvalidated names into the console).
   */
  flush(playerUuid: string, playerName: string, pipe: ConsolePipe): void {
    if (!isPlausibleName(playerName)) return;
    const pending = this.db.pendingDeliveries(playerUuid.toLowerCase());
    if (!pending.length) return;
    const now = Date.now();
    const key = `feedback-notice-at:${playerUuid.toLowerCase()}`;
    if (now - Number(this.db.getKv(key) ?? 0) < 30000) return;
    const message = pending.length === 1 ? pending[0]!.message.slice(0,320)
      : `Your feedback has ${pending.length} updates. Use /feedback status to see what changed.`;
    const component = JSON.stringify({text:message,color:'aqua',clickEvent:{action:'run_command',value:'/feedback status'}});
    pipe.writeLine(`tellraw ${playerName} ${component}`);
    this.db.transaction(() => {
      for (const row of pending) this.db.markDelivered(row.id);
      this.db.setKv(key,String(now));
    });
    // Transport acknowledgement never changes feedback_seen/read state.
  }
}
