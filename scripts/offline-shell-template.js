/* Generated release constants precede this code. No customer data is cached here. */
const CACHE='oyo-shell-'+BUILD_COMMIT+'-'+RELEASE;
const ROOT=self.location.origin;
const INDEX=ROOT+'/index.html';
const META=ROOT+'/_oyo_internal_cache_manifest';
const PATHS=new Map(PRECACHE.map(item=>[new URL(item.url,ROOT).href,item.hash]));
async function oldCaches(){return (await caches.keys()).filter(k=>k.startsWith('oyo-shell-')&&k!==CACHE);}
async function reuse(cache, url, digest, old){
  // Only reuse binary files. Their bytes are identical; script resolution cannot inherit an old URL.
  if(!/\.(wasm|woff2?|ttf|otf|png|webp|jpg|jpeg|ico)$/i.test(new URL(url).pathname))return false;
  for(const {store,manifest} of old){
    const source=manifest.find(item=>item.hash===digest);
    if(!source)continue;
    const response=await store.match(new URL(source.url,ROOT).href);
    if(!response||!response.ok)continue;
    const headers=new Headers(response.headers);headers.delete('content-encoding');headers.delete('content-length');
    await cache.put(url,new Response(response.body,{status:200,headers}));return true;
  }
  return false;
}
self.addEventListener('install',event=>event.waitUntil((async()=>{
  const cache=await caches.open(CACHE);
  try{
    const index=await fetch(ROOT+'/',{cache:'no-store'});
    if(!index.ok||!(await index.clone().text()).includes('name="oyo-build" content="'+BUILD_COMMIT+'"'))throw Error('Deployment changed during install');
    await cache.put(INDEX,index);
    const old=[];
    for(const key of (await oldCaches()).reverse()){
      const store=await caches.open(key);const record=await store.match(META);
      if(record){try{old.push({store,manifest:await record.json()});}catch(_){}}
    }
    // Two bounded streams, immutable HTTP cache is allowed (no reload of all Wasm).
    const entries=Array.from(PATHS);let cursor=0;
    async function fill(){while(cursor<entries.length){
      const [url,digest]=entries[cursor++];
      if(await reuse(cache,url,digest,old))continue;
      const response=await fetch(url,{cache:'default'});
      if(!response.ok)throw Error('Asset unavailable: '+new URL(url).pathname);
      await cache.put(url,response);
    }}
    const results=await Promise.allSettled([fill(),fill()]);
    const failure=results.find(r=>r.status==='rejected');if(failure)throw failure.reason;
    await cache.put(META,new Response(JSON.stringify(PRECACHE),{headers:{'content-type':'application/json'}}));
  }catch(error){await caches.delete(CACHE);throw error;}
})()));
self.addEventListener('message',event=>{if(event.data?.type==='SKIP_WAITING')event.waitUntil(self.skipWaiting());});
self.addEventListener('activate',event=>event.waitUntil((async()=>{
  // Retain the two immediately preceding shells for tabs still running an old version.
  const old=await oldCaches();for(const key of old.slice(0,Math.max(0,old.length-2)))await caches.delete(key);
  await self.clients.claim();
})()));
self.addEventListener('fetch',event=>{
  const request=event.request;const url=new URL(request.url);
  if(request.method!=='GET'||url.origin!==ROOT)return;
  if(request.mode==='navigate'&&(url.pathname==='/'||url.pathname==='/index.html')){
    // Keep the active shell consistent with its assets, even while an update is installing.
    event.respondWith((async()=>{const cache=await caches.open(CACHE);return (await cache.match(INDEX))||fetch(request);})());
  }else if(PATHS.has(url.href)){
    event.respondWith((async()=>{const cache=await caches.open(CACHE);return (await cache.match(request))||fetch(request);})());
  }else if(url.pathname.startsWith('/release/')){
    // Old tabs may still request the exact old content-addressed URL.
    event.respondWith((async()=>{for(const key of (await oldCaches()).reverse()){const response=await (await caches.open(key)).match(request);if(response)return response;}return fetch(request);})());
  }
  // Do not intercept version.txt, API requests or unrelated navigations.
});
