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
  async fetch(request){
    const url=new URL(request.url)
    if(!this.handle||this.origin!==url.origin){
      this.origin=url.origin
      this.handle=handler({db:this.db,origin:this.origin,deliver:(phone,code)=>deliverCode(this.env,phone,code),
        edge:true,scan:async()=>check(false,'قراءة الصور تحتاج خدمة OCR. أدخل المرجع والمبلغ يدويًا.',503)})
    }

    const headers=new Headers()
    let result
    const res={statusCode:200,setHeader:(name,v)=>headers.set(name,v),end:body=>{result=new Response(body,{headers,status:res.statusCode})}}
    const req={url:url.pathname,method:request.method,headers:Object.fromEntries(request.headers),
      async *[Symbol.asyncIterator](){if(request.body)for await(const c of request.body)yield Buffer.from(c)}}
    await this.handle(req,res)
    return result
  }
}

const assets=['/connect/','/connect/connect.js','/connect/statement.mjs']
export default {
  async fetch(request,env){
    const url=new URL(request.url)
    if(!url.pathname.startsWith('/connect/'))return env.ASSETS.fetch(request)
    if(request.method==='GET'&&assets.includes(url.pathname)){
      const asset=await env.ASSETS.fetch(request)
      const r=new Response(asset.body,asset)
      r.headers.set('Cache-Control','no-store')
      r.headers.set('X-Content-Type-Options','nosniff')
      r.headers.set('Content-Security-Policy',"default-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; frame-ancestors 'none'; base-uri 'none'; form-action 'self'")
      return r
    }
    if(!['/connect/api','/connect/redeem','/connect/ready','/connect/sync'].includes(url.pathname))
      return new Response(null,{status:404})
    if(env.OYO_ORIGIN&&url.origin!==env.OYO_ORIGIN)return new Response('OYO_ORIGIN mismatch',{status:403})
    if(Number(request.headers.get('Content-Length'))>17000000)return new Response(null,{status:413})
    const id=env.LEDGER.idFromName('oyo-ledger-v1')
    return env.LEDGER.get(id).fetch(request)
  }
}
