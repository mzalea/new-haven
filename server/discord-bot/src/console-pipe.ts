/**
 * Writes server commands into itzg's console-in FIFO (CREATE_CONSOLE_IN_PIPE).
 * This is the bot's ONLY power over the Minecraft server — no RCON, no exec.
 *
 * A FIFO opened for write with no reader attached fails ENXIO in non-blocking
 * mode; we surface that as ServerDownError so callers can retry rather than hang
 * the event loop on a blocking open() (the default behaviour without O_NONBLOCK).
 */
import { closeSync, constants, openSync, writeSync } from 'node:fs';

export class ServerDownError extends Error {
  constructor(pipePath: string) {
    super(`Console pipe ${pipePath} has no reader — server is down or restarting`);
    this.name = 'ServerDownError';
  }
}

/** Escape a Minecraft player name to a single safe console token. */
function assertSafeName(name: string): void {
  // whitelist targets are Mojang names: [A-Za-z0-9_]{3,16}. Reject anything else
  // so nothing we write to the console can be a second command or arg.
  if (!/^[A-Za-z0-9_]{3,16}$/.test(name)) {
    throw new Error(`Refusing to write unsafe name to console: ${JSON.stringify(name)}`);
  }
}

export interface ConsolePipe {
  whitelistAdd(name: string): void;
  whitelistRemove(name: string): void;
  writeLine(line: string): void;
}

export function createConsolePipe(pipePath: string): ConsolePipe {
  function writeLine(line: string): void {
    let fd: number;
    try {
      fd = openSync(pipePath, constants.O_WRONLY | constants.O_NONBLOCK);
    } catch (err) {
      const code = (err as NodeJS.ErrnoException).code;
      if (code === 'ENXIO' || code === 'ENOENT') throw new ServerDownError(pipePath);
      throw err;
    }
    try {
      writeSync(fd, line.endsWith('\n') ? line : line + '\n');
    } finally {
      closeSync(fd);
    }
  }

  return {
    writeLine,
    whitelistAdd(name: string) {
      assertSafeName(name);
      writeLine(`whitelist add ${name}`);
    },
    whitelistRemove(name: string) {
      assertSafeName(name);
      writeLine(`whitelist remove ${name}`);
    },
  };
}
