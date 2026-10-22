// Test-only preload for the UNCHANGED standalone worker. Never loaded in beta/prod.
import {readFileSync,writeFileSync,renameSync,existsSync} from 'node:fs';
import {join} from 'node:path';
const root=process.env.NH_FEEDBACK_FIXTURE_DIR;
const config=JSON.parse(readFileSync(join(root,'fixture.json'),'utf8'));
if(config.kind!=='synthetic-feedback-canary'||config.schema!==1)throw Error('Disposable fixture required');
const original=globalThis.fetch;
const countPath=join(root,'transport-counts.json');
const lost=join(root,'comment-response-lost.json');
const save=(p,v)=>{writeFileSync(p+'.next',JSON.stringify(v));renameSync(p+'.next',p);};
globalThis.fetch=async(input,options)=>{
 const url=new URL(typeof input==='string'?input:input instanceof URL?input.href:input.url);
 if(url.origin!=='https://api.github.com'||!url.pathname.startsWith('/repos/mzalea/new-haven/issues'))throw Error('Unexpected fixture transport endpoint');
 const method=options?.method??'GET';
 const counts=existsSync(countPath)?JSON.parse(readFileSync(countPath,'utf8')):{issuePosts:0,commentPosts:0};
 if(method==='POST'){
  if(url.pathname.endsWith('/comments'))counts.commentPosts++;else if(url.pathname.endsWith('/issues'))counts.issuePosts++;else throw Error('Unexpected POST');
  save(countPath,counts);
 }
 const target=config.mode==='local-http'?config.apiBase+url.pathname+url.search:url.href;
 const response=await original(target,options);
 if(method==='POST'&&url.pathname.endsWith('/comments')&&response.ok&&!existsSync(lost)){
  save(lost,{schema:1,kind:'synthetic-response-loss-after-accepted-comment'});
  return new Response('Synthetic response loss AFTER accepted comment',{status:503});
 }
 return response;
};
