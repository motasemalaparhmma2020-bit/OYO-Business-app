// Server-only Firebase HTTP v1 sender. Store service account JSON as a Worker secret.
// No amounts, phone numbers or documents are put on the notification transport.
const enc=new TextEncoder()
const b64url=data=>Buffer.from(data).toString('base64url')
import {Buffer} from 'node:buffer'
const oauth='https://oauth2.googleapis.com/token'
/** Event kind only. Amounts, phone numbers and document ids never leave the ledger. */
export function eventKind(event=''){
  if(/^test:[a-f0-9-]{36}$/.test(event))return 'test'
  if(/^(sent|decision):[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/.test(event))return 'doc'
  if(typeof event==='string'&&event.startsWith('staff'))return 'staff'
  return 'other'
}
export function createFcm(secret,{request=fetch,clock=()=>Date.now()}={}){
  if(!secret)return null
  const account=JSON.parse(secret)
  if(!/^[a-z0-9-]{3,100}$/.test(account.project_id)||typeof account.client_email!=='string'||typeof account.private_key!=='string')throw Error('Invalid FCM service account configuration')
  let access,expires=0,inFlight
  async function token(){
    if(access&&clock()<expires)return access
    if(inFlight)return inFlight
    inFlight=(async()=>{
      const now=Math.floor(clock()/1000),header=b64url(enc.encode(JSON.stringify({alg:'RS256',typ:'JWT'})))
      const claims=b64url(enc.encode(JSON.stringify({iss:account.client_email,scope:'https://www.googleapis.com/auth/firebase.messaging',aud:oauth,iat:now,exp:now+3600})))
      const pem=account.private_key.replace(/-----BEGIN PRIVATE KEY-----|-----END PRIVATE KEY-----|\s/g,'')
      const key=await crypto.subtle.importKey('pkcs8',Buffer.from(pem,'base64'),{name:'RSASSA-PKCS1-v1_5',hash:'SHA-256'},false,['sign'])
      const jwt=header+'.'+claims+'.'+b64url(new Uint8Array(await crypto.subtle.sign('RSASSA-PKCS1-v1_5',key,enc.encode(header+'.'+claims))))
      const response=await request(oauth,{method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded'},body:new URLSearchParams({grant_type:'urn:ietf:params:oauth:grant-type:jwt-bearer',assertion:jwt}),signal:AbortSignal.timeout(10000)})
      if(!response.ok)throw Error('FCM OAuth unavailable')
      const result=await response.json();if(!result.access_token)throw Error('FCM access token unavailable')
      access=result.access_token;expires=clock()+Math.max(0,(Number(result.expires_in||3600)-60)*1000);return access
    })()
    try{return await inFlight}finally{inFlight=null}
  }
  return async (registration,event='')=>{
    const testId=/^test:[a-f0-9-]{36}$/.test(event)?event.slice(5):''
    const response=await request(`https://fcm.googleapis.com/v1/projects/${account.project_id}/messages:send`,{method:'POST',headers:{Authorization:'Bearer '+await token(),'Content-Type':'application/json'},body:JSON.stringify({message:{token:registration,data:{type:'oyo_connect_refresh',kind:eventKind(event),...(testId?{testId}:{})},android:{priority:'HIGH',ttl:testId?'300s':'86400s',...(testId?{}:{collapse_key:'oyo-connect'})}}}),signal:AbortSignal.timeout(10000)})
    if(response.ok)return 'sent'
    const error=await response.json().catch(()=>({}))
    if(error.error?.details?.some(d=>d.errorCode==='UNREGISTERED'))return 'expired'
    if(response.status===401){access=null;expires=0}
    throw Error('FCM delivery failed: '+response.status)
  }
}
