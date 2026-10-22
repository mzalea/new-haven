/** Constant automated evidence contract; never a human acceptance record. */
export const CASES = ['FBC-01-native-submit','FBC-02-worker-transport','FBC-03-disconnect-reconnect',
  'FBC-04-ownership-pages','FBC-05-native-reply','FBC-06-worker-restart','FBC-07-core-restart','FBC-08-cleanup'] as const;
export function canaryTitle(id:string):string { return `[in-game] SYNTHETIC automation canary ${id}`; }
export function verifiedCanary(issue:unknown,id:string,number:number,marker:string):boolean {
  if(!issue||typeof issue!=='object')return false;
  const r=issue as Record<string,unknown>;
  return Number.isSafeInteger(number)&&number>0&&r.number===number&&r.title===canaryTitle(id)
    &&typeof r.body==='string'&&r.body.includes(marker)&&r.body.includes(`SYNTHETIC automation canary ${id}`)
    &&!('pull_request' in r);
}
export function requireTrustedJob(env:NodeJS.ProcessEnv):void {
  if(env.GITHUB_EVENT_NAME!=='workflow_dispatch'||env.GITHUB_REF!=='refs/heads/main'
    ||env.GITHUB_REPOSITORY!=='mzalea/new-haven'||!/^\d+$/.test(env.GITHUB_RUN_ID??'')
    ||!/^\d+$/.test(env.GITHUB_RUN_ATTEMPT??'')||!/^[a-f0-9]{40}$/.test(env.GITHUB_SHA??'')
    ||!env.GITHUB_TOKEN||env.FEEDBACK_CANARY_CONFIRM!=='synthetic-feedback-canary')throw new Error('Actual transport requires trusted main job and ephemeral token');
}

/** Only pass a number here AFTER GET verification of exact title/body/marker. */
export function cleanupDisposition(issuePosts:number,verifiedNumber:number|undefined):'not-created'|'verified'|'unresolved' {
 if(!Number.isSafeInteger(issuePosts)||issuePosts<0)return 'unresolved';
 if(verifiedNumber!==undefined&&Number.isSafeInteger(verifiedNumber)&&verifiedNumber>0)return 'verified';
 return issuePosts===0?'not-created':'unresolved';
}

/** A zero exit is expected only after this JVM's own verified completion. */
export function prematureCoreExit(exitCode:number|null,signal:string|null,phase:unknown,expectedPhase:string):boolean {
 return signal!==null || (exitCode!==null && (exitCode!==0 || phase!==expectedPhase));
}

/** Launcher/worker transport alone need the ephemeral token. */
export function withoutJobTokens(env:NodeJS.ProcessEnv):NodeJS.ProcessEnv {
 const child={...env};delete child.GITHUB_TOKEN;delete child.GH_TOKEN;return child;
}
