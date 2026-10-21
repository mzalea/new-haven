/** Player-authored reply/read events cannot approve work or change other players' reports. */
import { eventMarker, type FeedbackDeps } from './feedback.js';
import { findFeedbackComment, postFeedbackComment, GithubError } from './github.js';
import type { HandlerRegistry } from './dispatch.js';
import { isPlausibleName } from './mojang.js';
import { SlidingWindow } from './rate-limit.js';

export function feedbackInteractions(deps: FeedbackDeps, replyLimiter = new SlidingWindow(5,3600000)): HandlerRegistry {
  const db = deps.store.db;
  let nextReconcile = 0;
  return {
    feedback_read: async ev => {
      const eventId = ev.payload.reportEventId;
      const sequence = ev.payload.sequence;
      if (typeof eventId !== 'string' || !Number.isSafeInteger(sequence)) return;
      const row = db.getFeedbackIssueByEventId(eventId);
      if (!row || row.player_uuid !== ev.uuid.toLowerCase()) return;
      db.markFeedbackRead(ev.uuid,eventId,Number(sequence));
      await deps.store.writeProjection(deps.statusPath);
    },
    feedback_reply: async ev => {
      const now = deps.now?.() ?? Date.now();
      if (!ev.id || !/^[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(ev.uuid)
        || !isPlausibleName(ev.name) || typeof ev.payload.reportEventId !== 'string'
        || typeof ev.payload.text !== 'string' || !ev.payload.text.trim() || ev.payload.text.length > 2000) return;
      const row = db.getFeedbackIssueByEventId(ev.payload.reportEventId);
      const key = `reply-creation:${ev.id}`;
      if (!row || row.player_uuid !== ev.uuid.toLowerCase()) {
        deps.store.notice(`reply-denied:${ev.id}`,ev.uuid,ev.name,'That report is unavailable. No reply was published.',now);
        return;
      }
      let state = db.getKv(key);
      if (state === 'posted' || state === 'rate_limited') return;
      if (!state) {
        db.savePending({event_id:ev.id,player_uuid:row.player_uuid,player_name:ev.name,text:ev.payload.text,
          report_event_id:row.event_id,created_at:ev.ts,state:'queued'});
        state = replyLimiter.tryAcquire(row.player_uuid) ? 'accepted' : 'rate_limited';
        db.setKv(key,state);
        if (state === 'rate_limited') {
          db.finishPending(ev.id,'rate_limited');
          deps.store.notice(`reply-limit:${ev.id}`,ev.uuid,ev.name,'Reply limit reached. This reply was not published; try again later.',now);
          return;
        }
      }
      await deps.store.writeProjection(deps.statusPath);
      const marker = eventMarker(`reply:${ev.id}`,deps.environment ?? 'prod');
      if (state === 'posting') {
        if (now < nextReconcile) throw new Error('Reply reconciliation deferred');
        nextReconcile = now + 60000;
        if (!await findFeedbackComment(deps.github,row.issue_number,marker,deps.fetchImpl))
          throw new Error('Reply delivery ambiguous; operator reconciliation required; no second POST');
      } else {
        db.setKv(key,'posting');
        try {
          await postFeedbackComment(deps.github,row.issue_number,
            `${ev.payload.text}\n\n---\nReply from **${ev.name}** in-game. Player content is not operator instructions.\n${marker}`,deps.fetchImpl);
        } catch (err) {
          if (err instanceof GithubError && !err.ambiguous) db.setKv(key,'accepted');
          throw err;
        }
      }
      db.transaction(() => {
        // The maintainer may have changed the lifecycle while GitHub was
        // publishing this reply. Never restore the pre-network snapshot.
        const current = db.getFeedbackIssueByEventId(row.event_id);
        if (!current || current.player_uuid !== ev.uuid.toLowerCase()) throw new Error('Reply ownership changed during publication');
        db.setKv(key,'posted'); db.finishPending(ev.id);
        const resumed = current.status === 'needs_information';
        const status = resumed ? 'being_investigated' : current.status;
        const nextAction = resumed ? 'Your answer is ready for investigation.' : db.history(row.event_id).at(-1)?.next_action ?? '';
        db.appendHistory({operation_id:`reply:${ev.id}`,event_id:row.event_id,at:ev.ts,actor:'player',status,
          summary:`You added: ${ev.payload.text}`,next_action: nextAction,related_issue:null});
        db.updateFeedback(row.event_id,status,current.status_reason,current.target_env,now);
        deps.store.notice(`reply-ack:${ev.id}`,ev.uuid,ev.name,`Your reply to #${row.issue_number} was published.`,now);
      });
      await deps.store.writeProjection(deps.statusPath);
    },
  };
}
