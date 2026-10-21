import { readFile } from 'node:fs/promises';
import { BotDb } from './db.js';
import { applyFeedbackUpdate } from './feedback-update.js';

const [dbPath, requestPath, runtimePath, root, ...extra] = process.argv.slice(2);
if (!dbPath || !requestPath || extra.length || Boolean(runtimePath) !== Boolean(root)) {
  console.error('Usage: node dist/feedback-update-cli.js DB REQUEST.json [CURRENT_RUNTIME_RECEIPT TARGET_ROOT]');
  process.exitCode = 1;
} else {
  const db = new BotDb(dbPath);
  try {
    const raw = JSON.parse(await readFile(requestPath, 'utf8'));
    const changed = await applyFeedbackUpdate(db, raw, runtimePath && root ? { runtimePath, root } : undefined, 'operator');
    console.log(changed ? 'Status committed; notification queued.' : 'Already applied; no notification added.');
  } catch (err) {
    console.error(`Feedback update rejected: ${(err as Error).message}`);
    process.exitCode = 1;
  } finally { db.close(); }
}
