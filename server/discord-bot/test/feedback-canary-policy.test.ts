import {expect,it} from 'vitest';
import {CASES,canaryTitle,verifiedCanary,requireTrustedJob} from './canary/policy.js';
it('cleanup is restricted to the exact numbered synthetic issue and marker',()=>{
 const good={number:42,title:canaryTitle('run-1'),body:'SYNTHETIC automation canary run-1\nmarker'};
 expect(verifiedCanary(good,'run-1',42,'marker')).toBe(true);
 for(const bad of [{...good,number:43},{...good,title:'Real feedback'}, {...good,body:'missing marker'},
                   {...good,pull_request:{}},null])expect(verifiedCanary(bad,'run-1',42,'marker')).toBe(false);
 expect(verifiedCanary(good,'run-2',42,'marker')).toBe(false);
});
it('actual transport cannot be invoked by a local shell, PR or another repository',()=>{
 const env={GITHUB_EVENT_NAME:'workflow_dispatch',GITHUB_REF:'refs/heads/main',GITHUB_REPOSITORY:'mzalea/new-haven',
 GITHUB_RUN_ID:'123',GITHUB_RUN_ATTEMPT:'1',GITHUB_SHA:'a'.repeat(40),GITHUB_TOKEN:'fixture'};
 expect(()=>requireTrustedJob(env)).not.toThrow();
 for(const change of [{GITHUB_EVENT_NAME:'pull_request'},{GITHUB_REF:'refs/heads/feature'},
 {GITHUB_REPOSITORY:'other/repo'},{GITHUB_TOKEN:''},{GITHUB_SHA:'bad'}])expect(()=>requireTrustedJob({...env,...change})).toThrow();
 expect(new Set(CASES).size).toBe(8);
});
