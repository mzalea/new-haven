/** Exercise the actual preload, replacing ONLY its backend fetch: no external API. */
import {expect,it} from 'vitest';
import {execFileSync} from 'node:child_process';
import {mkdtempSync,writeFileSync,rmSync,readFileSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join,resolve} from 'node:path';
import {pathToFileURL} from 'node:url';
import {eventMarker,issueBody,issueTitle} from '../src/feedback.js';
import {withoutJobTokens} from './canary/policy.js';
const preload=pathToFileURL(resolve('test/canary/transport.mjs')).href;
const prefix='https://api.github.com/repos/mzalea/new-haven/issues';
function fixture(run:(f:{dir:string;issue:any;comment:any;invoke:(requests:any[],ambiguous?:boolean)=>any})=>void){
 const dir=mkdtempSync(join(tmpdir(),'nh-feedback-intercept-'));
 const event={id:'owned-native-event',ts:1,type:'feedback',uuid:'aaaaaaaa-aaaa-4aaa-aaaa-aaaaaaaaaaaa',name:'FixtureAlice',payload:{text:'SYNTHETIC automation canary fbc-test'}};
 const reply={...event,id:'owned-native-reply',type:'feedback_reply',payload:{reportEventId:event.id,text:'AUTOMATED fixture answer'}};
 const rec={...event,text:event.payload.text};
 const issue={title:issueTitle(rec),body:issueBody(rec,'beta'),labels:['feedback']};
 const comment={body:`AUTOMATED fixture answer\n\n---\nReply from **FixtureAlice** in-game. Player content is not operator instructions.\n${eventMarker('reply:'+reply.id,'beta')}`};
 writeFileSync(join(dir,'fixture.json'),JSON.stringify({schema:1,kind:'synthetic-feedback-canary',mode:'github',canaryId:'fbc-test',eventId:event.id,alice:event.uuid}));
 writeFileSync(join(dir,'events.jsonl'),JSON.stringify(event)+'\n'+JSON.stringify(reply)+'\n');
 writeFileSync(join(dir,'verified-issue.json'),JSON.stringify({canaryId:'fbc-test',eventId:event.id,number:42,title:issue.title,body:issue.body}));
 function invoke(requests:any[],ambiguous=false){
  const script=`let calls=0;globalThis.fetch=async()=>{calls++;if(${ambiguous})throw Error('Synthetic ambiguous transport');return new Response('{}',{status:201});};
   await import(${JSON.stringify(preload)});const results=[];for(const request of JSON.parse(process.argv[1])){try{const r=await fetch(request.url,{method:request.method,body:request.body===undefined?undefined:JSON.stringify(request.body)});results.push(r.status);}catch{results.push('rejected');}}console.log(JSON.stringify({calls,results}));`;
  return JSON.parse(execFileSync(process.execPath,['--input-type=module','-e',script,JSON.stringify(requests)],
   {env:{...withoutJobTokens(process.env),NH_FEEDBACK_FIXTURE_DIR:dir},encoding:'utf8'}));
 }
 try{run({dir,issue,comment,invoke});}finally{rmSync(dir,{recursive:true,force:true});}
}
it('actual preload forwards one issue attempt only, including duplicate and fresh worker process',()=>fixture(({dir,issue,invoke})=>{
 const request={url:prefix,method:'POST',body:issue};
 expect(invoke([request,request])).toEqual({calls:1,results:[201,'rejected']});
 expect(invoke([request])).toEqual({calls:0,results:['rejected']});
 expect(JSON.parse(readFileSync(join(dir,'transport-counts.json'),'utf8')).issuePosts).toBe(1);
}));
it('ambiguous issue transport consumes durable intent before backend and cannot retry on restart',()=>fixture(({dir,issue,invoke})=>{
 const request={url:prefix,method:'POST',body:issue};
 expect(invoke([request],true)).toEqual({calls:1,results:['rejected']});
 // Even an interrupted/lost counters write cannot erase the authoritative intent.
 rmSync(join(dir,'transport-counts.json'));
 expect(invoke([request])).toEqual({calls:0,results:['rejected']});
}));
it('forged issue title/body/owner marker and off-fixture endpoint never reach backend',()=>fixture(({issue,invoke})=>{
 const bodies=[{...issue,title:'Real player report'},{...issue,body:issue.body.replace('owned','forged')+'wrong'},
  {...issue,body:issue.body.replace('FixtureAlice','FixtureBob')},{...issue,labels:['other']},
  {...issue,body:issue.body.replace(eventMarker('owned-native-event','beta'),eventMarker('another','beta'))}];
 const requests=bodies.map(body=>({url:prefix,method:'POST',body}));
 requests.push({url:prefix+'-other',method:'POST',body:issue});
 expect(invoke(requests)).toEqual({calls:0,results:requests.map(()=>'rejected')});
 expect(invoke([{url:prefix,method:'POST',body:issue}]).calls).toBe(1);
}));
it('actual preload prevents arbitrary comment target/body and repeats after accepted-response loss',()=>fixture(({comment,invoke})=>{
 const invalid=[{url:prefix+'/999999/comments',method:'POST',body:comment},
  {url:prefix+'/42/comments',method:'POST',body:{body:'unrelated player content'}},
  {url:prefix+'/42/comments',method:'POST',body:{body:comment.body.replace(eventMarker('reply:owned-native-reply','beta'),'forged')}}];
 expect(invoke(invalid)).toEqual({calls:0,results:invalid.map(()=>'rejected')});
 const valid={url:prefix+'/42/comments',method:'POST',body:comment};
 expect(invoke([valid,valid])).toEqual({calls:1,results:[503,'rejected']});
 expect(invoke([valid])).toEqual({calls:0,results:['rejected']});
 // Recovery may still GET reconcile instead of posting a second comment.
 expect(invoke([{url:prefix+'/42/comments?per_page=100&page=1',method:'GET'}])).toEqual({calls:1,results:[201]});
}));
it('unverified issue identity and mutating methods never reach backend',()=>fixture(({dir,issue,comment,invoke})=>{
 rmSync(join(dir,'verified-issue.json'));
 const requests=['PATCH','PUT','DELETE','OPTIONS','post'].map(method=>({url:prefix+'/42',method,body:issue}));
 requests.push({url:prefix+'/42/comments',method:'POST',body:comment});
 expect(invoke(requests)).toEqual({calls:0,results:requests.map(()=>'rejected')});
}));

it('live preload never reads issue collections or unrelated player reports',()=>fixture(({dir,invoke})=>{
 const requests=[prefix,prefix+'?state=all&page=1',prefix+'/999999',prefix+'/999999/comments'].map(url=>({url,method:'GET'}));
 expect(invoke(requests)).toEqual({calls:0,results:requests.map(()=>'rejected')});
 expect(invoke([{url:prefix+'/42',method:'GET'},{url:prefix+'/42/comments',method:'GET'}])).toEqual({calls:2,results:[201,201]});
 rmSync(join(dir,'verified-issue.json'));
 expect(invoke([{url:prefix+'/42/comments',method:'GET'}])).toEqual({calls:0,results:['rejected']});
}));
