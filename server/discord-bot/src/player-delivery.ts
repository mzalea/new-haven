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
   * Flush at most five pending deliveries for a verified online identity.
   * Sends each message via tellraw and marks it delivered. Skips sending if the name
   * fails the safety check (never inject unvalidated names into the console).
   */
  flush(playerUuid: string, playerName: string, pipe: ConsolePipe): void {
    if (!isPlausibleName(playerName)) return;
    const pending = this.db.pendingDeliveries(playerUuid.toLowerCase());
    for (const row of pending.slice(0, 5)) {
      const component = JSON.stringify({ text: row.message.slice(0, 320), color: 'aqua' });
      // A failed pipe write leaves this and subsequent rows pending. The caller logs
      // and retries on the next online poll. Pipe acceptance is not a client receipt.
      pipe.writeLine(`tellraw ${playerName} ${component}`);
      this.db.markDelivered(row.id);
    }
  }
}
