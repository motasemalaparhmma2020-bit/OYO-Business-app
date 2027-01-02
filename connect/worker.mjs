import {DurableObject} from 'cloudflare:workers'
import {Buffer} from 'node:buffer'
import {handler,check} from './core.mjs'
import {createFcm} from './fcm.mjs'
import {sendWebPush} from './webpush.mjs'

// One strongly consistent coordinator for mirrored financial transactions.
// Session and financial document state persist across object eviction.
export class OyoLedger extends DurableObject {
  constructor(ctx,env){
    super(ctx,env)
    const storage=ctx.storage,sql=storage.sql
    this.sql=sql
    this.fcm=null
    try{this.fcm=createFcm(env.FCM_SERVICE_ACCOUNT_JSON)}catch{console.error('FCM configuration invalid')}
    this.db={
      exec:ddl=>{for(const s of ddl.split(';'))if(s.trim())sql.exec(s)},
      atomic:fn=>storage.transactionSync(fn),
      prepare:query=>({
        run:(...params)=>sql.exec(query,...params).toArray(),
        get:(...params)=>sql.exec(query,...params).toArray()[0],
        all:(...params)=>sql.exec(query,...params).toArray()
      })
    }
  }
  async queuePush(){
    await this.ctx.storage.setAlarm(Date.now()+1000)
  }
  async alarm(){
    // Delivery is private, session-scoped, and successful sends remove queued jobs.
    // A revoked session or re-assigned token must never get another account's alert.
    const rows=this.sql.exec(`SELECT o.event,o.registration,o.uid,o.attempts,p.session
      FROM push_outbox o LEFT JOIN push_devices p ON o.registration=p.registration AND o.uid=p.uid
      LEFT JOIN sessions s ON p.session=s.token AND s.uid=o.uid
      WHERE o.created>? AND o.attempts<8 AND s.expires>? ORDER BY o.created LIMIT 40`,Date.now()-86400000,Date.now()).toArray()
    for(const row of rows){
      try{
        const result=row.registration.startsWith('w:')
          ? await sendWebPush(this.db,row.registration,row.event)
          : (this.fcm ? await this.fcm(row.registration,row.event) : 'pending')
        if(result==='sent'&&row.event.startsWith('test:'))this.sql.exec('UPDATE push_diagnostics SET submitted=? WHERE id=? AND uid=? AND session=?',Date.now(),row.event.slice(5),row.uid,row.session)
        if(result==='expired')this.sql.exec('DELETE FROM push_devices WHERE registration=? AND uid=?',row.registration,row.uid)
        if(result!=='pending')this.sql.exec('DELETE FROM push_outbox WHERE event=? AND registration=?',row.event,row.registration)
      }catch{this.sql.exec('UPDATE push_outbox SET attempts=attempts+1 WHERE event=? AND registration=?',row.event,row.registration)}
    }
    this.sql.exec(`DELETE FROM push_outbox WHERE attempts>=8 OR created<=? OR NOT EXISTS(SELECT 1 FROM push_devices p JOIN sessions s ON p.session=s.token WHERE p.registration=push_outbox.registration AND p.uid=push_outbox.uid AND s.uid=p.uid AND s.expires>?)`,Date.now()-86400000,Date.now())
    if(this.sql.exec('SELECT 1 FROM push_outbox LIMIT 1').toArray().length)await this.ctx.storage.setAlarm(Date.now()+30000)
  }
  webSocketMessage(ws){ws.close(1008,'receive only')}
  webSocketClose(ws,code){try{ws.close(code)}catch{}}
  async fetch(request){
    const url=new URL(request.url)
    if(!this.handle||this.origin!==url.origin){
      this.origin=url.origin
      this.handle=handler({db:this.db,origin:this.origin,
        edge:true,driveClient:this.env.GOOGLE_CLIENT_ID||'',
        ai:this.env.AI||null,
        firebaseProject:this.env.FIREBASE_PROJECT_ID||'',
        push:()=>this.ctx.waitUntil(this.queuePush()),
        listen:(uid,token)=>{
          const pair=new WebSocketPair()
          check(this.ctx.getWebSockets(uid).length<12,'اتصالات كثيرة',429)
          this.ctx.acceptWebSocket(pair[1],[uid])
          pair[1].serializeAttachment(token)
          return new Response(null,{status:101,webSocket:pair[0]})
        },
        wake:(ids,who)=>{
          for(const id of new Set(ids))for(const socket of this.ctx.getWebSockets(id)){
            try{
              if(who(socket.deserializeAttachment())?.id===id)socket.send('refresh')
              else socket.close(1008,'expired')
            }catch{}
          }
        },scan:async()=>check(false,'قراءة الصور تحتاج خدمة OCR. أدخل المرجع والمبلغ يدويًا.',503)})
    }

    const headers=new Headers()
    let result
    const res={statusCode:200,setHeader:(name,v)=>{if(Array.isArray(v))for(const value of v)headers.append(name,value);else headers.set(name,v)},end:body=>{result=new Response(body,{headers,status:res.statusCode})}}
    const req={url:url.pathname,method:request.method,headers:Object.fromEntries(request.headers),
      async *[Symbol.asyncIterator](){if(request.body)for await(const c of request.body)yield Buffer.from(c)}}
    return (await this.handle(req,res))||result
  }
}

const assets=['/connect/','/connect/connect.js','/connect/statement.mjs','/store/','/store/store.js']
export default {
  async fetch(request,env){
    const url=new URL(request.url)
    if(url.pathname==='/connect/drive-callback'){
      // Isolated OAuth redirect. Strip the fragment before returning to the opener.
      const nonce=crypto.randomUUID()
      return new Response(`<!doctype html><meta charset="utf-8"><script nonce="${nonce}">
        const r=Object.fromEntries(new URLSearchParams(location.hash.slice(1)))
        history.replaceState(null,'',location.pathname)
        if(window.opener)window.opener.postMessage(r,location.origin)
        window.close()
      </script>`,{headers:{'Content-Type':'text/html; charset=utf-8','Cache-Control':'no-store',
        'Referrer-Policy':'no-referrer','Content-Security-Policy':"default-src 'none'; frame-ancestors 'none'; script-src 'nonce-"+nonce+"'"}})
    }
    // OYO Admin OS V1.0: installable mobile-first RTL PWA (12 screens) under /admin/
    if(request.method==='GET'&&(url.pathname==='/admin/'||url.pathname==='/admin'||/^\/admin\/[A-Za-z0-9._-]+$/.test(url.pathname))){
      const file=url.pathname.endsWith('/')||url.pathname==='/admin'?'index.html':url.pathname.slice('/admin/'.length)
      const asset=await env.ASSETS.fetch(new Request(url.origin+'/connect/admin/'+file))
      if(!asset.ok)return new Response(null,{status:404})
      const r=new Response(asset.body,asset)
      r.headers.set('Cache-Control', file==='sw.js'||file==='index.html' ? 'no-store' : /\.(png|webmanifest)$/.test(file) ? 'public, max-age=86400' : 'public, max-age=300')
      r.headers.set('X-Content-Type-Options','nosniff')
      r.headers.set('Service-Worker-Allowed','/admin/')
      r.headers.set('Content-Security-Policy',"default-src 'self'; script-src 'self' 'unsafe-inline' https://static.cloudflareinsights.com; style-src 'self' 'unsafe-inline'; img-src 'self' data: https:; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'")
      return r
    }
    if(request.method==='GET'&&(assets.includes(url.pathname)||url.pathname.startsWith('/connect/runtime/'))){
      const asset=await env.ASSETS.fetch(request)
      const r=new Response(asset.body,asset)
      r.headers.set('Cache-Control','no-store')
      r.headers.set('X-Content-Type-Options','nosniff')
      r.headers.set('Content-Security-Policy',"default-src 'self'; script-src 'self' 'wasm-unsafe-eval' https://accounts.google.com; worker-src 'self' blob:; connect-src 'self' blob: https://www.googleapis.com https://accounts.google.com https://oauth2.googleapis.com; frame-src https://accounts.google.com https://content.googleapis.com; style-src 'self' 'unsafe-inline' https://accounts.google.com; img-src 'self' data: https:; frame-ancestors 'none'; base-uri 'none'; form-action 'self'")
      return r
    }
    // Fast delivery: pre-compressed bundles (.gz next to the file) cut the wasm payload by ~70%.
    if(request.method==='GET'&&/\.(wasm|js|ttf)$/.test(url.pathname)&&(request.headers.get('accept-encoding')||'').includes('gzip')){
      try{
        const gz=await env.ASSETS.fetch(new Request(url.origin+url.pathname+'.gz',{method:'GET',headers:request.headers.get('if-none-match')?{'If-None-Match':request.headers.get('if-none-match')}:{}}))
        if(gz.ok){
          const h=new Headers(gz.headers)
          h.set('Content-Encoding','gzip')
          h.set('Content-Type',url.pathname.endsWith('.wasm')?'application/wasm':url.pathname.endsWith('.ttf')?'font/ttf':'text/javascript; charset=utf-8')
          h.set('Cache-Control','public, max-age=31536000, immutable')
          h.delete('Content-Length')
          return new Response(gz.body,{status:200,headers:h})
        }
      }catch{}
    }
    if(!url.pathname.startsWith('/connect/')&&url.pathname!=='/store/api')return env.ASSETS.fetch(request)
    if(!['/connect/live','/connect/api','/connect/redeem','/connect/ready','/connect/sync','/connect/book-feed','/store/api'].includes(url.pathname))
      return new Response(null,{status:404})
    if(env.OYO_ORIGIN&&url.origin!==env.OYO_ORIGIN)return new Response('OYO_ORIGIN mismatch',{status:403})
    if(Number(request.headers.get('Content-Length'))>17000000)return new Response(null,{status:413})
    const id=env.LEDGER.idFromName('oyo-ledger-v1')
    return env.LEDGER.get(id).fetch(request)
  }
}


