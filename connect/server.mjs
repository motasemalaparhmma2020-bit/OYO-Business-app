import {DatabaseSync} from 'node:sqlite'
import {createServer} from 'node:http'
import {spawn} from 'node:child_process'
import {readFileSync} from 'node:fs'
import {handler,check,image} from './core.mjs'
let busy=false
async function scan(data,crop=false){
  const bytes=image(data)
  check(!busy,'أعد المحاولة بعد قليل',429)
  busy=true
  try{
    const text=await new Promise((resolve,reject)=>{
      const p=spawn('tesseract',['stdin','stdout','--psm',crop?'8':'6'],{timeout:12000,stdio:['pipe','pipe','ignore']})
      let result=''
      p.stdin.on('error',()=>{})
      p.on('error',reject)
      p.stdout.on('data',chunk=>{result+=chunk;if(result.length>20000)p.kill()})
      p.on('close',code=>code?reject(Error()):resolve(result))
      p.stdin.end(bytes)
    })
    const reference=text.match(/\b\d{11,24}\b/)?.[0]
    const amount=text.match(/\b\d{1,3}(?:,\d{3})+\b/)?.[0]
    return {reference,amount:amount?Number(amount.replaceAll(',','')):undefined}
  }catch{check(false,'تعذرت قراءة الصورة، أدخل المرجع يدويًا',422)}
  finally{busy=false}
}

export function service({path,origin,legacyEnrollment=false,push,driveClient='',firebaseProject='',firebaseCertsMap=null}){
  const db=new DatabaseSync(path)
  db.exec('PRAGMA journal_mode=WAL; PRAGMA foreign_keys=ON;')
  db.atomic=fn=>{
    db.exec('BEGIN IMMEDIATE')
    try{const a=fn();db.exec('COMMIT');return a}catch(e){db.exec('ROLLBACK');throw e}
  }
  const server=createServer(handler({db,origin,scan,legacyEnrollment,push,driveClient,firebaseProject,firebaseCertsMap,asset:name=>readFileSync(new URL(name,import.meta.url))}))
  server.on('close',()=>db.close())
  return server
}

if(import.meta.main){
  process.umask(0o077)
  const {OYO_DB:path,OYO_ORIGIN:origin,PORT}=process.env
  if(!path||new URL(origin).protocol!=='https:')throw Error('Configure HTTPS and private DB')
  service({path,origin,driveClient:process.env.GOOGLE_CLIENT_ID||''}).listen(Number(PORT||8787),'127.0.0.1')
}
