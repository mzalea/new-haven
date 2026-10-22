/** Opt-in cross-process Core/standalone-worker journey. Never uses beta/player data. */
import {spawn,execFileSync,type ChildProcess} from 'node:child_process';
import {createServer,type Server} from 'node:http';
import {constants,openSync,closeSync,readSync,existsSync} from 'node:fs';
import {mkdtemp,mkdir,readFile,writeFile,rename,rm} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {resolve,join,dirname} from 'node:path';
import {randomUUID,randomBytes} from 'node:crypto';
import {fileURLToPath} from 'node:url';
import {parseArgs} from 'node:util';
import {BotDb} from '../../src/db.js';
import {FeedbackStore} from '../../src/feedback-store.js';
import {applyFeedbackUpdate} from '../../src/feedback-update.js';
import {eventMarker} from '../../src/feedback.js';
import {CASES,verifiedCanary,requireTrustedJob,cleanupDisposition,prematureCoreExit,withoutJobTokens} from './policy.js';

const app=resolve(dirname(fileURLToPath(import.meta.url)),'../..');
const root=resolve(app,'../..');
const {values}=parseArgs({options:{mode:{type:'string'},output:{type:'string'}}});
if(!['local-http','github'].includes(values.mode??''))throw Error('Explicit local-http or github mode required');
if(values.mode==='github')requireTrustedJob(process.env);
const mode=values.mode!;
const token=mode==='github'?process.env.GITHUB_TOKEN!:'synthetic-not-a-credential';
const output=resolve(values.output??join(root,'.dev/feedback-canary-evidence.json'));
if(output.startsWith('/srv/')||output.startsWith('/opt/'))throw Error('No runtime evidence target allowed');
await mkdir(dirname(output),{recursive:true});
await savePlaceholder();
async function savePlaceholder(){await writeFile(output,JSON.stringify({schema:1,kind:'synthetic-feedback-canary',mode,complete:false,human_acceptance:false,state:'starting'})+'\n');}
const dir=await mkdtemp(join(tmpdir(),'nh-feedback-fixture-'));
const game=join(dir,'game');await mkdir(game,{mode:0o700});
const id=`fbc-${process.env.GITHUB_RUN_ID??'local'}-${process.env.GITHUB_RUN_ATTEMPT??'1'}-${randomBytes(4).toString('hex')}`;
const fixture={schema:1,kind:'synthetic-feedback-canary',mode,canaryId:id,alice:randomUUID(),bob:randomUUID(),apiBase:'',eventId:'',classHashes:{} as Record<string,string>};
const source=execFileSync('git',['rev-parse','HEAD'],{cwd:root,encoding:'utf8',env:withoutJobTokens(process.env)}).trim();
const results:{id:string;status:'passed'|'failed'|'pending';assertions:string[]}[]=CASES.map(id=>({id,status:'pending',assertions:[]}));
const evidence:Record<string,unknown>={schema:1,kind:fixture.kind,mode,source_sha:source,run_id:process.env.GITHUB_RUN_ID??'local',
 attempt:process.env.GITHUB_RUN_ATTEMPT??'1',canary_id:id,candidate_run:process.env.FEEDBACK_CANDIDATE_RUN??null,
 complete:false,human_acceptance:false,results};
const save=async()=>writeFile(output,JSON.stringify(evidence,null,2)+'\n');
const pass=async(n:number,...assertions:string[])=>{results[n]={id:CASES[n]!,status:'passed',assertions};await save();};
const atomic=async(path:string,value:unknown)=>{await writeFile(path+'.next',JSON.stringify(value));await rename(path+'.next',path);};
const json=async(path:string):Promise<any>=>{try{return JSON.parse(await readFile(path,'utf8'));}catch(e){if((e as NodeJS.ErrnoException).code==='ENOENT')return {};throw e;}};
const deadline=Date.now()+480000;
let cancelled=false;process.once('SIGTERM',()=>{cancelled=true;});process.once('SIGINT',()=>{cancelled=true;});
const wait=async(fn:()=>Promise<boolean>,what:string)=>{while(!await fn()){if(core&&(core.exitCode!==null||core.signalCode!==null)){const phase=(await json(join(game,'core-state.json'))).phase;if(prematureCoreExit(core.exitCode,core.signalCode,phase,coreCompletionPhase))throw Error('Actual Core engine exited before successful native milestone; see bounded native log');}if(worker&&(worker.exitCode!==null||worker.signalCode!==null))throw Error('Standalone worker exited unexpectedly');if(cancelled)throw Error('Fixture cancelled; verified cleanup required');if(Date.now()>deadline)throw Error('Timed out: '+what);await new Promise(r=>setTimeout(r,100));}};
const assert=(condition:unknown,message:string)=>{if(!condition)throw Error(message);};
let http:Server|undefined;
let worker:ChildProcess|undefined;
let core:ChildProcess|undefined;
let coreCompletionPhase='verified';
let db:BotDb|undefined;
let fifo:number|undefined;
let issueNumber:number|undefined;
let eventId='';
let marker='';
let error:unknown;
const fakeIssues:any[]=[];const fakeComments:any[]=[];
async function setupHttp(){
 http=createServer(async(req,res)=>{
  try{
   let raw='';for await(const c of req){raw+=c;if(raw.length>65536)throw Error('Body too large');}
   const path=req.url!.split('?')[0];const method=req.method;
   res.setHeader('Content-Type','application/json');
   if(method==='POST'&&path==='/repos/mzalea/new-haven/issues'){
    assert(fakeIssues.length===0,'Duplicate issue POST');const body=JSON.parse(raw);
    fakeIssues.push({...body,number:42,state:'open',html_url:'https://github.com/mzalea/new-haven/issues/42',user:{login:'github-actions[bot]'}});
    res.writeHead(201);res.end(JSON.stringify(fakeIssues[0]));
   }else if(method==='POST'&&path==='/repos/mzalea/new-haven/issues/42/comments'){
    const body=JSON.parse(raw);fakeComments.push({...body,id:100+fakeComments.length});res.writeHead(201);res.end(JSON.stringify(fakeComments.at(-1)));
   }else if(method==='GET'&&path==='/repos/mzalea/new-haven/issues')res.end(JSON.stringify(fakeIssues));
   else if(method==='GET'&&path==='/repos/mzalea/new-haven/issues/42')res.end(JSON.stringify(fakeIssues[0]));
   else if(method==='GET'&&path==='/repos/mzalea/new-haven/issues/42/comments')res.end(JSON.stringify(fakeComments));
   else if(method==='PATCH'&&path==='/repos/mzalea/new-haven/issues/42'){
    assert(JSON.parse(raw).state==='closed','Only close supported');fakeIssues[0].state='closed';res.end(JSON.stringify(fakeIssues[0]));
   }else{res.writeHead(404);res.end('{}');}
  }catch(e){res.writeHead(500);res.end(JSON.stringify({error:String(e)}));}
 });
 await new Promise<void>(r=>http!.listen(0,'127.0.0.1',r));
 const address=http.address();assert(address&&typeof address==='object','HTTP address');fixture.apiBase='http://127.0.0.1:'+((address as {port:number}).port);
}
async function api(path:string,method='GET',body?:unknown):Promise<any>{
 const base=mode==='github'?'https://api.github.com':fixture.apiBase;
 const response=await fetch(base+'/repos/mzalea/new-haven'+path,{method,headers:{Authorization:`Bearer ${token}`,
  Accept:'application/vnd.github+json','X-GitHub-Api-Version':'2022-11-28',...(body?{'Content-Type':'application/json'}:{})},
  ...(body?{body:JSON.stringify(body)}:{}),signal:AbortSignal.timeout(15000)});
 if(!response.ok)throw Error('Canary API '+method+' '+path+' HTTP '+response.status);
 return response.json();
}
async function stop(child:ChildProcess|undefined){
 if(!child||child.exitCode!==null||child.signalCode!==null)return;
 child.kill('SIGTERM');await Promise.race([new Promise<void>(r=>child.once('exit',()=>r())),new Promise<void>(r=>setTimeout(r,10000))]);
 if(child.exitCode===null&&child.signalCode===null){child.kill('SIGKILL');await new Promise<void>(r=>child.once('exit',()=>r()));throw Error('Child required forced termination');}
}
function startWorker(){
 const log=openSync(join(dir,'worker.log'),'a');
 worker=spawn(process.execPath,['--import',join(app,'test/canary/transport.mjs'),join(app,'dist/feedback-worker.js')],{
 cwd:app,env:{PATH:process.env.PATH,HOME:dir,NODE_ENV:'production',FEEDBACK_ENVIRONMENT:'beta',GITHUB_TOKEN:token,
 GITHUB_REPO:'mzalea/new-haven',SQLITE_PATH:join(dir,'fixture.sqlite'),EVENTS_OUTBOX_PATH:join(game,'events.jsonl'),
 CONSOLE_PIPE:join(game,'console.in'),NH_FEEDBACK_FIXTURE_DIR:game},stdio:['ignore',log,log]});closeSync(log);
}
function startCore(stage:string){
 coreCompletionPhase=stage==='resume'?'core-resumed':'verified';
 const env:NodeJS.ProcessEnv={...withoutJobTokens(process.env),NH_FEEDBACK_FIXTURE_DIR:game,NH_FEEDBACK_STAGE:stage};
 delete env.GITHUB_TOKEN;delete env.GH_TOKEN;
 const log=openSync(join(dir,'core-'+stage+'.log'),'a');
 core=spawn('bash',['./gradlew','--offline','runFeedbackJourneyServer'],{cwd:join(root,'mods/newhaven-core'),env,stdio:['ignore',log,log]});closeSync(log);
}
function readPipe(){let text='';const buffer=Buffer.alloc(8192);for(;;){try{const n=readSync(fifo!,buffer,0,buffer.length,null);if(!n)break;text+=buffer.subarray(0,n).toString();}catch(e){if((e as NodeJS.ErrnoException).code==='EAGAIN')break;throw e;}}return text;}
try{
 if(mode==='local-http')await setupHttp();
 let implementation:any;
 if(mode==='github')implementation=JSON.parse(await readFile(process.env.NH_FEEDBACK_CANDIDATE_IDENTITY!,'utf8'));
 else {
  const jar=join(root,'mods/newhaven-core/build/libs/newhaven-core-0.1.0.jar');
  const code="import sys,json,hashlib;sys.path.insert(0,'scripts/feedback-canary');from candidate import jar_classes;data=open(sys.argv[1],'rb').read();print(json.dumps(dict(basis='local-clean-build-NOT-released-artifact',jar_sha256=hashlib.sha256(data).hexdigest(),classHashes=jar_classes(data))))";
  implementation=JSON.parse(execFileSync('python',['-c',code,jar],{cwd:root,encoding:'utf8',env:withoutJobTokens(process.env)}));
 }
 fixture.classHashes=implementation.classHashes;assert(Object.keys(fixture.classHashes).length>0,'Exact class map required');
 evidence.implementation_identity=implementation;
 evidence.node_version=process.version;
 await atomic(join(game,'fixture.json'),fixture);
 execFileSync('mkfifo',['-m','660',join(game,'console.in')],{env:withoutJobTokens(process.env)});fifo=openSync(join(game,'console.in'),constants.O_RDWR|constants.O_NONBLOCK);
 db=new BotDb(join(dir,'fixture.sqlite'));const store=new FeedbackStore(db);
 startCore('initial');
 await wait(async()=>{const state=await json(join(game,'core-state.json'));if(state.eventId){eventId=state.eventId;return true;}if(core?.exitCode!==null&&core?.exitCode!==undefined)throw Error('Core exited before submission');return false;},'native submission');
 const lines=(await readFile(join(game,'events.jsonl'),'utf8')).trim().split('\n').map(line=>JSON.parse(line));
 const submitted=lines.find(x=>x.id===eventId);assert(submitted?.uuid===fixture.alice&&submitted.type==='feedback','Actual Core envelope and synthetic owner');
 fixture.eventId=eventId;await atomic(join(game,'fixture.json'),fixture);startWorker();
 marker=eventMarker(eventId,'beta');evidence.synthetic_event_marker=marker;await pass(0,'Real native command wrote actual owned receipt/outbox envelope');
 await wait(async()=>Boolean(db!.getFeedbackIssueByEventId(eventId)),'standalone issue creation');
 issueNumber=db.getFeedbackIssueByEventId(eventId)!.issue_number;
 const issue=await api('/issues/'+issueNumber);assert(verifiedCanary(issue,id,issueNumber,marker),'GET must verify exact created synthetic issue');
 await atomic(join(game,'verified-issue.json'),{canaryId:id,eventId,number:issue.number,title:issue.title,body:issue.body});
 evidence.core_runtime=await json(join(game,'core-state.json'));evidence.issue_number=issueNumber;await pass(1,'Unchanged standalone worker created one GET-verified marked issue');
 await stop(worker);worker=undefined;
 assert((await json(join(game,'transport-counts.json'))).issuePosts===1,'One issue POST before restart');
 for(let i=0;i<5;i++)store.recordIssue({eventId:'paging-'+i,issueNumber:900000001+i,playerUuid:fixture.alice,playerName:'FixtureAlice',
  feedbackText:'LOCAL ONLY paging fixture '+i,now:Date.now()+i});
 for(let i=0;i<6;i++)await applyFeedbackUpdate(db,{updateId:'fixture-update-'+i,issueNumber,status:i%2?'needs_information':'being_investigated',
  operator:'fixture-controller',summary:'AUTOMATED fixture update '+i,nextAction:'AUTOMATED fixture answer requested'},undefined,'operator');
 await store.writeProjection(join(game,'feedback-status.json'));startWorker();
 await wait(async()=>(await json(join(game,'core-state.json'))).phase==='native-pages-verified','native ownership/history/paging');
 await wait(async()=>db!.readSequences(fixture.alice,eventId).length===7,'worker commits native read acknowledgements');
 assert(db.readSequences(fixture.bob,eventId).length===0,'Foreign identity must have no read marks');
 assert(readPipe()==='','No notices before actual Core simulated reconnect snapshot');
 assert(db.pendingDeliveries(fixture.alice).length>0,'Offline notices remain queued');
 await pass(3,'Native pages/foreign privileged commands and seven actual read acknowledgements verified');
 await atomic(join(game,'harness-state.json'),{phase:'reconnect'});
 let notice='';await wait(async()=>{notice+=readPipe();return notice.includes('tellraw FixtureAlice ');},'snapshot-driven real FIFO notice');
 assert(notice.includes('/feedback status'),'Notice contains real click component');await pass(2,'Core online snapshot and actual FIFO reconnect notice; no notice while offline');
 await atomic(join(game,'harness-state.json'),{phase:'notice-verified'});
 await wait(async()=>Boolean((await json(join(game,'comment-response-lost.json'))).schema),'accepted comment response loss');
 await stop(worker);worker=undefined;
 const events=(await readFile(join(game,'events.jsonl'),'utf8')).trim().split('\n').map(line=>JSON.parse(line));
 const reply=events.find(x=>x.type==='feedback_reply'&&x.payload.reportEventId===eventId);
 assert(reply?.uuid===fixture.alice,'Reply came from actual owned native command');
 assert(db.getKv('reply-creation:'+reply.id)==='posting','Interrupted response retains durable reconciliation state');
 startWorker();await wait(async()=>db!.getKv('reply-creation:'+reply.id)==='posted','reply reconciliation after process restart');
 const comments=await api('/issues/'+issueNumber+'/comments');
 const matching=comments.filter((c:any)=>typeof c.body==='string'&&c.body.endsWith(eventMarker('reply:'+reply.id,'beta')));
 assert(matching.length===1,'Exactly one GET-verified reply comment');evidence.comment_id=matching[0].id;
 await pass(4,'Native reply crossed standalone worker/client and returned through actual projection');
 await wait(async()=>(await json(join(game,'core-state.json'))).phase==='verified','native Core consumes answered projection');
 await wait(async()=>core!.exitCode!==null,'initial Core engine shutdown');assert(core!.exitCode===0,'Initial actual engine run must pass');
 const counts=await json(join(game,'transport-counts.json'));assert(counts.issuePosts===1&&counts.commentPosts===1,'Restart never repeats issue/comment POST');
 await pass(5,'Actual worker processes restarted with SQLite/cursor; lost accepted comment reconciled without POST duplication');
 await stop(worker);worker=undefined;startWorker();startCore('resume');
 await wait(async()=>(await json(join(game,'core-state.json'))).phase==='core-resumed','second native engine reload');
 await wait(async()=>core!.exitCode!==null,'resumed Core engine shutdown');assert(core!.exitCode===0,'Resumed actual engine must pass');
 const finalCounts=await json(join(game,'transport-counts.json'));assert(finalCounts.issuePosts===1&&finalCounts.commentPosts===1,'Native/worker restarts preserve transport dedupe');
 await pass(6,'Second actual Core JVM restores command/history/receipt/reply state; no duplicate transport');
}catch(e){error=e;evidence.error=String(e).replaceAll(token,'[redacted]');}
finally{
 let cleaned=true;let verifiedNumber:number|undefined;
 for(const child of [worker,core])try{await stop(child);}catch{cleaned=false;}
 try{
  if(issueNumber===undefined&&eventId)issueNumber=db?.getFeedbackIssueByEventId(eventId)?.issue_number;
  if(issueNumber!==undefined){
   const issue=await api('/issues/'+issueNumber);assert(verifiedCanary(issue,id,issueNumber,marker),'Cleanup refuses unverified issue');verifiedNumber=issueNumber;
   await api('/issues/'+issueNumber,'PATCH',{state:'closed'});
   assert((await api('/issues/'+issueNumber)).state==='closed','Verified canary issue must be closed');
  }
 }catch(e){cleaned=false;evidence.cleanup_error=String(e).replaceAll(token,'[redacted]');}
 const transport=await json(join(game,'transport-counts.json'));
 const disposition=cleanupDisposition(Math.max(transport.issuePosts??0,Number(existsSync(join(game,'issue-post-attempt.json')))),verifiedNumber);
 evidence.cleanup_disposition=disposition;
 if(disposition==='unresolved'){cleaned=false;evidence.cleanup_error='Issue POST attempted but exact external identity/cleanup unverified; inspect canary_id and synthetic_event_marker; no broad search/close/delete performed';}
 if(fifo!==undefined)closeSync(fifo);db?.close();
 if(http)await new Promise<void>(r=>http!.close(()=>r()));
 // Retain bounded failure logs locally for diagnosis; never credential env/DB artifacts.
 if(error){for(const name of ['worker.log','core-initial.log','core-resume.log'])try{
  const text=(await readFile(join(dir,name),'utf8')).replaceAll(token,'[redacted]');await writeFile(join(dirname(output),name),text.slice(-40000));
 }catch{}}
 await rm(dir,{recursive:true,force:true});
 if(!cleaned)results[7]={id:CASES[7]!,status:'failed',assertions:['External or process cleanup unresolved; see safe diagnostics']};
 if(error){const row=results.find(r=>r.status==='pending');if(row){row.status='failed';row.assertions=[String(error).replaceAll(token,'[redacted]')];}}
 if(cleaned)await pass(7,'Child/FIFO/temp state cleaned; only exact GET-verified synthetic issue closed, nothing deleted');
 evidence.cleanup_passed=cleaned;evidence.complete=!error&&cleaned&&results.every(row=>row.status==='passed');await save();
}
if(!evidence.complete){console.error('Automated fixture failed; see sanitized evidence');process.exitCode=1;}
else console.log('All 8 automated fixture cases passed; mode='+mode+'; no human acceptance recorded');
