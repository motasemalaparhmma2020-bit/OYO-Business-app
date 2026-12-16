import {Buffer} from 'node:buffer'
import {check} from './core.mjs'

// Keep provider credentials exclusively in the server's secret store.
export async function deliverCode(env,phone,code,send=fetch) {
  const {OYO_SMS_URL:url,OYO_SMS_TOKEN:key,TWILIO_ACCOUNT_SID:sid,TWILIO_AUTH_TOKEN:token,TWILIO_FROM:from}=env
  const options={method:'POST',redirect:'manual',signal:AbortSignal.timeout(10000)}
  if(url && key){
    check(new URL(url).protocol==='https:','رابط الرسائل غير صالح',503)
    const result=await send(url,{...options,headers:{'Content-Type':'application/json',Authorization:'Bearer '+key},
      body:JSON.stringify({phone,code})})
    check(result.ok,'تعذر إرسال رمز التحقق',503)
    return
  }
  check(/^AC[a-fA-F0-9]{32}$/.test(sid)&&token&&from,'لم يتم ربط مزود الرسائل بعد',503)
  const response=await send('https://api.twilio.com/2010-04-01/Accounts/'+sid+'/Messages.json',{
    ...options,headers:{Authorization:'Basic '+Buffer.from(sid+':'+token).toString('base64'),
      'Content-Type':'application/x-www-form-urlencoded'},
    body:new URLSearchParams({To:phone,From:from,Body:'رمز أويو '+code+' صالح لخمس دقائق. لا تشاركه.'}).toString()
  })
  check(response.ok,'تعذر إرسال رمز التحقق',503)
  const data=await response.json()
  check(data.sid&&!['failed','undelivered','canceled'].includes(data.status),'رفض المزود الرسالة',503)
}
