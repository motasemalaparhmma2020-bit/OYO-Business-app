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
      // OYO-IMG-01: one square, centred crop at 800×800 (same as the product card), stepped down
      // only when the encoded photo is still heavier than about 150 KB.
      const side=Math.min(image.width,image.height)
      const sx=(image.width-side)/2, sy=(image.height-side)/2
      for(const dim of [800,640,480]){
        const canvas=document.createElement('canvas');canvas.width=dim;canvas.height=dim
        const ctx=canvas.getContext('2d');ctx.fillStyle='#fff';ctx.fillRect(0,0,dim,dim)
        ctx.drawImage(image,sx,sy,side,side,0,0,dim,dim)
        for(const quality of [.82,.72,.62,.52]){
          const data=canvas.toDataURL('image/jpeg',quality)
          if(data.length<=200000){finish(data);return}
        }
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

// OYO-VCH-07: receipt photo for a voucher — opens the gallery (no forced camera), keeps it small.
globalThis.oyoPickReceiptImage = done => {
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
      const scale=Math.min(1,760/Math.max(image.width,image.height))
      const canvas=document.createElement('canvas')
      canvas.width=Math.max(1,Math.round(image.width*scale));canvas.height=Math.max(1,Math.round(image.height*scale))
      const ctx=canvas.getContext('2d');ctx.fillStyle='#fff';ctx.fillRect(0,0,canvas.width,canvas.height)
      ctx.drawImage(image,0,0,canvas.width,canvas.height)
      for(const quality of [.78,.66,.54,.42]){
        const data=canvas.toDataURL('image/jpeg',quality)
        if(data.length<=220000){finish(data);return}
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

// OYO-SHARE-02: bilingual document PNG (WhatsApp) + A4 PDF/print + SMS deep link (no API, no SEND_SMS).
globalThis.oyoShareDocCard = (mode, phone, message, cardJson) => {
  const digits = String(phone || '').replace(/[^0-9]/g, '')
  const cleanPhone = digits.length === 9 && digits.startsWith('7') ? '967' + digits : digits.length === 10 && digits.startsWith('07') ? '967' + digits.slice(1) : digits
  const text = String(message || '')
  if (mode === 'sms') {
    const uri = (cleanPhone ? 'sms:+' + cleanPhone : 'sms:') + '?body=' + encodeURIComponent(text)
    window.open(uri, '_self')
    return
  }
  let card = {}
  try { card = JSON.parse(String(cardJson || '{}')) } catch {}
  const rows = Array.isArray(card.rows) ? card.rows : []
  const esc = v => String(v || '').replace(/[&<>"']/g, ch => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[ch]))

  if (mode === 'whatsapp') {
    const W = 900, pad = 34, inner = W - pad * 2
    const canvas = document.createElement('canvas')
    canvas.width = W; canvas.height = Math.max(460, 320 + rows.length * 52)
    const ctx = canvas.getContext('2d')
    ctx.fillStyle = '#fff'; ctx.fillRect(0, 0, canvas.width, canvas.height)
    ctx.strokeStyle = '#1f2937'; ctx.lineWidth = 2
    // Header box
    ctx.strokeRect(pad, pad, inner, 108)
    ctx.fillStyle = '#1677ff'; ctx.font = 'bold 34px sans-serif'; ctx.textAlign = 'center'
    ctx.fillText(String(card.logoText || 'OYO').slice(0, 6), W / 2, pad + 64)
    ctx.fillStyle = '#111827'; ctx.font = 'bold 17px sans-serif'; ctx.textAlign = 'right'
    ctx.fillText(String(card.nameAr || ''), W - pad - 12, pad + 32)
    ctx.font = '14px sans-serif'
    ctx.fillText(String(card.addressAr || '').slice(0, 44), W - pad - 12, pad + 58)
    ctx.fillText(String(card.phones || '').slice(0, 44), W - pad - 12, pad + 84)
    ctx.textAlign = 'left'; ctx.font = 'bold 16px sans-serif'
    ctx.fillText(String(card.nameEn || ''), pad + 12, pad + 32)
    ctx.font = '13px sans-serif'
    ctx.fillText(String(card.addressEn || '').slice(0, 44), pad + 12, pad + 58)
    ctx.fillText(String(card.phones || '').slice(0, 44), pad + 12, pad + 84)
    // Metadata row
    let y = pad + 138
    ctx.font = 'bold 20px sans-serif'; ctx.textAlign = 'center'; ctx.fillText(String(card.docType || ''), W / 2, y + 18)
    ctx.font = 'bold 15px sans-serif'; ctx.textAlign = 'right'
    ctx.fillText('رقم المستند: ' + String(card.number || ''), W - pad, y)
    ctx.fillText(String(card.accountHeader || ''), W - pad, y + 26)
    ctx.textAlign = 'left'
    ctx.fillText('التاريخ: ' + String(card.date || ''), pad, y)
    ctx.fillText('المبلغ: ' + String(card.totalAmountText || ''), pad, y + 26)
    // 4-column table
    y += 50
    const cols = [inner * 0.14, inner * 0.22, inner * 0.36, inner * 0.28]
    const xs = [pad, pad + cols[0], pad + cols[0] + cols[1], pad + cols[0] + cols[1] + cols[2], W - pad]
    ctx.fillStyle = '#f1f5f9'; ctx.fillRect(pad, y, inner, 38)
    ctx.strokeRect(pad, y, inner, 38)
    for (let i = 1; i < 4; i++) { ctx.beginPath(); ctx.moveTo(xs[i], y); ctx.lineTo(xs[i], y + 38); ctx.stroke() }
    ctx.fillStyle = '#111827'; ctx.font = 'bold 15px sans-serif'; ctx.textAlign = 'center'
    ['العملة', 'المبلغ', 'البيان', 'الحساب'].forEach((h, i) => ctx.fillText(h, (xs[i] + xs[i + 1]) / 2, y + 25))
    y += 38
    ctx.font = '14px sans-serif'
    rows.forEach(r => {
      ctx.strokeRect(pad, y, inner, 46)
      for (let i = 1; i < 4; i++) { ctx.beginPath(); ctx.moveTo(xs[i], y); ctx.lineTo(xs[i], y + 46); ctx.stroke() }
      ctx.fillText(String(r.currency || '').slice(0, 8), (xs[0] + xs[1]) / 2, y + 28)
      ctx.fillText(String(r.amount || '').slice(0, 18), (xs[1] + xs[2]) / 2, y + 28)
      ctx.fillText(String(r.note || '').slice(0, 34), (xs[2] + xs[3]) / 2, y + 28)
      ctx.fillText(String(r.account || '').slice(0, 26), (xs[3] + xs[4]) / 2, y + 28)
      y += 46
    })
    y += 28; ctx.font = 'bold 16px sans-serif'; ctx.textAlign = 'right'
    if (card.balanceLine) { ctx.fillText('* ' + String(card.balanceLine), W - pad, y); y += 36 }
    if (card.showSignature !== false) {
      ctx.font = '15px sans-serif'
      ctx.fillText('توقيع المستلم', W - pad - 20, y)
      ctx.fillText('________________', W - pad - 6, y + 34)
    }
    const openWaLink = () => {
      const url = (cleanPhone ? 'https://wa.me/' + cleanPhone : 'https://wa.me/') + '?text=' + encodeURIComponent(text)
      window.open(url, '_blank', 'noopener')
    }
    canvas.toBlob(blob => {
      if (!blob) { openWaLink(); return }
      const file = new File([blob], 'oyo-document.png', { type: 'image/png' })
      if (navigator.canShare && navigator.canShare({ files: [file] })) {
        navigator.share({ files: [file], text }).catch(e => { if (e && e.name !== 'AbortError') openWaLink() })
      } else {
        const a = document.createElement('a')
        const url = URL.createObjectURL(blob)
        a.href = url; a.download = 'oyo-' + String(card.number || 'doc') + '.png'; a.click()
        setTimeout(() => URL.revokeObjectURL(url), 1500)
        openWaLink()
      }
    }, 'image/png')
    return
  }

  // mode === 'pdf' or 'print': clean bilingual A4 printable document.
  const frame = document.createElement('iframe')
  Object.assign(frame.style, { position: 'fixed', width: '1px', height: '1px', opacity: '0', pointerEvents: 'none' })
  document.body.append(frame)
  const doc = frame.contentDocument
  const rowsHtml = rows.map(r =>
    `<tr><td>${esc(r.account)}</td><td>${esc(r.note)}</td><td style="text-align:center;font-weight:700">${esc(r.amount)}</td><td style="text-align:center">${esc(r.currency)}</td></tr>`
  ).join('')
  doc.open()
  doc.write(`<!doctype html><html dir="rtl" lang="ar"><head><meta charset="utf-8"><style>
    @page{size:A4;margin:14mm}body{font:13px "IBM Plex Sans Arabic",Arial,sans-serif;color:#1f2937}
    .hdr{display:grid;grid-template-columns:1fr auto 1fr;gap:12px;border:1.5px solid #1f2937;padding:12px;align-items:center}
    .en{direction:ltr;text-align:left;font-size:12px}.ar{text-align:right;font-size:12px}
    .logo{color:#1677ff;font-size:26px;font-weight:800;text-align:center;padding:0 12px}
    .meta{display:grid;grid-template-columns:1fr auto 1fr;gap:8px;margin:14px 0 10px;align-items:center;font-weight:600}
    .meta h1{margin:0;font-size:18px;text-align:center}
    table{width:100%;border-collapse:collapse;margin-top:6px}th,td{border:1px solid #1f2937;padding:8px;font-size:13px}
    th{background:#f1f5f9}.bal{margin-top:14px;font-weight:700;font-size:14px}
    .sigs{display:flex;justify-content:space-between;margin-top:36px}.sig{width:200px;text-align:center}.foot{margin-top:18px;font-size:11px;color:#64748b;text-align:center}
  </style></head><body>
    <div class="hdr">
      <div class="ar"><b>${esc(card.nameAr)}</b><br>${esc(card.addressAr)}<br>${esc(card.phones)}</div>
      <div class="logo">${esc(card.logoText || 'OYO')}</div>
      <div class="en"><b>${esc(card.nameEn)}</b><br>${esc(card.addressEn)}<br>${esc(card.phones)}</div>
    </div>
    <div class="meta">
      <div>رقم المستند: ${esc(card.number)}<br>${esc(card.accountHeader)}</div>
      <h1>${esc(card.docType)}</h1>
      <div style="text-align:left">التاريخ: ${esc(card.date)}<br>المبلغ: ${esc(card.totalAmountText)}</div>
    </div>
    <table><thead><tr><th>الحساب</th><th>البيان</th><th>المبلغ</th><th>العملة</th></tr></thead><tbody>${rowsHtml}</tbody></table>
    ${card.balanceLine ? `<div class="bal">* ${esc(card.balanceLine)}</div>` : ''}
    ${card.showSignature !== false ? '<div class="sigs"><div class="sig">توقيع المستلم<br><br>________________</div><div class="sig">توقيع أمين الصندوق<br><br>________________</div></div>' : ''}
    <div class="foot">صفحة 1/1 — ${esc(card.date)}</div>
  </body></html>`)
  doc.close()
  const win = frame.contentWindow
  win.addEventListener('afterprint', () => frame.remove(), { once: true })
  win.focus(); win.print()
  setTimeout(() => frame.remove(), 60000)
}

// --- OYO-WEB-GOOGLE: Google Identity Services (sign-in + Drive app data) ---
globalThis.oyoGoogleSignIn = (clientId, nonce, done) => {
  let finished = false
  const finish = v => { if (finished) return; finished = true; clearTimeout(timer); try { done(String(v || '')) } catch {} }
  // Google may open a popup it never reports back from (for example origin_mismatch).
  const timer = setTimeout(() => finish(''), 60000)
  const run = () => {
    try {
      google.accounts.id.initialize({
        client_id: clientId, nonce: nonce, ux_mode: 'popup', auto_select: false,
        callback: res => finish(res && res.credential ? res.credential : ''),
      })
      google.accounts.id.prompt(n => {
        try {
          if ((n.isNotDisplayed && n.isNotDisplayed()) || (n.isSkippedMoment && n.isSkippedMoment()) ||
              (n.isDismissedMoment && n.isDismissedMoment())) finish('')
        } catch {}
      })
    } catch { finish('') }
  }
  let s = document.getElementById('oyo-gsi')
  if (globalThis.google && google.accounts && google.accounts.id) return run()
  if (!s) {
    s = document.createElement('script'); s.id = 'oyo-gsi'; s.async = true; s.defer = true
    s.src = 'https://accounts.google.com/gsi/client'; document.head.append(s)
  }
  s.addEventListener('load', run, { once: true })
  s.addEventListener('error', () => finish(''), { once: true })
}

;((scopes) => {
  // Google answers with a popup that the page cannot observe. Explicit status codes plus a
  // deadline keep the backup card honest instead of hanging on "waiting for Google".
  const DRIVE_NO_CLIENT = '2', DRIVE_NO_SCRIPT = '3', DRIVE_TIMEOUT = '4'
  const AUTHORIZE_TIMEOUT = 45000
  let token = '', expires = 0, client = null, boundId = '', pending = false
  globalThis.oyoSiteOrigin = () => { try { return location.origin || '' } catch (e) { return '' } }
  const load = () => new Promise(resolve => {
    if (globalThis.google && google.accounts && google.accounts.oauth2) return resolve()
    let s = document.getElementById('oyo-gsi')
    const done = () => resolve()
    if (s) { s.addEventListener('load', done, { once: true }); s.addEventListener('error', done, { once: true }); return }
    s = document.createElement('script'); s.id = 'oyo-gsi'; s.async = true; s.defer = true
    s.src = 'https://accounts.google.com/gsi/client'
    s.addEventListener('load', done, { once: true }); s.addEventListener('error', done, { once: true })
    document.head.append(s)
  })
  const ensure = async (clientId, mode) => {
    if (token && Date.now() < expires - 60000) return '1'
    if (pending) return ''
    if (!clientId || !clientId.endsWith('.apps.googleusercontent.com')) return DRIVE_NO_CLIENT
    pending = true
    try {
      await load()
      if (!(globalThis.google && google.accounts && google.accounts.oauth2)) return DRIVE_NO_SCRIPT
      return await new Promise(resolve => {
        let settled = false
        const stop = value => { if (settled) return; settled = true; clearTimeout(timer); resolve(value) }
        const timer = setTimeout(() => stop(DRIVE_TIMEOUT), mode === 'silent' ? 15000 : AUTHORIZE_TIMEOUT)
        try {
          if (!client || boundId !== clientId) {
            boundId = clientId
            client = google.accounts.oauth2.initTokenClient({
              client_id: clientId, scope: scopes,
              callback: resp => {
                if (resp && resp.access_token) { token = resp.access_token; expires = Date.now() + (Number(resp.expires_in) || 3600) * 1000; stop('1') }
                else stop('')
              },
              error_callback: () => stop(''),
            })
          }
          client.requestAccessToken({ prompt: mode === 'silent' ? 'none' : '' })
        } catch { stop('') }
      })
    } finally { pending = false }
  }
  const ready = async (clientId, mode) => (await ensure(clientId, mode)) === '1'
  const api = (url, opts) => fetch(url, Object.assign({}, opts || {}, {
    headers: Object.assign({}, (opts && opts.headers) || {}, { Authorization: 'Bearer ' + token }),
  })).then(r => { if (!r.ok) throw Error('drive ' + r.status); return r })
  globalThis.oyoDriveAuthorize = async (clientId, mode, done) => {
    let code = ''
    try { code = await ensure(clientId, mode) } catch { code = '' }
    try { done(code) } catch {}
  }
  globalThis.oyoDriveOwner = async (clientId, done) => {
    let out = ''
    try {
      if (await ready(clientId, 'silent')) {
        const d = await (await api('https://www.googleapis.com/drive/v3/about?fields=user%28permissionId%29')).json()
        out = (d.user && d.user.permissionId) || ''
      }
    } catch { out = '' }
    try { done(out) } catch {}
  }
  globalThis.oyoDriveUpload = async (clientId, kind, sealed, done) => {
    let out = ''
    try {
      if (await ready(clientId, 'silent')) {
        const meta = JSON.stringify({ name: 'OYO-' + kind + '-' + Date.now() + '.oyobak',
          mimeType: 'application/octet-stream', appProperties: { oyoBook: kind } })
        const boundary = 'oyo-' + crypto.randomUUID()
        const enc = new TextEncoder()
        const parts = [
          enc.encode('--' + boundary + '\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n' + meta +
            '\r\n--' + boundary + '\r\nContent-Type: application/octet-stream\r\n\r\n'),
          enc.encode(sealed),
          enc.encode('\r\n--' + boundary + '--\r\n'),
        ]
        const body = new Uint8Array(parts.reduce((n, p) => n + p.length, 0))
        let at = 0
        for (const p of parts) { body.set(p, at); at += p.length }
        const r = await api('https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id', {
          method: 'POST', headers: { 'Content-Type': 'multipart/related; boundary=' + boundary }, body })
        const d = await r.json()
        out = d && d.id ? '1' : ''
      }
    } catch { out = '' }
    try { done(out) } catch {}
  }
  globalThis.oyoDriveLatest = async (clientId, kind, done) => {
    let out = ''
    try {
      if (await ready(clientId, 'silent')) {
        const q = "trashed = false and appProperties has { key='oyoBook' and value='" + kind + "' }"
        const list = await (await api('https://www.googleapis.com/drive/v3/files?q=' + encodeURIComponent(q) +
          '&orderBy=createdTime%20desc&pageSize=1&fields=files%28id%29')).json()
        const f = list.files && list.files[0]
        if (f) out = await (await api('https://www.googleapis.com/drive/v3/files/' + encodeURIComponent(f.id) + '?alt=media')).text()
      }
    } catch { out = '' }
    try { done(out) } catch {}
  }
  globalThis.oyoDriveHash = async (text, done) => {
    let out = ''
    try {
      const b = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text))
      out = Array.from(new Uint8Array(b)).map(x => x.toString(16).padStart(2, '0')).join('')
    } catch { out = '' }
    try { done(out) } catch {}
  }
})('https://www.googleapis.com/auth/drive.file')

// --- OYO-WEB-SCAN: camera barcode/QR reader overlay (BarcodeDetector) ---
globalThis.oyoScanBarcode = (done) => {
  if (globalThis.__oyoScanOpen) return
  globalThis.__oyoScanOpen = true
  let closed = false, stream = null, timer = null, root
  const finish = v => {
    if (closed) return
    closed = true; globalThis.__oyoScanOpen = false
    try { clearInterval(timer) } catch {}
    try { if (stream) stream.getTracks().forEach(t => t.stop()) } catch {}
    try { root && root.remove() } catch {}
    try { done(String(v || '')) } catch {}
  }
  if (!('BarcodeDetector' in globalThis) || !navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
    globalThis.__oyoScanOpen = false
    try { done('!unsupported') } catch {}
    return
  }
  root = document.createElement('div')
  root.style.cssText = 'position:fixed;inset:0;z-index:2147483647;background:#000;display:flex;flex-direction:column;align-items:center;justify-content:center;direction:rtl;font-family:system-ui,sans-serif'
  root.innerHTML = '<div style="color:#fff;padding:14px;font-size:15px">وجّه الكاميرا نحو الباركود</div>' +
    '<video playsinline muted style="width:100%;max-height:66vh;object-fit:cover;background:#000"></video>' +
    '<div style="padding:16px"><button style="background:#1677FF;color:#fff;border:0;border-radius:22px;padding:12px 28px;font-size:16px;font-weight:700">إغلاق</button></div>'
  document.body.append(root)
  const video = root.querySelector('video')
  root.querySelector('button').onclick = () => finish('')
  navigator.mediaDevices.getUserMedia({ video: { facingMode: { ideal: 'environment' } }, audio: false }).then(s => {
    stream = s; video.srcObject = s; return video.play()
  }).then(async () => {
    let supported = []
    try { supported = await BarcodeDetector.getSupportedFormats() } catch {}
    const wanted = ['ean_13', 'ean_8', 'upc_a', 'upc_e', 'code_128', 'code_39', 'code_93', 'itf', 'codabar', 'qr_code', 'data_matrix']
      .filter(f => !supported.length || supported.includes(f))
    let detector
    try { detector = wanted.length ? new BarcodeDetector({ formats: wanted }) : new BarcodeDetector() }
    catch { try { detector = new BarcodeDetector() } catch { finish('!unsupported'); return } }
    timer = setInterval(async () => {
      if (closed || video.readyState < 2) return
      try {
        const codes = await detector.detect(video)
        if (codes && codes.length) { finish(codes[0].rawValue || '') }
      } catch {}
    }, 250)
  }).catch(() => finish(''))
}

// --- OYO-WEB-PUSH: browser Web Push subscription registered as "w:<b64url>" ---
globalThis.oyoWebPushPermission = () => {
  if (!('serviceWorker' in navigator) || !('PushManager' in globalThis) || !('Notification' in globalThis)) return 'unavailable'
  return Notification.permission
}

// Invoke once from an explicit user gesture; passive registration never prompts.
globalThis.oyoWebPushRequestPermission = (done) => {
  const permission = globalThis.oyoWebPushPermission()
  if (permission !== 'default') return done(permission)
  try {
    Notification.requestPermission().then(done, () => done(globalThis.oyoWebPushPermission()))
  } catch { done(globalThis.oyoWebPushPermission()) }
}

globalThis.oyoWebPushSubscribe = async (keyB64, done) => {
  let out = ''
  try {
    if (globalThis.oyoWebPushPermission() !== 'granted') return done('')
    const pad = '='.repeat((4 - (keyB64.length % 4)) % 4)
    const raw = atob(keyB64.replace(/-/g, '+').replace(/_/g, '/') + pad)
    const key = new Uint8Array(raw.length)
    for (let i = 0; i < raw.length; i++) key[i] = raw.charCodeAt(i)
    const reg = await navigator.serviceWorker.register('/sw.js', { scope: '/' })
    await navigator.serviceWorker.ready
    let sub = await reg.pushManager.getSubscription()
    if (!sub) sub = await reg.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: key })
    const json = sub.toJSON()
    if (!json.endpoint || !json.keys || !json.keys.p256dh || !json.keys.auth) return done('')
    const packed = btoa(JSON.stringify({ e: json.endpoint, k: { p256dh: json.keys.p256dh, auth: json.keys.auth } }))
      .replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
    out = 'w:' + packed
  } catch { out = '' }
  try { done(out) } catch {}
}
