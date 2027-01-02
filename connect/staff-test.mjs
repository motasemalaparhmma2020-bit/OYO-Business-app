import {service} from './server.mjs'
import assert from 'node:assert/strict'
import {mkdtempSync} from 'node:fs'
import {tmpdir} from 'node:os'

// Staff POS credentials: owner creates username+password tied to the staff phone; staff signs in with all three.
const dir=mkdtempSync(tmpdir()+'/oyo-staff-')
const port=18790, origin='http://127.0.0.1:'+port
const server=service({path:dir+'/staff.sqlite',origin,push:()=>{}}).listen(port,'127.0.0.1')
function client(){
  let cookie='',uid
  return async(op,data={},expected=200)=>{
    const r=await fetch(origin+'/connect/api',{method:'POST',headers:{connection:'close',cookie,origin,'content-type':'application/json'},body:JSON.stringify({uid,op,...data})})
    const v=await r.json()
    assert.equal(r.status,expected,op+' '+JSON.stringify(v))
    if(op==='login'){cookie=r.headers.getSetCookie().map(v=>v.split(';')[0]).join('; ');if(v.id)uid=v.id}
    return v
  }
}
try{
  const owner=client(),staff=client(),anon=client()
  await owner('login',{phone:'+967700000201',name:'محمد السالمي',kind:'shop'})
  await owner('saveProfile',{profile:{activity:'مؤسسة النور للتجارة',activityType:'both',shopName:'محل النور',ownerName:'محمد السالمي',shopPhone:'+967777123456',governorate:'صنعاء',district:'همدان',azla:'ربع همدان',area:'شارع الستين',market:'سوق شملان'}})
  await staff('login',{phone:'+967700000202',name:'أحمد الكاشير',kind:'personal'})

  await owner('assign',{phone:'+967700000202',role:'cashier'})
  assert.equal((await owner('team')).members.length,1)

  await owner('staffCredential',{phone:'+967700000202',role:'cashier',username:'ahmad.cashier',password:'secret12'},200)
  // Validation: duplicate username for another owner, weak password, bad username.
  await owner('staffCredential',{phone:'+967700000202',role:'cashier',username:'x',password:'secret12'},400)
  await owner('staffCredential',{phone:'+967700000202',role:'cashier',username:'ahmad2',password:'123'},400)

  await anon('staffLogin',{username:'ahmad.cashier',password:'wrong123',phone:'+967700000202'},401)
  await anon('staffLogin',{username:'ahmad.cashier',password:'secret12',phone:'+967700000999'},401)
  await anon('staffLogin',{username:'nobody',password:'secret12',phone:'+967700000202'},401)
  const entered=await anon('staffLogin',{username:'ahmad.cashier',password:'secret12',phone:'+967700000202'})
  assert.equal(entered.role,'cashier')
  assert.equal(entered.owner.shop,'محل النور')
  assert.equal(entered.owner.id, (await owner('me')).id)

  // A second owner cannot reuse the same username.
  const other=client(); await other('login',{phone:'+967700000301',name:'محل آخر',kind:'shop'})
  await other('login',{phone:'+967700000301',name:'محل آخر',kind:'shop'})
  await other('assign',{phone:'+967700000202',role:'cashier'})
  await other('staffCredential',{phone:'+967700000202',role:'cashier',username:'ahmad.cashier',password:'secret12'},409)

  // Revoking the delegation blocks the credential.
  await owner('assign',{phone:'+967700000202',role:'remove'})
  await anon('staffLogin',{username:'ahmad.cashier',password:'secret12',phone:'+967700000202'},403)
  console.log('PASS staff credential creation, login validation and revocation')
} finally {
  server.close()
}
