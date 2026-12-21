globalThis.oyoOpenConnect = async () => {
  // Keep the in-memory ledger keys in the app when opening the account center.
  let other
  try {
    other = window.open('about:blank','_blank')
    if (other) other.opener = null
  } catch {}
  try {
    const response = await fetch('/connect/ready', {cache:'no-store',signal:AbortSignal.timeout(8000)})
    if (response.ok && response.headers.get('X-Oyo-Connect') === '1') {
      if (other && !other.closed) other.location.replace('/connect/')
      else location.assign('/connect/')
      return
    }
  } catch {}
  if(other && !other.closed) other.close()
  alert('خدمة OYO Connect غير متاحة على هذا الموقع حاليًا. تحقق من ربط الخادم والاتصال بالإنترنت.')
}

globalThis.oyoRedeem = async (code,done) => {
  if(code.startsWith('device|')){done(await deviceSecret(code).catch(()=>'error'));return}
  let value = ''
  if(code.startsWith('api|')){
    try {
      const r=await fetch('/connect/api',{method:'POST',credentials:'same-origin',cache:'no-store',redirect:'error',headers:{'Content-Type':'application/json'},body:code.slice(4),signal:AbortSignal.timeout(20000)})
      const body=await r.text(); if(body.length>8200000)throw Error('response too large')
      done(String(r.status)+'\n'+body)
    } catch { done('0\n{}') }
    return
  }
  try {
    const feed = code.startsWith('book-feed|')
    const result = await fetch(feed ? '/connect/book-feed' : code.includes('|') ? '/connect/sync' : '/connect/redeem', {
      method:'POST', credentials:'same-origin', cache:'no-store', redirect:'error',
      headers:{'Content-Type':'text/plain'}, body:feed ? code.slice('book-feed|'.length) : code, signal:AbortSignal.timeout(12000)
    })
    if (result.status === 401) value='expired'
    if (result.ok && result.headers.get('Content-Type')?.startsWith('text/plain')) value = await result.text()
  } catch {}
  done(value)
}

// Per-origin storage. Only ciphertext and a non-exportable device key persist.
async function deviceSecret(command) {
  const [,action,slot,...parts]=command.split('|')
  if(!['business','personal','owner'].includes(slot))throw Error()
  const db=await new Promise((ok,fail)=>{
    const r=indexedDB.open('oyo-device-links',1)
    r.onupgradeneeded=()=>r.result.createObjectStore('data')
    r.onsuccess=()=>ok(r.result);r.onerror=()=>fail(r.error)
  })
  try{
    const op=(method,...args)=>new Promise((ok,fail)=>{
      const t=db.transaction('data',method==='get'?'readonly':'readwrite')
      const r=t.objectStore('data')[method](...args)
      t.oncomplete=()=>ok(r.result);t.onabort=()=>fail(t.error)
    })
    const marker='oyo.locked'
    const data=new TextEncoder().encode(slot)
    if(action==='read'){
      const record=await op('get',slot)
      if(!record)return slot==='owner'&&localStorage.getItem(marker)?'error':'none'
      const {key,iv,body}=record
      return new TextDecoder().decode(await crypto.subtle.decrypt({name:'AES-GCM',iv,additionalData:data},key,body))
    }
    if(action==='forget'&&slot!=='owner'){await op('delete',slot);return 'ok'}
    if(action!=='save')throw Error()
    const key=await crypto.subtle.generateKey({name:'AES-GCM',length:256},false,['encrypt','decrypt'])
    const iv=crypto.getRandomValues(new Uint8Array(12))
    const body=await crypto.subtle.encrypt({name:'AES-GCM',iv,additionalData:data},key,new TextEncoder().encode(parts.join('|')))
    await op(slot==='owner'?'add':'put',{key,iv,body},slot)
    if(slot==='owner')localStorage.setItem(marker,'1')
    return 'ok'
  }finally{db.close()}
}

