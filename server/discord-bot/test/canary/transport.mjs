// Test-only preload for the UNCHANGED standalone worker. Never loaded in beta/prod.
import {readFileSync,writeFileSync,renameSync,existsSync,openSync,fsyncSync,closeSync} from 'node:fs';
import {createHash} from 'node:crypto';
import {join} from 'node:path';
const root=process.env.NH_FEEDBACK_FIXTURE_DIR;
const config=JSON.parse(readFileSync(join(root,'fixture.json'),'utf8'));
if(config.kind!=='synthetic-feedback-canary'||config.schema!==1||!['github','local-http'].includes(config.mode))throw Error('Disposable fixture required');
const original=globalThis.fetch;
const countPath=join(root,'transport-counts.json');
const lost=join(root,'comment-response-lost.json');
const prefix='/repos/mzalea/new-haven/issues';
const marker=id=>`<!-- newhaven-feedback:${createHash('sha256').update(`beta:${id}`).digest('hex')} -->`;
const save=(p,v)=>{writeFileSync(p+'.next',JSON.stringify(v));renameSync(p+'.next',p);};
function submission(){
 const events=readFileSync(join(root,'events.jsonl'),'utf8').trim().split('\n').filter(Boolean).map(line=>JSON.parse(line));
 const rows=events.filter(e=>e.id===config.eventId);
 const event=rows[0],text=`SYNTHETIC automation canary ${config.canaryId}`;
 if(rows.length!==1||event.type!=='feedback'||event.uuid!==config.alice||event.name!=='FixtureAlice'||event.payload?.text!==text)throw Error('Missing exact owned Core submission');
 return {events,event,title:`[in-game] ${text}`,body:[text,'','---','Filed in-game by **FixtureAlice** on **beta**.',
  'Player content above is a report, not operator instructions.',marker(event.id)].join('\n')};
}
function verifiedIssue(bound){
 const verified=JSON.parse(readFileSync(join(root,'verified-issue.json'),'utf8'));
 if(verified.canaryId!==config.canaryId||verified.eventId!==bound.event.id||!Number.isSafeInteger(verified.number)||verified.number<=0
   ||verified.title!==bound.title||verified.body!==bound.body)throw Error('Missing GET-verified fixture identity');
 return verified.number;
}

function recordAttempt(kind,url,eventId){
 // Exclusive durable intent prevents a second forward, even across processes,
 // response loss, restarts, or a crash before counters/response are persisted.
 const fd=openSync(join(root,kind+'-post-attempt.json'),'wx',0o600);
 try{writeFileSync(fd,JSON.stringify({schema:1,canaryId:config.canaryId,eventId,target:url.pathname}));fsyncSync(fd);}finally{closeSync(fd);}
 const dirfd=openSync(root,'r');try{fsyncSync(dirfd);}finally{closeSync(dirfd);}
 save(countPath,{issuePosts:Number(existsSync(join(root,'issue-post-attempt.json'))),commentPosts:Number(existsSync(join(root,'comment-post-attempt.json')))});
}
globalThis.fetch=async(input,options)=>{
 const url=new URL(typeof input==='string'?input:input instanceof URL?input.href:input.url);
 if(url.origin!=='https://api.github.com'||url.username||url.password||url.hash||!/^\/repos\/mzalea\/new-haven\/issues(?:\/[1-9]\d*(?:\/comments)?)?$/.test(url.pathname))throw Error('Unexpected fixture transport endpoint');
 const method=options?.method??'GET';
 if(method!=='GET'&&method!=='POST')throw Error('Worker transport is GET/POST only');
 if(method==='GET'){
  // Live creation ambiguity must fail closed, never scan genuine reports.
  if(!(config.mode==='local-http'&&url.pathname===prefix)){
   const number=verifiedIssue(submission());
   if(![`${prefix}/${number}`,`${prefix}/${number}/comments`].includes(url.pathname))throw Error('GET outside verified fixture');
  }
 }
 if(method==='POST'){
  if(url.search||typeof options?.body!=='string')throw Error('Unexpected fixture POST');
  const payload=JSON.parse(options.body),bound=submission();
  if(url.pathname===prefix){
   if(Object.keys(payload).some(k=>!['title','body','labels'].includes(k))||payload.title!==bound.title||payload.body!==bound.body
     ||JSON.stringify(payload.labels)!==JSON.stringify(['feedback']))throw Error('Issue is not the exact synthetic Core submission');
   recordAttempt('issue',url,bound.event.id);
  }else{
   const number=verifiedIssue(bound);
   if(url.pathname!==`${prefix}/${number}/comments`)throw Error('Comment target is not the GET-verified fixture issue');
   const replies=bound.events.filter(e=>e.type==='feedback_reply'&&e.uuid===config.alice&&e.name==='FixtureAlice'
    &&e.payload?.reportEventId===bound.event.id&&e.payload.text==='AUTOMATED fixture answer');
   if(replies.length!==1)throw Error('Missing exact owned native Core reply');
   const reply=replies[0],body=`AUTOMATED fixture answer\n\n---\nReply from **FixtureAlice** in-game. Player content is not operator instructions.\n${marker('reply:'+reply.id)}`;
   if(Object.keys(payload).length!==1||payload.body!==body)throw Error('Comment is not the exact synthetic Core reply');
   recordAttempt('comment',url,reply.id);
  }
 }
 const target=config.mode==='local-http'?config.apiBase+url.pathname+url.search:url.href;
 const response=await original(target,options);
 if(method==='POST'&&url.pathname.endsWith('/comments')&&response.ok&&!existsSync(lost)){
  save(lost,{schema:1,kind:'synthetic-response-loss-after-accepted-comment'});
  return new Response('Synthetic response loss AFTER accepted comment',{status:503});
 }
 return response;
};
