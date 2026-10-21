import { afterEach, expect, it, vi } from 'vitest';
import { mkdtemp, readFile, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import Database from 'better-sqlite3';
import { BotDb } from '../src/db.js';
import { FeedbackStore } from '../src/feedback-store.js';
import { feedbackInteractions } from '../src/feedback-interactions.js';
import { eventMarker } from '../src/feedback.js';
import { SlidingWindow } from '../src/rate-limit.js';
const uuid='069a79f4-44e9-4726-a5be-fca90e38aaf5',other='aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa';
let db:BotDb; let dir:string;
afterEach(async()=>{db?.close();if(dir)await rm(dir,{recursive:true,force:true});});
async function setup(fetchImpl:typeof fetch) {
 dir=await mkdtemp(join(tmpdir(),'feedback-interactions-'));db=new BotDb(join(dir,'bot.sqlite'));
 const store=new FeedbackStore(db);store.recordIssue({eventId:'report',issueNumber:42,playerUuid:uuid,playerName:'Tester',feedbackText:'Original report',now:1});
 const deps={github:{repo:'owner/repo',token:'test'},store,labels:[],pipe:{writeLine:vi.fn(),whitelistAdd:vi.fn(),whitelistRemove:vi.fn()},log:vi.fn(),
   limiter:new SlidingWindow(5,3600000),statusPath:join(dir,'feedback-status.json'),environment:'beta',fetchImpl,now:()=>100000};
 return {deps,handlers:feedbackInteractions(deps)};
}
const event=(id='reply-one')=>({id,ts:10,type:'feedback_reply',uuid,name:'Tester',payload:{reportEventId:'report',text:'A useful answer'}});
it('migrates an existing SQLite database without changing mappings, cursors, notifications or original text',async()=>{
 dir=await mkdtemp(join(tmpdir(),'feedback-migration-'));const path=join(dir,'old.sqlite');
 const old=new Database(path);old.exec(`CREATE TABLE feedback_issue(event_id TEXT PRIMARY KEY,issue_number INTEGER NOT NULL,player_uuid TEXT NOT NULL,player_name TEXT NOT NULL,feedback_text TEXT NOT NULL,status TEXT NOT NULL,status_reason TEXT,target_env TEXT,created_at INTEGER NOT NULL,updated_at INTEGER NOT NULL);
 CREATE TABLE kv(key TEXT PRIMARY KEY,value TEXT);INSERT INTO kv VALUES('events_outbox_offset','5678');`);
 old.prepare('INSERT INTO feedback_issue VALUES(?,?,?,?,?,?,?,?,?,?)').run('old',99,uuid,'OldName','Untouched original','not_planned','Old reason',null,10,20);old.close();
 db=new BotDb(path);db.enqueueOnce('old-notice',uuid,'OldName','Keep this notice',21);db.close();db=new BotDb(path);
 expect(db.getKv('events_outbox_offset')).toBe('5678');expect(db.getFeedbackIssueByNumber(99)?.feedback_text).toBe('Untouched original');
 expect(db.getFeedbackIssueByNumber(99)?.status_reason).toBe('Old reason');expect(db.history('old')).toHaveLength(1);
 expect(db.history('old')[0]?.summary).toContain('earlier history is unavailable');expect(db.pendingDeliveries(uuid)).toHaveLength(1);
});
it('publishes one reply, resumes a question without approving implementation, and preserves the original',async()=>{
 const fetcher=vi.fn(async()=>new Response(JSON.stringify({id:12}),{status:201}));const {handlers,deps}=await setup(fetcher);
 db.updateFeedback('report','needs_information','Question',null,2);
 await handlers.feedback_reply!(event());await handlers.feedback_reply!(event());
 expect(fetcher).toHaveBeenCalledTimes(1);expect(db.getFeedbackIssueByNumber(42)?.status).toBe('being_investigated');
 expect(db.getFeedbackIssueByNumber(42)?.feedback_text).toBe('Original report');expect(db.history('report')).toHaveLength(2);
 expect(db.pending().find(p=>p.event_id==='reply-one')?.state).toBe('posted');
 await deps.store.writeProjection(deps.statusPath);
 const projection=JSON.parse(await readFile(join(dir,'feedback-status-v2.json'),'utf8'));
 expect(projection.reports.report.history[1].operationId).toBe('reply:reply-one');
});
it('preserves a maintainer decision made while a reply is publishing',async()=>{
 const fetcher=vi.fn(async()=>{
  db.updateFeedback('report','closed','Maintainer decision',null,20);
  db.appendHistory({operation_id:'close',event_id:'report',at:20,actor:'operator',status:'closed',summary:'Closed after review',next_action:'No further action',related_issue:null});
  return new Response(JSON.stringify({id:12}),{status:201});
 });
 const {handlers}=await setup(fetcher);db.updateFeedback('report','needs_information','Question',null,2);
 await handlers.feedback_reply!(event());
 expect(db.getFeedbackIssueByNumber(42)).toMatchObject({status:'closed',status_reason:'Maintainer decision'});
 expect(db.history('report').at(-1)).toMatchObject({status:'closed',next_action:'No further action'});
 expect(db.getKv('reply-creation:reply-one')).toBe('posted');
});
it('rejects foreign replies and read events, including renamed players with another UUID',async()=>{
 const fetcher=vi.fn();const {handlers}=await setup(fetcher);
 await handlers.feedback_reply!({...event(),uuid:other});expect(fetcher).not.toHaveBeenCalled();
 const seq=db.history('report')[0]!.id;
 await handlers.feedback_read!({id:'read',ts:3,type:'feedback_read',uuid:other,name:'Tester',payload:{reportEventId:'report',sequence:seq}});
 expect(db.readSequences(uuid,'report')).toEqual([]);expect(db.pendingDeliveries(other)[0]?.message).not.toContain('Original');
});
it('reconciles crash-after-POST without posting twice, including handler restart',async()=>{
 let posted=false;
 const fetcher=vi.fn(async(_url:unknown,init?:RequestInit)=>{
  if(init?.method==='POST'){posted=true;throw new Error('socket closed');}
  return new Response(JSON.stringify([{id:12,body:'Answer\n'+eventMarker('reply:reply-one','beta')}]),{status:200});
 });
 const {handlers,deps}=await setup(fetcher);
 await expect(handlers.feedback_reply!(event())).rejects.toThrow('interrupted');expect(posted).toBe(true);
 const restarted=feedbackInteractions(deps);await restarted.feedback_reply!(event());
 expect(fetcher.mock.calls.filter(([,init])=>init?.method==='POST')).toHaveLength(1);
 expect(db.history('report')).toHaveLength(2);
});
it('keeps an ambiguous absent reply pending rather than reposting',async()=>{
 const fetcher=vi.fn(async(_url:unknown,init?:RequestInit)=>{if(init?.method==='POST')throw new Error('timeout');return new Response('[]');});
 const {handlers,deps}=await setup(fetcher);await expect(handlers.feedback_reply!(event())).rejects.toThrow();
 await expect(feedbackInteractions(deps).feedback_reply!(event())).rejects.toThrow('no second POST');
 expect(fetcher.mock.calls.filter(([,init])=>init?.method==='POST')).toHaveLength(1);expect(db.pending()[0]?.state).toBe('queued');
});
it('read acknowledgements mark only displayed updates; forged sequences and repeated replies are harmless',async()=>{
 const fetcher=vi.fn(async()=>new Response(JSON.stringify({id:12}),{status:201}));const {handlers}=await setup(fetcher);
 await handlers.feedback_reply!(event());const rows=db.history('report');
 await handlers.feedback_read!({id:'read',ts:4,type:'feedback_read',uuid,name:'Tester',payload:{reportEventId:'report',sequence:rows[1]!.id}});
 expect(db.readSequences(uuid,'report')).toEqual([rows[1]!.id]);expect(db.readSequences(uuid,'report')).not.toContain(rows[0]!.id);
 await expect(handlers.feedback_read!({id:'bad',ts:5,type:'feedback_read',uuid,name:'Tester',payload:{reportEventId:'report',sequence:999}})).rejects.toThrow('sequence');
});
it('limits new replies separately while accepted retries retain admission',async()=>{
 let reject=true;const fetcher=vi.fn(async()=>reject ? new Response('slow',{status:429}) : new Response(JSON.stringify({id:12}),{status:201}));
 const {deps}=await setup(fetcher);const handlers=feedbackInteractions(deps,new SlidingWindow(1,3600000));
 await expect(handlers.feedback_reply!(event())).rejects.toThrow('429');reject=false;
 await handlers.feedback_reply!(event('second'));expect(db.pending().find(p=>p.event_id==='second')?.state).toBe('rate_limited');
 await handlers.feedback_reply!(event());expect(db.getKv('reply-creation:reply-one')).toBe('posted');
});
