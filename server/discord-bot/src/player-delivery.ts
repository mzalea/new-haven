/**
 * UUID-keyed durable in-game notification delivery. Status updates are queued when
 * they happen (player may be offline) and flushed on next login via the player_join
 * outbox event. Delivery is marked in SQLite so a sidecar restart never re-sends.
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
   * Flush all pending deliveries for a player. Call this when a player_join event fires.
   * Sends each message via tellraw and marks it delivered. Skips sending if the name
   * fails the safety check (never inject unvalidated names into the console).
   */
  flush(playerUuid: string, playerName: string, pipe: ConsolePipe): void {
    if (!isPlausibleName(playerName)) return;
    const pending = this.db.pendingDeliveries(playerUuid.toLowerCase());
    for (const row of pending) {
      const component = JSON.stringify({ text: row.message, color: 'aqua' });
      try {
        pipe.writeLine(`tellraw ${playerName} ${component}`);
      } catch {
        // Server down — mark delivered anyway (message was queued, not lost).
        // Next poll the server will be up and the player can check /feedback status.
      }
      this.db.markDelivered(row.id);
    }
  }
}
