import {DurableObject} from 'cloudflare:workers'
import {Buffer} from 'node:buffer'
import {handler,check} from './core.mjs'

import {deliverCode} from './sms.mjs'

// One strongly consistent coordinator for mirrored financial transactions.
// Session, OTP and voucher state persist across object eviction.
export class OyoLedger extends DurableObject {
  constructor(ctx,env){
    super(ctx,env)
    const storage=ctx.storage,sql=storage.sql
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
  webSocketMessage(ws){ws.close(1008,'receive only')}
  webSocketClose(ws,code){try{ws.close(code)}catch{}}
  async fetch(request){
    const url=new URL(request.url)
    if(!this.handle||this.origin!==url.origin){
      this.origin=url.origin
      this.handle=handler({db:this.db,origin:this.origin,deliver:(phone,code)=>deliverCode(this.env,phone,code),
        edge:true,driveClient:this.env.GOOGLE_CLIENT_ID||'',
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
    const res={statusCode:200,setHeader:(name,v)=>headers.set(name,v),end:body=>{result=new Response(body,{headers,status:res.statusCode})}}
    const req={url:url.pathname,method:request.method,headers:Object.fromEntries(request.headers),
      async *[Symbol.asyncIterator](){if(request.body)for await(const c of request.body)yield Buffer.from(c)}}
    return (await this.handle(req,res))||result
  }
}

const assets=['/connect/','/connect/connect.js','/connect/statement.mjs']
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
    if(!url.pathname.startsWith('/connect/'))return env.ASSETS.fetch(request)
    if(request.method==='GET'&&(assets.includes(url.pathname)||url.pathname.startsWith('/connect/runtime/'))){
      const asset=await env.ASSETS.fetch(request)
      const r=new Response(asset.body,asset)
      r.headers.set('Cache-Control','no-store')
      r.headers.set('X-Content-Type-Options','nosniff')
      r.headers.set('Content-Security-Policy',"default-src 'self'; script-src 'self' 'wasm-unsafe-eval'; worker-src 'self' blob:; connect-src 'self' blob: https://www.googleapis.com; style-src 'self' 'unsafe-inline'; img-src 'self' data:; frame-ancestors 'none'; base-uri 'none'; form-action 'self'")
      return r
    }
    if(!['/connect/live','/connect/api','/connect/redeem','/connect/ready','/connect/sync'].includes(url.pathname))
      return new Response(null,{status:404})
    if(env.OYO_ORIGIN&&url.origin!==env.OYO_ORIGIN)return new Response('OYO_ORIGIN mismatch',{status:403})
    if(Number(request.headers.get('Content-Length'))>17000000)return new Response(null,{status:413})
    const id=env.LEDGER.idFromName('oyo-ledger-v1')
    return env.LEDGER.get(id).fetch(request)
  }
}
