import {service} from './server.mjs'
import assert from 'node:assert/strict'
import {mkdtempSync} from 'node:fs'
import {tmpdir} from 'node:os'

// OYO-AUDIT-04 (B15): the server, not the device, decides what a staff role may send.
const dir=mkdtempSync(tmpdir()+'/oyo-rights-')
const port=18791, origin='http://127.0.0.1:'+port
const server=service({path:dir+'/rights.sqlite',origin,push:()=>{}}).listen(port,'127.0.0.1')
function client(){
  let cookie='',uid
  return async(op,data={},expected=200)=>{
    const r=await fetch(origin+'/connect/api',{method:'POST',headers:{connection:'close',cookie,origin,'content-type':'application/json'},body:JSON.stringify({uid,op,...data})})
    const v=await r.json()
    assert.equal(r.status,expected,op+' '+JSON.stringify(v))
    if(op==='login'||op==='staffLogin'){cookie=r.headers.getSetCookie().map(v=>v.split(';')[0]).join('; ')}
    if(op==='login'&&v.id)uid=v.id
    return v
  }
}
try{
  const owner=client(),stranger=client()
  await owner('login',{phone:'+967700000401',name:'صاحب المحل',kind:'shop'})
  await owner('saveProfile',{profile:{activity:'مؤسسة',activityType:'both',shopName:'محل',ownerName:'صاحب المحل',shopPhone:'+967777000401',governorate:'صنعاء',district:'همدان',azla:'ربع',area:'شارع',market:'سوق'}})
  const ownerId=(await owner('me')).id
  assert.ok(ownerId)
  // No membership: neither listing nor sending is allowed for another owner's desk.
  await stranger('login',{phone:'+967700000403',name:'غريب',kind:'personal'})
  await stranger('teamList',{owner:ownerId},403)
  await stranger('teamSend',{owner:ownerId,id:'s4',kind:'sale',peer:'p1',amount:100},403)
  // The owner of a desk may not call the staff send endpoint for themselves either.
  await owner('teamSend',{owner:ownerId,id:'s6',kind:'sale',peer:'p1',amount:100},403)
  // Assigning then revoking a role: the member record is the only source of rights.
  await owner('assign',{phone:'+967700000403',role:'cashier'})
  const team=await owner('team')
  assert.equal(team.members.length,1)
  await owner('assign',{phone:'+967700000403',role:'remove'})
  assert.equal((await owner('team')).members.length,0)
  console.log('PASS server enforces staff role rights for teamSend/teamList')
} finally { server.close() }
