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



// Local document picker and preview: no navigation to the old Connect site, no upload
// before the user sends the document. The image is bounded and normalized to JPEG.
globalThis.oyoPickProof = done => {
  const input=document.createElement('input')
  input.type='file';input.accept='image/*';input.style.display='none'
  document.body.append(input)
  let finished=false
  const finish=value=>{if(finished)return;finished=true;input.remove();done(value)}
  input.addEventListener('cancel',()=>finish(''),{once:true})
  input.addEventListener('change',async()=>{
    const file=input.files?.[0]
    if(!file||file.size>20*1024*1024){finish('');return}
    let image
    try{
      image=await createImageBitmap(file)
      const scale=Math.min(1,1600/Math.max(image.width,image.height))
      const canvas=document.createElement('canvas')
      canvas.width=Math.max(1,Math.round(image.width*scale));canvas.height=Math.max(1,Math.round(image.height*scale))
      const ctx=canvas.getContext('2d');ctx.fillStyle='#fff';ctx.fillRect(0,0,canvas.width,canvas.height)
      ctx.drawImage(image,0,0,canvas.width,canvas.height)
      for(const quality of [.9,.75,.6,.45]){
        const data=canvas.toDataURL('image/jpeg',quality)
        if(data.length<=1133400){finish(data);return}
      }
      finish('')
    }catch{finish('')}finally{image?.close()}
  },{once:true})
  try{input.click()}catch{finish('')}
}

globalThis.oyoPickProductImage = done => {
  const input=document.createElement('input')
  input.type='file';input.accept='image/*';input.capture='environment';input.style.display='none'
  document.body.append(input)
  let finished=false
  const finish=value=>{if(finished)return;finished=true;input.remove();done(value)}
  input.addEventListener('cancel',()=>finish(''),{once:true})
  input.addEventListener('change',async()=>{
    const file=input.files?.[0]
    if(!file||file.size>20*1024*1024){finish('');return}
    let image
    try{
      image=await createImageBitmap(file)
      const scale=Math.min(1,900/Math.max(image.width,image.height))
      const canvas=document.createElement('canvas')
      canvas.width=Math.max(1,Math.round(image.width*scale));canvas.height=Math.max(1,Math.round(image.height*scale))
      const ctx=canvas.getContext('2d');ctx.fillStyle='#fff';ctx.fillRect(0,0,canvas.width,canvas.height)
      ctx.drawImage(image,0,0,canvas.width,canvas.height)
      for(const quality of [.82,.68,.54,.42]){
        const data=canvas.toDataURL('image/jpeg',quality)
        if(data.length<=320000){finish(data);return}
      }
      finish('')
    }catch{finish('')}finally{image?.close()}
  },{once:true})
  try{input.click()}catch{finish('')}
}

globalThis.oyoViewProof = (data,done) => {
  if(typeof data!=='string'||data.length>2800000||!/^data:image\/jpeg;base64,[A-Za-z0-9+/]+=*$/.test(data)){done('no');return}
  const dialog=document.createElement('dialog')
  dialog.dir='rtl'
  Object.assign(dialog.style,{maxWidth:'min(94vw,560px)',maxHeight:'90vh',border:'0',borderRadius:'18px',padding:'16px'})
  const title=document.createElement('h3');title.textContent='صورة الإثبات'
  const img=document.createElement('img');img.alt='صورة الإثبات';Object.assign(img.style,{width:'100%',maxHeight:'65vh',objectFit:'contain'})
  const row=document.createElement('div');Object.assign(row.style,{display:'flex',gap:'10px',marginTop:'12px'})
  const verify=document.createElement('button');verify.textContent='راجعت الصورة';verify.disabled=true
  const cancel=document.createElement('button');cancel.textContent='إغلاق'
  for(const b of [verify,cancel])Object.assign(b.style,{padding:'12px',borderRadius:'10px',border:'1px solid #1677ff',background:'#fff',color:'#145dbd'})
  let finished=false
  const close=ok=>{if(finished)return;finished=true;dialog.close();dialog.remove();done(ok?'yes':'no')}
  verify.onclick=()=>close(true);cancel.onclick=()=>close(false)
  img.onload=()=>{verify.disabled=false};img.onerror=()=>{title.textContent='تعذر فتح الصورة'}
  dialog.addEventListener('cancel',e=>{e.preventDefault();close(false)})
  row.append(verify,cancel);dialog.append(title,img,row);document.body.append(dialog)
  try{dialog.showModal();img.src=data}catch{close(false)}
}

globalThis.oyoDocument = (mode,title,body) => {
  const name=String(title).slice(0,160),content=String(body).slice(0,40000)
  if(mode==='share'){
    const text='OYO Business OS\n'+name+'\n'+content
    const download=()=>{
      const url=URL.createObjectURL(new Blob([text],{type:'text/plain;charset=utf-8'}))
      const a=document.createElement('a');a.href=url;a.download='oyo-document.txt';a.click();setTimeout(()=>URL.revokeObjectURL(url),1000)
    }
    if(navigator.share)navigator.share({title:name,text}).catch(e=>{if(e.name!=='AbortError')download()})
    else download()
    return
  }
  const frame=document.createElement('iframe')
  Object.assign(frame.style,{position:'fixed',width:'1px',height:'1px',opacity:'0',pointerEvents:'none'})
  document.body.append(frame)
  const doc=frame.contentDocument
  doc.documentElement.dir='rtl';doc.documentElement.lang='ar'
  const style=doc.createElement('style');style.textContent='@page{size:A4;margin:16mm}body{font:14px Arial,sans-serif;color:#172334}h1{font-size:20px}pre{white-space:pre-wrap;font:inherit;line-height:1.7;overflow-wrap:anywhere}'
  doc.head.append(style)
  const brand=doc.createElement('div');brand.textContent='OYO Business OS'
  const heading=doc.createElement('h1');heading.textContent=name
  const pre=doc.createElement('pre');pre.textContent=content
  doc.body.append(brand,heading,pre)
  const win=frame.contentWindow
  win.addEventListener('afterprint',()=>frame.remove(),{once:true})
  win.focus();win.print()
  setTimeout(()=>frame.remove(),60000)
}
