import { afterEach, expect, it, vi } from 'vitest';
import { mkdtemp, readFile, writeFile, rm, mkdir, symlink } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { createHash } from 'node:crypto';
import { BotDb } from '../src/db.js';
import { FeedbackStore } from '../src/feedback-store.js';
import { applyFeedbackUpdate } from '../src/feedback-update.js';
import { flushOnline } from '../src/feedback-runtime.js';
import { verifyFeedbackRelease } from '../src/feedback-release-proof.js';
const uuid = '069a79f4-44e9-4726-a5be-fca90e38aaf5';
const revision = 'a'.repeat(40), artifactSha256 = 'c'.repeat(64);
let db: BotDb; let dir: string;
afterEach(async () => { db?.close(); if (dir) await rm(dir,{recursive:true,force:true}); });
async function setup(channel = 'beta') {
  dir = await mkdtemp(join(tmpdir(),'feedback-update-')); db = new BotDb(join(dir,'bot.sqlite'));
  db.setKv('events_outbox_offset','1234');
  new FeedbackStore(db).recordIssue({eventId:'source-event',issueNumber:42,playerUuid:uuid,playerName:'OldName',feedbackText:'available_on_live',now:1});
  const runtimePath = join(dir,'.newhaven-runtime.json');
  await mkdir(join(dir,'managed')); await writeFile(join(dir,'managed/core.jar'),'actual jar fixture');
  const hash = createHash('sha256').update('actual jar fixture').digest('hex');
  await writeFile(runtimePath,JSON.stringify({schema:1,source_sha:revision,container:channel==='beta'?'new-haven-beta':'new-haven',run_id:'123',image_id:'sha256:'+ 'd'.repeat(64),
    observed_paths:['managed'],observed:{'managed/core.jar':hash},pack_sha256:'b'.repeat(64),
    compatibility:{schema:1,source_sha:revision,run_id:'123',trusted_main_run:'123',client_join:'passed',release_sha256:artifactSha256,compatibility_key:'e'.repeat(64),pack_sha256:'b'.repeat(64)}}));
  return {runtimePath,root:dir,inspect:async()=>({image:'sha256:'+'d'.repeat(64),healthy:true})};
}
const update = (status:string,id=status) => ({updateId:id,issueNumber:42,status,operator:'maintainer',summary:'A concrete finding.',nextAction:'Review the next step.'});
async function toBeta(proof: Awaited<ReturnType<typeof setup>>) {
  for (const status of ['being_investigated','planning','awaiting_review','approved','in_development'])
    await applyFeedbackUpdate(db,update(status),undefined,'operator');
  return applyFeedbackUpdate(db,{...update('in_beta_testing'),revision,artifactSha256},proof,'operator');
}
it('records atomic history, dedupes canonical retries and preserves owner, outbox and offline delivery', async () => {
  await setup(); const u=update('being_investigated','one');
  expect(await applyFeedbackUpdate(db,u)).toBe(true); expect(await applyFeedbackUpdate(db,u)).toBe(false);
  expect(db.history('source-event')).toHaveLength(2); expect(db.getKv('events_outbox_offset')).toBe('1234');
  expect(db.getFeedbackIssueByNumber(42)?.player_uuid).toBe(uuid);
  const lines:string[]=[];const pipe={writeLine:(s:string)=>{lines.push(s);},whitelistAdd:()=>{},whitelistRemove:()=>{}};
  const snapshot=join(dir,'online.json');
  await writeFile(snapshot,JSON.stringify({v:1,ts:1000,players:[{uuid,name:'NewName'}]}));
  await flushOnline(db,pipe,snapshot,30000);expect(lines).toHaveLength(0);
  await flushOnline(db,pipe,snapshot,1001);expect(lines).toHaveLength(1);expect(lines[0]).toContain('tellraw NewName ');
  expect(lines[0]).not.toContain(uuid);expect(lines[0]).not.toContain('OldName');
  await flushOnline(db,pipe,snapshot,1002);expect(lines).toHaveLength(1);
  await expect(applyFeedbackUpdate(db,{...u,summary:'Different'})).rejects.toThrow('reused');
});
it('workers stop at review and cannot grant themselves human authority through payloads', async () => {
  await setup();
  for (const status of ['being_investigated','planning','awaiting_review']) await applyFeedbackUpdate(db,update(status));
  for (const status of ['approved','deferred','closed','archived','not_planned','available_on_live'])
    await expect(applyFeedbackUpdate(db,update(status))).rejects.toThrow('Human');
  await expect(applyFeedbackUpdate(db,{...update('approved'),authority:'operator'})).rejects.toThrow('Invalid');
  await applyFeedbackUpdate(db,update('disposition_review'),undefined,'operator');
  await expect(applyFeedbackUpdate(db,{...update('closed'),summary:''},undefined,'operator')).rejects.toThrow('reason');
  await applyFeedbackUpdate(db,update('closed'),undefined,'operator');
  await expect(applyFeedbackUpdate(db,update('being_investigated','resume'))).rejects.toThrow('Human');
  expect(db.allFeedbackIssues()).toHaveLength(1); expect(db.history('source-event').at(-1)?.actor).toBe('operator');
});
it('requires real target receipt, observed bytes, healthy image and matching release for beta/live', async () => {
  const proof=await setup(); await toBeta(proof);
  const live={...update('available_on_live'),revision,artifactSha256};
  await expect(applyFeedbackUpdate(db,live,proof,'operator')).rejects.toThrow('environment');
  const record=JSON.parse(await readFile(proof.runtimePath,'utf8'));record.container='new-haven';
  await writeFile(proof.runtimePath,JSON.stringify(record));
  await expect(applyFeedbackUpdate(db,{...live,revision:'b'.repeat(40)},proof,'operator')).rejects.toThrow('revision');
  await expect(applyFeedbackUpdate(db,{...live,artifactSha256:'0'.repeat(64)},proof,'operator')).rejects.toThrow('artifact');
  await expect(applyFeedbackUpdate(db,live,{...proof,inspect:async()=>({image:'wrong',healthy:true})},'operator')).rejects.toThrow('health');
  await writeFile(join(dir,'managed/extra.jar'),'extra');
  await expect(applyFeedbackUpdate(db,live,proof,'operator')).rejects.toThrow('digest');
  await rm(join(dir,'managed/extra.jar'));await writeFile(join(dir,'managed/core.jar'),'changed');
  await expect(applyFeedbackUpdate(db,live,proof,'operator')).rejects.toThrow('digest');
  await writeFile(join(dir,'managed/core.jar'),'actual jar fixture');
  expect(await applyFeedbackUpdate(db,live,proof,'operator')).toBe(true);
  expect(db.getFeedbackIssueByNumber(42)?.target_env).toBe('prod');
});
it('accepts the beta runtime receipt emitted by runtime.py without a duplicated pack hash', async()=>{
  const proof=await setup();
  const record=JSON.parse(await readFile(proof.runtimePath,'utf8'));
  // runtime.receipt stores beta's pack identity inside compatibility. Only the
  // production remote record operation duplicates it at the top level.
  delete record.pack_sha256;
  await writeFile(proof.runtimePath,JSON.stringify(record));
  expect(await verifyFeedbackRelease(proof,'beta',revision,artifactSha256)).toMatchObject({packSha256:'b'.repeat(64)});
  expect(await toBeta(proof)).toBe(true);
});
it('rejects disagreement with a duplicated production pack identity', async()=>{
  const proof=await setup('prod');
  const record=JSON.parse(await readFile(proof.runtimePath,'utf8'));
  record.pack_sha256='f'.repeat(64);
  await writeFile(proof.runtimePath,JSON.stringify(record));
  await expect(verifyFeedbackRelease(proof,'prod',revision,artifactSha256)).rejects.toThrow('artifact');
});
it('does not overwrite a closure made during asynchronous runtime verification', async()=>{
  const proof=await setup();
  const raced={...proof,inspect:async()=>{
    db.updateFeedback('source-event','closed','Maintainer closure',null,20);
    return proof.inspect();
  }};
  await expect(toBeta(raced)).rejects.toThrow('transition');
  expect(db.getFeedbackIssueByNumber(42)).toMatchObject({status:'closed',status_reason:'Maintainer closure'});
  expect(db.getKv('feedback-update:in_beta_testing')).toBeUndefined();
});
it('deduplicates updates that both begin before runtime verification settles', async()=>{
  const proof=await setup();db.updateFeedback('source-event','in_development','Approved',null,20);
  const u={...update('in_beta_testing'),revision,artifactSha256};
  const results=await Promise.all([applyFeedbackUpdate(db,u,proof,'operator'),applyFeedbackUpdate(db,u,proof,'operator')]);
  expect(results.sort()).toEqual([false,true]);
  expect(db.history('source-event').filter(h=>h.operation_id==='in_beta_testing')).toHaveLength(1);
});
it('rejects quarantine, path traversal and symlinked runtime evidence', async()=>{
  const proof=await setup();await toBeta(proof);
  await writeFile(join(dir,'.newhaven-reload-blocked'),'blocked');
  await expect(applyFeedbackUpdate(db,{...update('in_beta_testing','again'),revision,artifactSha256},proof,'operator')).rejects.toThrow('quarantined');
  await rm(join(dir,'.newhaven-reload-blocked'));
  await rm(join(dir,'managed/core.jar'));await symlink(join(dir,'bot.sqlite'),join(dir,'managed/core.jar'));
  await expect(applyFeedbackUpdate(db,{...update('in_beta_testing','again'),revision,artifactSha256},proof,'operator')).rejects.toThrow('Symlink');
  const record=JSON.parse(await readFile(proof.runtimePath,'utf8'));record.observed_paths=['../outside'];await writeFile(proof.runtimePath,JSON.stringify(record));
  await expect(applyFeedbackUpdate(db,{...update('in_beta_testing','again'),revision,artifactSha256},proof,'operator')).rejects.toThrow('Unsafe');
});
it('rolls back history, state, audit and dedupe if notification enqueue fails',async()=>{
  await setup();const u=update('being_investigated','atomic');
  vi.spyOn(db,'enqueueOnce').mockImplementationOnce(()=>{throw new Error('disk full');});
  await expect(applyFeedbackUpdate(db,u)).rejects.toThrow('disk full');
  expect(db.history('source-event')).toHaveLength(1);expect(db.getFeedbackIssueByNumber(42)?.status).toBe('recorded');
  expect(db.getKv('feedback-update:atomic')).toBeUndefined();
  expect(await applyFeedbackUpdate(db,u)).toBe(true);
});
it('rejects malformed updates, unknown reports and skipped lifecycle gates',async()=>{
  await setup();await expect(applyFeedbackUpdate(db,{...update('recorded'),command:'stop'})).rejects.toThrow('Invalid');
  await expect(applyFeedbackUpdate(db,{...update('recorded'),issueNumber:999})).rejects.toThrow('Unknown');
  await expect(applyFeedbackUpdate(db,update('approved'),undefined,'operator')).rejects.toThrow('transition');
  expect(db.pendingDeliveries(uuid)).toHaveLength(0);
});
