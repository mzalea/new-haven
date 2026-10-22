import {expect,it} from 'vitest';
import {execFileSync} from 'node:child_process';
import {CASES,canaryTitle,verifiedCanary,requireTrustedJob,cleanupDisposition,prematureCoreExit,withoutJobTokens} from './canary/policy.js';
it('cleanup is restricted to the exact numbered synthetic issue and marker',()=>{
 const good={number:42,title:canaryTitle('run-1'),body:'SYNTHETIC automation canary run-1\nmarker'};
 expect(verifiedCanary(good,'run-1',42,'marker')).toBe(true);
 for(const bad of [{...good,number:43},{...good,title:'Real feedback'}, {...good,body:'missing marker'},
                   {...good,pull_request:{}},null])expect(verifiedCanary(bad,'run-1',42,'marker')).toBe(false);
 expect(verifiedCanary(good,'run-2',42,'marker')).toBe(false);
});
it('actual transport cannot be invoked by a local shell, PR or another repository',()=>{
 const env={GITHUB_EVENT_NAME:'workflow_dispatch',GITHUB_REF:'refs/heads/main',GITHUB_REPOSITORY:'mzalea/new-haven',
 FEEDBACK_CANARY_CONFIRM:'synthetic-feedback-canary',GITHUB_RUN_ID:'123',GITHUB_RUN_ATTEMPT:'1',GITHUB_SHA:'a'.repeat(40),GITHUB_TOKEN:'fixture'};
 expect(()=>requireTrustedJob(env)).not.toThrow();
 for(const change of [{GITHUB_EVENT_NAME:'pull_request'},{GITHUB_REF:'refs/heads/feature'},
 {GITHUB_REPOSITORY:'other/repo'},{FEEDBACK_CANARY_CONFIRM:''},{GITHUB_TOKEN:''},{GITHUB_SHA:'bad'}])expect(()=>requireTrustedJob({...env,...change})).toThrow();
 expect(new Set(CASES).size).toBe(8);
});

it('unmapped or unverified attempted creation cannot claim successful cleanup',()=>{
 expect(cleanupDisposition(0,undefined)).toBe('not-created');
 expect(cleanupDisposition(1,undefined)).toBe('unresolved');
 expect(cleanupDisposition(1,NaN)).toBe('unresolved');
 expect(cleanupDisposition(1,42)).toBe('verified');
 expect(cleanupDisposition(-1,undefined)).toBe('unresolved');
 const wrong={number:42,title:canaryTitle('run-1'),body:'SYNTHETIC automation canary run-1 wrong-marker'};
 expect(verifiedCanary(wrong,'run-1',42,'exact-marker')).toBe(false);
});

it('every supervisor wait rejects premature Core exit including stale prior JVM completion',()=>{
 expect(prematureCoreExit(null,null,'submitted','verified')).toBe(false);
 expect(prematureCoreExit(0,null,'submitted','verified')).toBe(true);
 expect(prematureCoreExit(1,null,'verified','verified')).toBe(true);
 expect(prematureCoreExit(null,'SIGTERM','verified','verified')).toBe(true);
 expect(prematureCoreExit(0,null,'verified','core-resumed')).toBe(true);
 expect(prematureCoreExit(0,null,'verified','verified')).toBe(false);
 expect(prematureCoreExit(0,null,'core-resumed','core-resumed')).toBe(false);
});

it('real nonworker child receives no job token even when launcher has sentinel credentials',()=>{
 const parent={...process.env,GITHUB_TOKEN:'sentinel-github',GH_TOKEN:'sentinel-gh'};
 const output=execFileSync(process.execPath,['-e',"console.log(JSON.stringify({github:'GITHUB_TOKEN' in process.env,gh:'GH_TOKEN' in process.env}))"],
  {env:withoutJobTokens(parent),encoding:'utf8'});
 expect(JSON.parse(output)).toEqual({github:false,gh:false});
 expect(parent.GITHUB_TOKEN).toBe('sentinel-github');
});
