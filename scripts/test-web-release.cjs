const assert=require('node:assert/strict');
const {execFileSync}=require('node:child_process');
const fs=require('node:fs');const os=require('node:os');const path=require('node:path');
const crypto=require('node:crypto');const vm=require('node:vm');
const scripts=__dirname;
const temp=fs.mkdtempSync(path.join(os.tmpdir(),'oyo-release-test-'));
const sha='a'.repeat(40),sha2='b'.repeat(40);
const results=[];
function fixture(dir,commit,js='example'){
 fs.mkdirSync(dir,{recursive:true});
 fs.writeFileSync(path.join(dir,'index.html'),'<html><head></head><body><script src="webApp.js"></script></body></html>');
 fs.writeFileSync(path.join(dir,'webApp.js'),js);fs.writeFileSync(path.join(dir,'styles.css'),'body{}');
 fs.writeFileSync(path.join(dir,'skiko.wasm'),Buffer.from([0,97,115,109,1,0,0,0]));
 fs.mkdirSync(path.join(dir,'composeResources','font'),{recursive:true});fs.writeFileSync(path.join(dir,'composeResources/font/example.ttf'),'font');
 execFileSync(process.execPath,[path.join(scripts,'generate-offline-shell.cjs'),dir,commit,path.join(scripts,'offline-shell-template.js')]);
 return JSON.parse(fs.readFileSync(path.join(dir,'release.json'),'utf8'));
}
const root='https://oyo.test';
const cacheData=new Map();
const caches={keys:async()=>[...cacheData.keys()],delete:async k=>cacheData.delete(k),open:async k=>{
 if(!cacheData.has(k))cacheData.set(k,new Map());const m=cacheData.get(k);
 const key=r=>typeof r==='string'?r:r.url;
 return {put:async(r,v)=>m.set(key(r),v.clone()),match:async r=>m.get(key(r))?.clone()};
}};
let deployment,fetches=[],offline=false,claimed=false,skipped=false;
function worker(dir){
 const listeners={};
 const sandbox={URL,Request,Response,Headers,caches,console,fetch:async (url,options)=>{
  url=typeof url==='string'?url:url.url;fetches.push({url,cache:options?.cache});if(offline)throw Error('offline');
  const pathname=new URL(url).pathname;const name=pathname==='/'?'index.html':pathname.slice(1);
  const file=path.join(deployment,name);if(!fs.existsSync(file))return new Response('404',{status:404});
  return new Response(fs.readFileSync(file),{headers:{'content-type':name.endsWith('.wasm')?'application/wasm':'text/plain'}});
 },self:{location:{origin:root},addEventListener:(name,fn)=>listeners[name]=fn,clients:{claim:async()=>{claimed=true;}},skipWaiting:async()=>{skipped=true;}}};
 vm.runInNewContext(fs.readFileSync(path.join(dir,'sw.js'),'utf8'),sandbox);
 return {event:async(name,data={})=>{let p;listeners[name]({...data,waitUntil:v=>p=v,respondWith:v=>p=v});return p;}};
}
(async()=>{try{
 const a=path.join(temp,'a'),b=path.join(temp,'b'),c=path.join(temp,'c');const first=fixture(a,sha),same=fixture(b,sha2),next=fixture(c,sha2,'modified');
 assert.equal(first.release,same.release);assert.notEqual(first.release,next.release);results.push('Content fingerprint stable for unchanged assets, changes when JS changes');
 const index=fs.readFileSync(path.join(a,'index.html'),'utf8'),headers=fs.readFileSync(path.join(a,'_headers'),'utf8');
 assert.ok(index.includes('/release/'+first.release+'/'));assert.ok(index.includes(sha));assert.match(headers,/\/release\/\*\n  Cache-Control: public, max-age=31536000, immutable/);assert.doesNotMatch(headers,/\/\*\n  Cache-Control: no-cache/);results.push('Versioned asset paths and distinct cache headers');
 for(const item of first.assets){const bytes=fs.readFileSync(path.join(a,item.url.slice(1)));assert.equal(crypto.createHash('sha256').update(bytes).digest('hex'),item.hash);}
 results.push('All packaged files match manifest byte hashes');
 deployment=a;const w=worker(a);await w.event('install');await w.event('activate');assert.ok(claimed);assert.ok(fetches.every(x=>x.cache!=='reload'));results.push('Install does not force reload of assets');
 offline=true;fetches=[];const wasm=first.assets.find(x=>x.url.endsWith('.wasm')).url;
 const response=await w.event('fetch',{request:{method:'GET',url:root+wasm,mode:'cors'}});assert.equal(response.status,200);assert.equal(fetches.length,0);
 const html=await w.event('fetch',{request:{method:'GET',url:root+'/',mode:'navigate'}});assert.match(await html.text(),new RegExp(sha));
 assert.equal(await w.event('fetch',{request:{method:'GET',url:root+'/version.txt',mode:'navigate'}}),undefined);results.push('Offline shell and Wasm served from cache; version.txt bypasses worker');
 offline=false;deployment=c;fetches=[];const n=worker(c);await n.event('install');assert.ok(!fetches.some(x=>x.url.endsWith('.wasm')));await n.event('message',{data:{type:'SKIP_WAITING'}});assert.ok(skipped);await n.event('activate');results.push('New release reuses unchanged Wasm and waits for explicit update message');
 offline=true;const old=await n.event('fetch',{request:{method:'GET',url:root+wasm,mode:'cors'}});assert.equal(old.status,200);results.push('Previous version asset remains available to old tab');
 offline=false;deployment=a;const wrong=worker(c);await assert.rejects(wrong.event('install'),/Deployment changed/);results.push('Mismatched deployment rejected during precache');
 console.log(JSON.stringify({passed:results.length,checks:results},null,2));
 }finally{fs.rmSync(temp,{recursive:true,force:true});}})().catch(e=>{console.error(e);process.exitCode=1;});
