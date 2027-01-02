import {createPublicKey, verify} from 'node:crypto'

// OYO-AUTH-01: verifies a Firebase Phone Auth ID token without any SDK.
// Public keys: https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com
const CERTS_URL='https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com'
let cache={at:0,keys:null}

export async function firebaseCerts(fetchImpl=fetch){
  if(cache.keys&&Date.now()-cache.at<3600000)return cache.keys
  const res=await fetchImpl(CERTS_URL)
  if(!res.ok)throw new Error('تعذر جلب مفاتيح Firebase')
  cache={at:Date.now(),keys:await res.json()}
  return cache.keys
}

const b64u=s=>Buffer.from(String(s).replace(/-/g,'+').replace(/_/g,'/'),'base64')
const decode=s=>JSON.parse(b64u(s).toString('utf8'))

/**
 * @returns {{uid:string, phone:string, name?:string}}
 * @throws {Error} with Arabic message when the token is missing, malformed, expired or forged.
 */
export function verifyFirebaseIdToken(token,{projectId,certs,now=Date.now()}){
  if(!projectId)throw new Error('تحقق الرقم غير مهيأ على الخادم')
  if(typeof token!=='string'||token.length<40||token.length>4096)throw new Error('رمز التحقق غير صالح')
  const parts=token.split('.')
  if(parts.length!==3)throw new Error('رمز التحقق غير صالح')
  let header,payload
  try{header=decode(parts[0]);payload=decode(parts[1])}catch{throw new Error('رمز التحقق غير صالح')}
  if(header.alg!=='RS256')throw new Error('رمز التحقق غير صالح')
  if(!certs||!certs[header.kid])throw new Error('مفتاح توقيع Firebase غير معروف')
  const ok=verify('RSA-SHA256',Buffer.from(parts[0]+'.'+parts[1]),createPublicKey(certs[header.kid]),b64u(parts[2]))
  if(!ok)throw new Error('توقيع رمز التحقق غير صحيح')
  if(payload.aud!==projectId)throw new Error('رمز التحقق لحساب آخر')
  if(payload.iss!==`https://securetoken.google.com/${projectId}`)throw new Error('مصدر رمز التحقق غير صحيح')
  if(typeof payload.exp!=='number'||payload.exp*1000<=now)throw new Error('انتهت صلاحية رمز التحقق')
  if(typeof payload.iat!=='number'||payload.iat*1000>now+60000)throw new Error('رمز التحقق غير صالح')
  if(!payload.sub||payload.sub.length>128)throw new Error('رمز التحقق غير صالح')
  const phone=typeof payload.phone_number==='string'?payload.phone_number:''
  if(!phone)throw new Error('رمز التحقق لا يحمل رقم هاتف')
  return {uid:payload.sub,phone,name:payload.name||''}
}
