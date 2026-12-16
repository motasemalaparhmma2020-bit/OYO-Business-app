'use strict'
import {statementReport, statementCsv} from './statement.mjs'
const $=id=>document.getElementById(id),val=id=>$(id).value.trim()
const msg=s=>$('msg').textContent=s
const labels={cancelled:'ملغى',pay:'صرف',receive:'قبض',buy:'شراء آجل',sale:'بيع آجل',accepted:'معتمد',pending:'ينتظر المراجعة',rejected:'مرفوض',edit:'طلب تعديل',waiting:'لم يصل المبلغ',cash:'نقدًا',bank:'بنك',jaib:'جيب',credit:'آجل',remittance:'حوالة'}
const inverse={pay:'receive',receive:'pay',sale:'buy',buy:'sale'}
const money=n=>n.toLocaleString('en-US')+' ر.ي'
const time=n=>new Date(n).toLocaleString('ar-YE')
const digits=s=>s.replace(/[٠-٩]/g,d=>String('٠١٢٣٤٥٦٧٨٩'.indexOf(d)))
const ref=id=>digits(val(id)).toUpperCase().replace(/\s/g,'')
let user,peer,previous='',rows=[],review,stream,key,flushing=false,scanResult,seq=0,loaded=false
const titles={home:'مركز التواصل المالي',lookup:'البحث عن مستخدم',incoming:'السندات الواردة',outgoing:'السندات الصادرة',pending:'العمليات المعلقة',account:'الحساب المشترك',backup:'النسخ الاحتياطي'}
const route=()=>Object.hasOwn(titles,location.hash.slice(1))?location.hash.slice(1):'home'
function go(page){
  if(!Object.hasOwn(titles,page))return
  if(route()===page){render();return}
  location.hash=page
}
function showRoute(){
  if(!user)return
  const page=route(),lists=['incoming','outgoing','pending'].includes(page)
  for(const el of document.querySelectorAll('[data-screen]'))el.hidden=el.dataset.screen!==page
  $('screen-lists').hidden=!lists
  $('queue').hidden=page!=='pending'
  $('screen-title').textContent=titles[page]
  for(const btn of document.querySelectorAll('#screen-nav [data-go]'))btn.setAttribute('aria-pressed',String(btn.dataset.go===page))
}
function showPeer(){
  $('choose-peer').hidden=!peer
  $('peer').textContent=peer?peer.name+' · '+({personal:'فرد',shop:'محل تجاري',supplier:'مورد'}[peer.kind]||'حساب أويو')+' · هاتف موثق':''
}
function selectPeer(d){
  reset();peer={id:d.author===user.id?d.peer:d.author,name:d.name}
  $('target').value=d.phone;showPeer();$('compose').open=true;go('lookup')
}
function renderAccounts(){
  const list=$('account-list');list.replaceChildren()
  const groups=new Map()
  for(const d of rows){
    const id=d.author===user.id?d.peer:d.author
    if(!groups.has(id))groups.set(id,[])
    groups.get(id).push(d)
  }
  const term=digits(val('account-search'))
  for(const group of groups.values()){
    const d=group[0]
    if(![d.name,d.phone].join(' ').includes(term))continue
    const card=add(list,'article','');card.className='account-card'
    add(card,'h3',d.name);add(card,'small',d.phone)
    add(card,'div','معتمدة: '+group.filter(x=>x.status==='accepted').length+' · غير معتمدة: '+group.filter(x=>x.status!=='accepted'&&x.status!=='cancelled').length)
    button(card,'عرض كشف الحساب المشترك',()=>statement(card,d)).className='primary'
    button(card,'السندات الواردة لهذا الطرف',()=>{$('search').value=d.phone;$('status-filter').value='';go('incoming')})
    button(card,'السندات الصادرة لهذا الطرف',()=>{$('search').value=d.phone;$('status-filter').value='';go('outgoing')})
    button(card,'إرسال سند أو فاتورة',()=>selectPeer(d))
  }
  if(!list.children.length)add(list,'p',loaded?'لا توجد أطراف مطابقة بعد':'جارٍ تحميل الحسابات')
}
document.querySelectorAll('[data-go]').forEach(btn=>bind(btn,()=>go(btn.dataset.go)))
on('new-doc',()=>{reset();go('lookup');$('target').focus()})
on('choose-peer',()=>{$('compose').open=true;$('compose').scrollIntoView({block:'start'})})
window.addEventListener('hashchange',()=>{render();window.scrollTo(0,0)})

function add(parent,tag,text){
  const e=document.createElement(tag);e.textContent=text;parent.append(e);return e
}
function bind(button,fn){
  button.onclick=async()=>{
    button.disabled=true;msg('')
    try{await fn()}catch(e){msg(e.message||'تعذرت العملية')}finally{button.disabled=false}
  }
}
function on(id,fn){bind($(id),fn)}
function button(parent,label,fn){const btn=add(parent,'button',label);bind(btn,fn);return btn}
async function api(op,data={}){
  const response=await fetch('/connect/api',{method:'POST',headers:{'Content-Type':'application/json'},
    body:JSON.stringify({...data,uid:user?.id,op}),signal:AbortSignal.timeout(20000)})
  const result=await response.json()
  if(!response.ok){
    if(response.status===401&&user){stream?.close();location.reload()}
    throw Object.assign(Error(result.error),{status:response.status})
  }
  return result
}
const db=new Promise((resolve,reject)=>{
  const r=indexedDB.open('oyo-connect-outbox',1)
  r.onupgradeneeded=()=>r.result.createObjectStore('queue',{keyPath:'id'})
  r.onsuccess=()=>resolve(r.result)
  r.onerror=()=>reject(r.error)
})
async function store(method,value){
  const d=await db
  return new Promise((resolve,reject)=>{
    const tx=d.transaction('queue','readwrite'),q=tx.objectStore('queue')
    const r=method==='getAll'?q.getAll():q[method](value)
    tx.oncomplete=()=>resolve(r.result)
    tx.onabort=()=>reject(tx.error)
  })
}
async function enqueue(data){
  const iv=crypto.getRandomValues(new Uint8Array(12))
  const cipher=await crypto.subtle.encrypt({name:'AES-GCM',iv},key,new TextEncoder().encode(JSON.stringify(data)))
  await store('add',{id:data.id,uid:user.id,iv,cipher})
}
async function flush(){
  if(flushing||!key)return
  flushing=true
  try{
    const list=$('queue');list.replaceChildren()
    for(const item of await store('getAll')){
      if(item.uid!==user.id)continue
      try{
        const raw=await crypto.subtle.decrypt({name:'AES-GCM',iv:item.iv},key,item.cipher)
        const data=JSON.parse(new TextDecoder().decode(raw))
        await api(data.owner?'teamSend':'send',data)
        await store('delete',item.id)
        msg('تم الإرسال، بانتظار مراجعة الطرف الآخر')
      }catch(e){
        const a=add(list,'article','إرسال غير مؤكد · '+item.id.slice(0,8)+' · '+(e.status?e.message:'تحقق من الاتصال'))
        button(a,'إعادة المحاولة',flush)
        button(a,'إزالة الطلب المحلي',async()=>{
          if(confirm('راجع الصادر أولًا. إزالة الطلب لن تلغي سندًا وصل إلى الخادم.')){await store('delete',item.id);await flush()}
        })
      }
    }
  }finally{flushing=false}
}
function describe(el,d){
  const b=d.body
  add(el,'strong',money(b.amount))
  add(el,'div',[labels[b.method],b.reference,b.note].filter(Boolean).join(' · '))
  for(const i of b.items)add(el,'div',i.name+' × '+i.qty+' — '+money(i.price))
  if(b.proofHash)button(el,'عرض الإثبات',async()=>{
    const img=add(el,'img','');img.src=(await api('proof',{id:d.id})).proof
  })
  add(el,'small',time(d.created)+' · '+d.id)
  if(b.previous)add(el,'small','تصحيح للمستند '+b.previous)
}
async function statement(el,d){
  const panel=add(el,'section','الحركة المعتمدة مع '+d.name)
  add(panel,'small','الفترة بتوقيت اليمن. الكشف مستقل عن الدفتر المحلي ولا يشمل رصيدًا افتتاحيًا سابقًا على شبكة أويو.')
  const filters=add(panel,'div','')
  const date=(title)=>{
    const label=add(filters,'label',title),input=add(label,'input','');input.type='date';return input
  }
  const from=date('من تاريخ'),to=date('إلى تاريخ')
  let report=null
  const controls=add(panel,'div',''),result=add(panel,'div','')
  const format=n=>money(n)
  const refreshStatement=async()=>{
    report=null;download.disabled=true;result.replaceChildren()
    const data=await api('statement',{peer:d.author===user.id?d.peer:d.author})
    report=statementReport(data,from.value,to.value)
    for(const [label,value] of [['رصيد التبادل قبل الفترة',report.opening],['حركة تزيد المستحق لك',report.debit],['حركة تخفض المستحق لك',report.credit],['صافي حركة الفترة',report.movement],['رصيد التبادل حتى نهاية الفترة',report.closing]])
      add(result,'div',label+' : '+format(value))
    for(const v of report.rows)add(result,'div',time(v.at)+' · '+labels[v.kind]+' · '+money(v.amount))
    if(!report.rows.length)add(result,'small','لا توجد عمليات معتمدة في الفترة')
    download.disabled=false
  }
  const apply=button(controls,'عرض وتحديث الكشف',refreshStatement)
  const download=button(controls,'تصدير CSV',()=>{
    if(!report)throw Error('حدّث الكشف أولًا')
    const a=document.createElement('a')
    a.download='OYO-statement.csv';a.href=URL.createObjectURL(new Blob([statementCsv(report)],{type:'text/csv;charset=utf-8'}))
    a.click();setTimeout(()=>URL.revokeObjectURL(a.href),30000)
  })
  // Use an explicit busy flag for date changes; a stale report must not be exported.
  let generation=0
  const load=async()=>{
    const version=++generation
    from.disabled=to.disabled=true;apply.disabled=true
    try{await refreshStatement()}finally{
      if(version===generation){from.disabled=to.disabled=false;apply.disabled=false}
    }
  }
  bind(apply,load)
  from.onchange=to.onchange=()=>{report=null;download.disabled=true;result.replaceChildren();add(result,'small','اضغط عرض وتحديث الكشف لتطبيق الفترة')}
  await load()
}
async function history(el,d){
  const data=await api('history',{id:d.id})
  const panel=add(el,'section','سجل مراجعات هذه النسخة')
  for(const event of data){
    const actor=event.actor===user.id?'أنت':d.name
    add(panel,'div',time(event.at)+' · '+actor+' · '+(event.action==='sent'?'تم الإرسال':labels[event.action]||event.action))
    if(event.reason)add(panel,'small',event.reason)
  }
  if(!data.length)add(panel,'small','لا توجد مراجعات مسجلة')
}
function render(){
  const list=$('list');list.replaceChildren()
  const incoming=d=>d.peer===user.id
  const pending=d=>!['accepted','cancelled'].includes(d.status)
  showRoute()
  $('count-in').textContent=loaded?rows.filter(d=>incoming(d)&&d.status==='pending').length:'—'
  $('count-pending').textContent=loaded?rows.filter(pending).length:'—'
  $('count-ok').textContent=loaded?rows.filter(d=>d.status==='accepted').length:'—'
  const page=route()
  if(page==='account'){renderAccounts();return}
  if(!['incoming','outgoing','pending'].includes(page))return
  const filter=page==='incoming'?incoming:page==='outgoing'?d=>!incoming(d):pending
  const from=val('list-from'),to=val('list-to'),status=val('status-filter')
  if(from&&to&&from>to){add(list,'p','تاريخ البداية بعد النهاية');return}
  for(const d of rows.filter(filter)){
    const day=new Date(d.created+10800000).toISOString().slice(0,10)
    if(status&&d.status!==status||from&&day<from||to&&day>to)continue
    const b=d.body
    if(![d.name,d.phone,b.reference,b.amount,b.note,d.id].join(' ').includes(digits(val('search'))))continue
    const a=add(list,'article','');a.dataset.status=d.status
    add(a,'h3',labels[incoming(d)?inverse[b.kind]:b.kind]+' · '+d.name+' · '+labels[d.status])
    add(a,'small',d.phone)
    describe(a,d)
    if(d.status!=='pending')add(a,'div',time(d.changed)+' '+d.reason)
    if(incoming(d)&&d.status==='pending'){
      button(a,'مراجعة واعتماد',()=>{
        review=d;$('title').textContent=d.name+' · '+labels[inverse[b.kind]]
        $('summary').replaceChildren();describe($('summary'),d)
        $('actual').value=$('actualRef').value='';$('confirm').checked=false
        $('actualBox').hidden=!b.reference;$('review').showModal()
      }).className='primary'
      for(const action of ['edit','rejected',...(b.method==='credit'?[]:['waiting'])])
        button(a,labels[action],async()=>{
          const reason=prompt('سبب القرار')
          if(reason){await api('decide',{id:d.id,digest:d.digest,action,reason});await refresh()}
        })
    }else if(!incoming(d)&&d.status==='pending'){
      button(a,'إلغاء قبل الاعتماد',async()=>{
        const reason=prompt('سبب إلغاء المستند')
        if(reason){await api('cancel',{id:d.id,digest:d.digest,reason});await refresh()}
      })
    }else if(!incoming(d)&&!['accepted','pending','cancelled'].includes(d.status)&&!rows.some(r=>r.body.previous===d.id)){
      button(a,'تصحيح وإعادة الإرسال',()=>{
        reset();previous=d.id;peer={id:d.peer,name:d.name};$('target').value=d.phone;$('target').disabled=true
        showPeer();$('type').value=b.kind;$('amount').value=b.amount
        $('method').value=b.method==='credit'?'jaib':b.method;$('reference').value=b.reference;$('note').value=b.note
        $('items').value=b.items.map(i=>[i.name,i.qty,i.price].join('|')).join('\n')
        mode();go('lookup');$('compose').open=true;msg('أعد إرفاق الإثبات للنسخة المصححة')
      })
    }
    if(d.status==='accepted')button(a,'ترحيل إلى دفتري',async()=>{
      const {code}=await api('issue',{id:d.id})
      const box=add(a,'section','')
      add(box,'small','رمز خاص صالح ٣ دقائق لا تشاركه. انسخه وافتح «ترحيل» في شاشة اختيار الحساب بأويو.')
      const input=add(box,'input','');input.readOnly=true;input.dir='ltr';input.value=code
      button(box,'نسخ الرمز',async()=>{
        input.select()
        await navigator.clipboard.writeText(code)
        msg('تم النسخ. ارجع إلى أويو لإكمال الترحيل.')
      })
      setTimeout(()=>box.remove(),180000)
    })
    button(a,'كشف مشترك',()=>statement(a,d))
    button(a,'سجل المراجعات',()=>history(a,d))
  }
  if(!list.children.length)add(list,'small',loaded?'لا توجد عمليات مطابقة':'جارٍ تحميل السندات')
}
async function refresh(){
  const n=++seq
  const data=await api('list')
  if(n!==seq)return
  rows=data;loaded=true;render()
}
async function enter(){
  user=await api('me')
  key=await crypto.subtle.importKey('raw',Uint8Array.from(atob(user.key),c=>c.charCodeAt(0)),'AES-GCM',false,['encrypt','decrypt'])
  delete user.key
  $('identity').textContent=user.name+' · '+user.phone
  $('home').hidden=false;$('auth').hidden=true;render()
  if(user.edge){
    $('scan').hidden=true
    $('suggest').textContent='أدخل المبلغ والمرجع يدويًا. الإرفاق متاح.'

    const timer=setInterval(()=>{if(!document.hidden)refresh().catch(()=>msg('تعذر تحديث الوارد'))},15000)
    stream={close:()=>clearInterval(timer)}
    document.addEventListener('visibilitychange',()=>{if(!document.hidden)refresh().catch(()=>{})})
  }else{
  stream=new EventSource('/connect/events')
  stream.addEventListener('expired',()=>{stream.close();location.reload()})
  stream.onmessage=()=>refresh().catch(()=>msg('تعذر تحديث الوارد'))
  stream.onerror=()=>msg('انقطع الاتصال، سيعاد الاتصال تلقائيًا')
  }
  await flush();await refresh();await loadTeam()
}
on('start',async()=>{await api('start',{phone:digits(val('phone'))});msg('أدخل الرمز خلال خمس دقائق')})
on('verify',async()=>{
  await api('verify',{phone:digits(val('phone')),code:digits(val('code')),name:val('name'),kind:val('kind')})
  $('code').value='';await enter()
})
on('logout',async()=>{await api('logout');stream.close();location.reload()})
window.addEventListener('pageshow',event=>{if(event.persisted)location.reload()})
$('target').oninput=()=>{peer=null;showPeer()}
on('lookup',async()=>{
  const phone=digits(val('target'));peer=null;showPeer()
  const result=await api('lookup',{phone})
  if(phone===digits(val('target'))){peer=result;showPeer()}
})
function mode(){
  const invoice=['sale','buy'].includes(val('type'))
  $('payment').hidden=invoice;$('lines').hidden=!invoice;$('refbox').hidden=val('method')==='cash'
}
$('type').onchange=$('method').onchange=mode
$('search').oninput=render
$('account-search').oninput=renderAccounts
$('list-from').onchange=$('list-to').onchange=$('status-filter').onchange=render
function reset(){
  $('send-owner').value='';previous='';peer=null;scanResult=null;$('target').disabled=false
  for(const id of ['amount','target','note','file','reference','items'])$(id).value=''
  showPeer();$('suggest').textContent='';$('compose').open=false
}
on('reset',reset)
async function picture(crop=false){
  const file=$('file').files[0]
  if(!file)return ''
  if(file.size>8000000)throw Error('اختر صورة أصغر من ٨ ميجابايت')
  const bitmap=await createImageBitmap(file)
  const scale=Math.min(1,1800/Math.max(bitmap.width,bitmap.height))
  const c=document.createElement('canvas');c.width=bitmap.width*scale;c.height=bitmap.height*scale
  c.getContext('2d').drawImage(bitmap,0,0,c.width,c.height);bitmap.close()
  if(crop){
    // Red amount on the dark Jaib receipt. A different layout may yield no suggestion.
    const out=document.createElement('canvas')
    out.width=600;out.height=308
    const ctx=out.getContext('2d')
    ctx.drawImage(c,c.width*.48,c.height*.33,c.width*.20,c.height*.05,0,0,600,308)
    const pixels=ctx.getImageData(0,0,600,308),p=pixels.data
    for(let i=0;i<p.length;i+=4)p[i]=p[i+1]=p[i+2]=p[i]-p[i+1]>50?0:255
    ctx.putImageData(pixels,0,0)
    return out.toDataURL('image/jpeg',.95)
  }
  return c.toDataURL('image/jpeg',.9)
}
$('file').onchange=()=>{scanResult=null;$('suggest').textContent=''}
on('scan',async()=>{
  const file=$('file').files[0]
  if(!file)throw Error('أرفق الإشعار أولًا')
  const result=await api('scan',{proof:await picture(),crop:val('method')==='jaib'?await picture(true):undefined})
  if(file!==$('file').files[0])return
  scanResult=result
  if(result.amount&&!val('amount'))$('amount').value=result.amount
  if(result.reference&&!val('reference'))$('reference').value=result.reference
  $('suggest').textContent='قراءة تقريبية، راجع الأصل · '+(result.reference||'لم يتضح المرجع')+' · '+(result.amount||'لم يتضح المبلغ')
})
on('send',async()=>{
  if(!peer)throw Error('ابحث عن الطرف أولًا')
  const kind=val('type'),invoice=['sale','buy'].includes(kind),amount=Number(digits(val('amount')))
  const method=invoice?'credit':val('method'),reference=invoice||method==='cash'?'':ref('reference')
  const items=invoice?val('items').split('\n').map(line=>{
    const [name,qty,price]=digits(line).split('|').map(x=>x.trim());return {name,qty:Number(qty),price:Number(price)}
  }):[]
  if(!Number.isSafeInteger(amount)||amount<=0||invoice&&items.reduce((a,i)=>a+i.qty*i.price,0)!==amount)throw Error('راجع المبلغ والأصناف')
  if(!invoice&&method!=='cash'&&!/^[A-Z0-9-]{5,60}$/.test(reference))throw Error('أدخل رقم المرجع')
  if(!invoice&&scanResult&&(scanResult.amount&&scanResult.amount!==amount||scanResult.reference&&scanResult.reference!==reference))throw Error('المبلغ أو المرجع لا يطابق القراءة، راجع الإثبات')
  const owner=val('send-owner')
  if(owner&&(previous||!['sale','receive','buy'].includes(kind)))throw Error('راجع صلاحية الإرسال باسم النشاط')
  if(!confirm($('send-owner').selectedOptions[0].textContent+' • إرسال '+labels[kind]+' إلى '+peer.name+' بقيمة '+money(amount)+'؟'))return
  const data={owner,id:crypto.randomUUID(),peer:peer.id,kind,amount,method,reference,items,note:val('note'),previous}
  data.proof=invoice?'':await picture()
  await enqueue(data);reset();go('pending');await flush();if(navigator.onLine)await refresh()
})
on('cancel',()=>$('review').close())
on('approve',async()=>{
  try{
    await api('decide',{id:review.id,digest:review.digest,action:'accepted',amount:Number(digits(val('actual'))),reference:ref('actualRef'),confirm:$('confirm').checked})
  }catch(e){alert(e.message);return}
  $('review').close();await refresh()
})
const revisions={}
on('download',async()=>{
  const scope=val('scope'),r=await api('download',{scope})
  if(!r.encrypted)return msg('لا توجد نسخة لهذا القسم')
  const a=document.createElement('a')
  a.download='OYO-'+scope+'-'+r.revision+'.oyobak'
  a.href=URL.createObjectURL(new Blob([r.encrypted]));a.click();setTimeout(()=>URL.revokeObjectURL(a.href),30000)
  revisions[scope]=r.revision
})
on('upload',async()=>{
  const scope=val('scope'),file=$('backup').files[0]
  if(!file||file.size>16800000)throw Error('اختر ملفًا مشفرًا بالحجم المسموح')
  if(!confirm('تأكيد رفع الملف لهذا الحساب والقسم؟'))return
  const r=await api('upload',{scope,encrypted:await file.text(),revision:revisions[scope]||0})
  revisions[scope]=r.revision;msg('حُفظت النسخة رقم '+r.revision)
})
window.addEventListener('online',()=>flush().then(refresh).catch(()=>msg('تعذر التحديث')))
enter().catch(e=>{if(!user)$('auth').hidden=false;if(e.status!==401)msg('خدمة الاتصال غير متاحة')})

const roles={cashier:'كاشير',purchaser:'مشتريات',observer:'مراجع',remove:'إلغاء'}
async function loadTeam(){
  const team=await api('team')
  $('management').hidden=user.kind==='personal'
  const select=$('send-owner')
  select.replaceChildren(new Option('حسابي',''))
  $('staff-list').replaceChildren()
  for(const m of team.members)add($('staff-list'),'div',m.name+' '+m.phone+' • '+roles[m.role])
  $('organizations').replaceChildren()
  for(const o of team.owners){
    const name=o.name+' '+o.phone+' • '+roles[o.role]
    if(o.role!=='observer')select.add(new Option(name,o.id))
    const panel=add($('organizations'),'article',name)
    button(panel,'ملخص الصادر المسموح',async()=>{
      const records=await api('teamList',{owner:o.id})
      panel.replaceChildren()
      add(panel,'b',name)
      for(const r of records)add(panel,'div',time(r.created)+' • '+labels[r.kind]+' • '+money(r.amount)+' • '+labels[r.status])
    })
  }
}
on('refresh-team',loadTeam)
on('assign',async()=>{
  const phone=digits(val('staff-phone')),role=val('staff-role')
  const employee=await api('lookup',{phone})
  if(!confirm(roles[role]+' • '+employee.name+' '+phone+'؟'))return
  await api('assign',{phone,role});await loadTeam()
})
on('audit-team',async()=>{
  const log=await api('teamLog')
  $('team-log').replaceChildren()
  for(const r of log)add($('team-log'),'small',time(r.at)+' • '+r.name+' • '+(roles[r.operation]||labels[r.operation])+' • '+r.target)
})
on('device-pair',async()=>{
  const {key}=await api('pair',{scope:val('device-scope')})
  const box=$('device-code');box.replaceChildren()
  const field=add(box,'input','');field.readOnly=true;field.value=key;field.dir='ltr'
  const copy=button(box,'نسخ الرمز',async()=>{field.select();await navigator.clipboard.writeText(key);msg('تم النسخ')})
  setTimeout(()=>{field.remove();copy.remove()},60000)
})
on('revoke-devices',async()=>{
  if(!confirm('إيقاف مزامنة جميع أجهزتك؟'))return
  await api('unpair');$('device-code').replaceChildren();msg('تم فصل الأجهزة')
})
