import { feedbackInteractions } from './feedback-interactions.js';
/** Beta intake without a second Discord login or production onboarding service. */
import { dirname, join } from 'node:path';
import { BotDb } from './db.js';
import { FeedbackStore } from './feedback-store.js';
import { createConsolePipe } from './console-pipe.js';
import { makeFeedbackHandler } from './feedback.js';
import { makeDispatcher } from './dispatch.js';
import { OutboxTail } from './outbox-tail.js';
import { SlidingWindow } from './rate-limit.js';
import { startFeedbackMaintenance } from './feedback-runtime.js';

const required = (key: string): string => {
  const value = process.env[key];
  if (!value) throw new Error(`Missing required configuration: ${key}`);
  return value;
};
const environment = required('FEEDBACK_ENVIRONMENT');
if (environment !== 'beta') throw new Error('Standalone worker is beta-only; production uses existing bot');
const db = new BotDb(required('SQLITE_PATH'));
const outbox = required('EVENTS_OUTBOX_PATH');
const statusPath = join(dirname(outbox), 'feedback-status.json');
const store = new FeedbackStore(db);
const pipe = createConsolePipe(required('CONSOLE_PIPE'));
const deps = { github: { token: required('GITHUB_TOKEN'), repo: required('GITHUB_REPO') },
  environment, labels: ['feedback'], limiter: new SlidingWindow(5, 3600000), store, pipe, statusPath, log: console.log };
const handler = makeFeedbackHandler(deps);
const tail = new OutboxTail({ path: outbox,
  cursor: { load: () => Number(db.getKv('events_outbox_offset') ?? 0), save: n => db.setKv('events_outbox_offset', String(n)) },
  onLine: makeDispatcher({ ...feedbackInteractions(deps), feedback: handler, player_join: async () => {} }, console.log),
  onError: err => console.error('Feedback outbox retained for retry:', err),
});
const stop = startFeedbackMaintenance(db, store, pipe, statusPath);
tail.start();
for (const signal of ['SIGINT', 'SIGTERM']) process.on(signal, () => { tail.stop(); stop(); process.exit(0); });
