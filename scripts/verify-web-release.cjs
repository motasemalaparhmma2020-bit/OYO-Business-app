// Read-only verification after deployment. No accounts or user data.
const assert=require('node:assert/strict');
const origin=process.argv[2]||'https://oyo-business-app.yemenpack.com';
const expected=process.argv[3];
async function get(path,method='GET'){const r=await fetch(new URL(path,origin),{method,cache:'no-store',signal:AbortSignal.timeout(30000)});assert.ok(r.ok,path+' '+r.status);return r;}
(async()=>{
 const version=(await (await get('/version.txt')).text()).trim();
 assert.match(version,/^[a-f0-9]{40}$/);if(expected)assert.equal(version,expected);
 const manifest=await (await get('/release.json')).json();assert.equal(manifest.commit,version);
 const index=await (await get('/')).text();assert.ok(index.includes('/release/'+manifest.release+'/'));
 const items=manifest.assets.filter(x=>x.url.endsWith('.wasm'));
 assert.ok(items.length>0);
 for(const item of items){const response=await get(item.url,'HEAD');const cache=response.headers.get('cache-control')||'';
 assert.match(cache,/immutable/i);assert.match(cache,/max-age=31536000/);assert.doesNotMatch(cache,/no-cache|no-store/i);
 assert.match(response.headers.get('content-type')||'',/application\/wasm/i);
 console.log(JSON.stringify({url:item.url,cache,edge:response.headers.get('cf-cache-status')}));}
 await get('/favicon.ico','HEAD');await get('/sw.js','HEAD');console.log('PASS',version);
})().catch(e=>{console.error(e.message);process.exitCode=1;});
