'use strict'
import {statementReport, statementCsv} from './statement.mjs'
const $=id=>document.getElementById(id),val=id=>$(id).value.trim()
const msg=s=>$('msg').textContent=s
const yemeni=id=>{const raw=digits(val(id)).replace(/[ ()-]/g,'');return /^\d{9}$/.test(raw)?'+967'+raw:raw}
const labels={reversal:'قيد عكسي',reversal_requested:'طلب عكس',reversed:'اعتماد العكس',cancelled:'ملغى',pay:'صرف',receive:'قبض',buy:'شراء آجل',sale:'بيع آجل',accepted:'معتمد',pending:'ينتظر المراجعة',rejected:'مرفوض',edit:'طلب تعديل',waiting:'لم يصل المبلغ',cash:'نقدًا',bank:'بنك',jaib:'جيب',credit:'آجل',remittance:'حوالة'}
const inverse={pay:'receive',receive:'pay',sale:'buy',buy:'sale'}
const money=n=>n.toLocaleString('en-US')+' ر.ي'
const time=n=>new Date(n).toLocaleString('ar-YE')
const digits=s=>s.replace(/[٠-٩۰-۹]/g,d=>String(d.charCodeAt(0)>1775?d.charCodeAt(0)-1776:d.charCodeAt(0)-1632))
const ref=id=>digits(val(id)).toUpperCase().replace(/\s/g,'')
let user,peer,previous='',rows=[],review,stream,key,flushing=false,scanResult,seq=0,loaded=false
const titles={all:'جميع المستندات',home:'مركز التواصل المالي',lookup:'البحث عن مستخدم',incoming:'السندات الواردة',outgoing:'السندات الصادرة',pending:'العمليات المعلقة',account:'الحساب المشترك',favorites:'المفضلة',backup:'النسخ الاحتياطي'}
const route=()=>Object.hasOwn(titles,location.hash.slice(1))?location.hash.slice(1):'home'
function go(page){
  if(!Object.hasOwn(titles,page))return
  if(route()===page){render();return}
  location.hash=page
}
function showRoute(){
  if(!user)return
  const page=route(),lists=['incoming','outgoing','pending','all'].includes(page)
  for(const el of document.querySelectorAll('[data-screen]'))el.hidden=el.dataset.screen!==page
  $('screen-lists').hidden=!lists
  $('queue').hidden=page!=='pending'
  $('screen-title').textContent=titles[page]
  for(const btn of document.querySelectorAll('#screen-nav [data-go]'))btn.setAttribute('aria-pressed',String(btn.dataset.go===page))
}
function showPeer(){
  $('peer-actions').hidden=!peer
  $('peer').textContent=peer?[peer.name,
    ({personal:'فرد',shop:'محل تجاري',supplier:'مورد'}[peer.kind]||'حساب أويو'),
    peer.hasStore?'متجر: '+peer.storeName:'',peer.favourite?'★ في المفضلة':''].filter(Boolean).join(' · '):''
  $('favorite-toggle').textContent=peer?.favourite?'إزالة من المفضلة':'إضافة إلى المفضلة'
  $('open-store').hidden=!peer?.hasStore
}

function documentText(d){
  const b=d.body,received=d.peer===user.id,kind=received?inverse[b.kind]:b.kind
  const lines=['OYO Connect',labels[kind]+' — '+labels[d.status],
    'الطرف: '+d.name+' — '+d.phone,'المبلغ: '+money(b.amount),
    b.reference?'المرجع: '+b.reference:'',b.note?'البيان: '+b.note:'','رقم المستند: '+d.id]
  for(const i of b.items)lines.push(i.name+' × '+i.qty+' — '+money(i.price)+' — مجاني '+(i.free||0)+' — خصم '+money(i.discount||0))
  return lines.filter(Boolean).join('\n')
}
function mobile(action,text,title='مستند أويو'){
  if(window.OyoAndroid?.[action]){window.OyoAndroid[action](text,title);return true}
  return false
}
async function shareText(text){
  if(mobile('share',text))return
  if(navigator.share)await navigator.share({title:'OYO Connect',text})
  else {await navigator.clipboard.writeText(text);msg('تم نسخ المستند للمشاركة')}
}
function whatsapp(text,phone=''){
  if(window.OyoAndroid?.whatsappTo&&phone){window.OyoAndroid.whatsappTo(phone,text);return}
  if(!phone&&mobile('whatsapp',text))return
  location.href='https://wa.me/'+(phone||'').replace(/[^0-9]/g,'')+'?text='+encodeURIComponent(text)
}
function sms(text,phone=''){
  if(window.OyoAndroid?.smsTo&&phone){window.OyoAndroid.smsTo(phone,text);return}
  if(!phone&&mobile('sms',text))return
  location.href='sms:'+encodeURIComponent(phone)+'?body='+encodeURIComponent(text)
}
function printElement(element,title){
  document.querySelectorAll('.print-target').forEach(x=>x.classList.remove('print-target'))
  element.classList.add('print-target');document.body.classList.add('printing')
  const clean=()=>{element.classList.remove('print-target');document.body.classList.remove('printing')}
  if(!mobile('printPage','',title)){window.addEventListener('afterprint',clean,{once:true});window.print()}
  else setTimeout(clean,1800)
}
function sharingButtons(element,d){
  const text=documentText(d)
  button(element,'طباعة / PDF',()=>printElement(element,'OYO-'+d.id.slice(0,8)))
  button(element,'مشاركة',()=>shareText(text))
  button(element,'واتساب',()=>whatsapp(text,d.phone))
  button(element,'رسالة SMS',()=>sms(text,d.phone))
}
function selectPeer(d){
  reset();peer={id:d.author===user.id?d.peer:d.author,name:d.name,phone:d.phone}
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
    button(card,'السندات الواردة لهذا الطرف',()=>openList('incoming','',d.phone))
    button(card,'السندات الصادرة لهذا الطرف',()=>openList('outgoing','',d.phone))
    button(card,'إرسال سند أو فاتورة',()=>selectPeer(d))
  }
  if(!list.children.length)add(list,'p',loaded?'لا توجد أطراف مطابقة بعد':'جارٍ تحميل الحسابات')
}
async function loadFavorites(){
  const list=$('favorite-list');list.replaceChildren()
  const items=await api('favoriteList')
  for(const f of items){
    const card=add(list,'article','');card.className='account-card'
    add(card,'h3',f.label||f.name);add(card,'small',f.phone+' · '+({personal:'فرد',shop:'محل تجاري',supplier:'مورد'}[f.kind]||'حساب أويو'))
    button(card,'بحث وإرسال',async()=>{
      $('target').value=f.phone.slice(4)
      go('lookup')
      $('lookup').click()
    }).className='primary'
    button(card,'إزالة',async()=>{await api('favoriteRemove',{phone:f.phone});await loadFavorites();if(peer?.phone===f.phone){peer.favourite=false;showPeer()}})
  }
  if(!items.length)add(list,'p','لا توجد أطراف في المفضلة بعد. ابحث برقم الهاتف ثم أضفه.')
}
const icons={
  home:'M3 10 12 3l9 7v11h-6v-7H9v7H3Z',
  lookup:'M16 16l5 5M18 10a8 8 0 1 1-16 0a8 8 0 0 1 16 0',
  incoming:'M12 3v12m-5-5 5 5 5-5M3 16v5h18v-5',
  outgoing:'M12 15V3m-5 5 5-5 5 5M3 16v5h18v-5',
  pending:'M22 12a10 10 0 1 1-20 0a10 10 0 1 1 20 0M12 6v6l4 2',
  check:'M22 12a10 10 0 1 1-20 0a10 10 0 1 1 20 0M7 12l3 3 7-7',
  account:'M2 20v-2q0-4 7-4t7 4v2M13 7a4 4 0 1 1-8 0a4 4 0 1 1 8 0M17 4q6 3 0 6m1 4q4 1 4 5v1',
  backup:'M6 18a5 5 0 0 1-1-10 7 7 0 0 1 14 1 4.5 4.5 0 0 1 0 9M12 21V11m-4 4 4-4 4 4',
  bell:'M5 10a7 7 0 0 1 14 0v4l2 3H3l2-3zM9 20q3 4 6 0',
  star:'M12 3l2.7 5.5 6.1.9-4.4 4.3 1 6.1-5.4-2.9-5.4 2.9 1-6.1L3.2 9.4l6.1-.9Z'
}
function icon(el,name){
  const node=tag=>document.createElementNS('http://www.w3.org/2000/svg',tag)
  const svg=node('svg'),path=node('path')
  for(const [k,v] of Object.entries({viewBox:'0 0 24 24',fill:'none',stroke:'currentColor','stroke-linecap':'round','stroke-linejoin':'round','stroke-width':'1.7','aria-hidden':'true'}))svg.setAttribute(k,v)
  path.setAttribute('d',icons[name]);svg.append(path);el.prepend(svg)
}
function openList(page,status='',query=''){
  $('list-from').value=$('list-to').value=''
  $('search').value=query
  $('status-filter').value=status
  if(page==='account')$('account-search').value=''
  go(page)
}
document.querySelectorAll('[data-icon]').forEach(el=>icon(el,el.dataset.icon))
document.querySelectorAll('[data-go]').forEach(btn=>bind(btn,()=>openList(btn.dataset.go,btn.dataset.status)))
function showRecent(){
  const recent=$('recent')
  recent.replaceChildren()
  for(const d of [...rows].sort((a,b)=>b.changed-a.changed).slice(0,4)){
    const received=d.peer===user.id, page=received?'incoming':'outgoing'
    const row=button(recent,'',()=>openList(page,'',d.id))
    row.className='activity'
    row.dataset.icon=page
    icon(row,page)
    const kind=received?inverse[d.body.kind]:d.body.kind
    const summary=add(row,'span',labels[kind]+' · '+d.name)
    add(summary,'small',labels[d.status]).className=d.status
    const amount=add(row,'span',money(d.body.amount))
    add(amount,'small',new Date(d.created+10800000).toISOString().slice(0,10))
  }
  if(!recent.children.length)add(recent,'div',loaded?'لا توجد حركات مشتركة بعد':'جارٍ تحميل المستندات').className='empty'
}
on('new-doc',()=>{reset();go('lookup');$('target').focus()})
on('choose-peer',()=>{$('compose').open=true;$('compose').scrollIntoView({block:'start'})})
window.addEventListener('hashchange',()=>{render();if(route()==='favorites')loadFavorites().catch(()=>{});window.scrollTo(0,0)})
on('open-store',()=>{if(peer?.phone)location.href='/store/?phone='+encodeURIComponent(peer.phone.slice(4))})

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
        msg('تم تسجيل المستند في أويو وإرساله للطرف الآخر؛ بانتظار المراجعة')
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
  for(const i of b.items)add(el,'div',i.name+' × '+i.qty+' — '+money(i.price)+' • مجاني '+(i.free||0)+' • خصم '+money(i.discount||0))
  if(b.proofHash)button(el,'عرض الإثبات',async()=>{
    const img=add(el,'img','');img.src=(await api('proof',{id:d.id})).proof
  })
  add(el,'small',time(d.created)+' · '+d.id)
  if(b.reversal)add(el,'strong','عكس سند '+b.reversal+' • لا يمثل تحويلاً جديدًا')
  if(b.beneficiary)add(el,'small','المستفيد '+b.beneficiary)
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
  button(controls,'طباعة / PDF',()=>printElement(panel,'OYO-statement'))
  button(controls,'مشاركة الكشف',()=>shareText(result.innerText))
  button(controls,'واتساب',()=>whatsapp(result.innerText))
  button(controls,'رسالة SMS',()=>sms(result.innerText))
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
  const replaced=new Set(rows.map(d=>d.body.previous).filter(Boolean))
  const pending=d=>!replaced.has(d.id)&&!['accepted','cancelled'].includes(d.status)
  showRoute()
  $('count-in').textContent=loaded?rows.filter(d=>incoming(d)&&d.status==='pending').length:'—'
  $('count-pending').textContent=loaded?rows.filter(pending).length:'—'
  $('count-ok').textContent=loaded?rows.filter(d=>d.status==='accepted').length:'—'
  $('count-peers').textContent=loaded?new Set(rows.map(d=>incoming(d)?d.author:d.peer)).size:'—'
  $('alerts').dataset.unread=String(rows.some(d=>incoming(d)&&d.status==='pending'))
  const page=route()
  if(page==='home'){showRecent();return}
  if(page==='account'){renderAccounts();return}
  if(!['incoming','outgoing','pending','all'].includes(page))return
  const filter=page==='incoming'?incoming:page==='outgoing'?d=>!incoming(d):page==='pending'?pending:()=>true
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
    sharingButtons(a,d)
    if(d.status!=='pending')add(a,'div',time(d.changed)+' '+d.reason)
    if(incoming(d)&&d.status==='pending'){
      button(a,'مراجعة واعتماد',()=>{
        review=d;$('title').textContent=d.name+' · '+labels[inverse[b.kind]]
        $('summary').replaceChildren();describe($('summary'),d)
        $('verified-box').hidden=!b.beneficiary;$('verified').value=''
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
    }else if(!incoming(d)&&!b.reversal&&!['accepted','pending','cancelled'].includes(d.status)&&!rows.some(r=>r.body.previous===d.id)){
      button(a,'تصحيح وإعادة الإرسال',()=>{
        reset();previous=d.id;peer={id:d.peer,name:d.name};$('target').value=d.phone;$('target').disabled=true
        showPeer();$('type').value=b.kind;$('amount').value=b.amount
        $('method').value=b.method==='credit'?'jaib':b.method;$('reference').value=b.reference;$('note').value=b.note
        $('items').value=b.items.map(i=>[i.name,i.qty,i.price,i.free||0,i.discount||0].join('|')).join('\n')
        mode();go('lookup');$('compose').open=true;msg('أعد إرفاق الإثبات للنسخة المصححة')
      })
    }
    const reversed=rows.find(r=>r.body.reversal===d.id&&['pending','accepted'].includes(r.status))
    if(reversed)add(a,'strong','عكس مرتبط • '+labels[reversed.status])
    if(!incoming(d)&&d.status==='accepted'&&!b.reversal&&!reversed&&['pay','receive'].includes(b.kind)){
      button(a,'طلب قيد عكسي',async()=>{
        const reason=prompt('سبب عكس كامل المبلغ في كشف Connect. راجع قيد العكس في الدفتر بعد المزامنة أو صححه يدويًا إذا كان الترحيل التلقائي معطلاً.')
        if(reason){await api('reverse',{id:d.id,digest:d.digest,reason});await refresh()}
      })
    }
    if(d.status==='accepted'&&!b.reversal&&reversed?.status!=='accepted')
      add(a,'small','اعتُمد المستند لدى الطرفين. يرحّل إلى الدفتر المحلي المرتبط عند تطابق البيانات، دون رمز.')
    button(a,'كشف مشترك',()=>statement(a,d))
    button(a,'سجل المراجعات',()=>history(a,d))
  }
  if(!list.children.length)add(list,'small',loaded?'لا توجد عمليات مطابقة':'جارٍ تحميل السندات')
}
async function refresh(){
  const n=++seq
  const data=await api('list')
  if(n!==seq)return
  if(loaded){
    const old=new Map(rows.map(r=>[r.id,r.status]))
    const events=data.filter(r=>r.status!==old.get(r.id)&&(r.peer===user.id||old.has(r.id)))
    if(events.length){
      $('live').textContent=events.length+' تحديث مالي • '+labels[events[0].status]
      if(navigator.vibrate)navigator.vibrate(70)
    }
  }
  rows=data;loaded=true;render()
  if(route()==='account')updatePushStatus()
}
async function updatePushStatus(){
  try{
    const state=await api('pushStatus')
    $('push-state').textContent=!state.pushConfigured?'إشعارات الخلفية: Firebase غير مهيأ على الخادم؛ الوارد يعمل داخل التطبيق':
      state.registered?'إشعارات الخلفية: الجهاز مسجل؛ تحقق من وصول إشعار تجريبي':
        'إشعارات الخلفية: الخادم مهيأ، لم يسجل هذا الجهاز بعد'
  }catch{$('push-state').textContent='تعذر فحص إشعارات الخلفية'}
}
async function enter(){
  user=await api('me')
  key=await crypto.subtle.importKey('raw',Uint8Array.from(atob(user.key),c=>c.charCodeAt(0)),'AES-GCM',false,['encrypt','decrypt'])
  delete user.key
  $('brand-name').textContent=user.kind==='personal'?'أويو للأفراد':'أويو للأعمال'
  $('alerts').hidden=false
  $('identity').textContent=user.name+' · '+user.phone
  $('home').hidden=false;$('auth').hidden=true;render()
  window.OyoAndroid?.enableNotifications?.()
  updatePushStatus()
  $('generate').disabled=!user.edge
  $('drive').disabled=!user.driveClient
  if(!user.driveClient)$('drive-state').textContent='لم يُضبط معرّف Google على الخادم بعد'
  if(user.edge){
    $('scan').textContent='قراءة جيب على هذا الجهاز'
    $('suggest').textContent='تعرّف محلي على الإشعار الداكن. راجع الناتج مع الأصل.'

    const timer=setInterval(()=>{if(!document.hidden)refresh().catch(()=>msg('تعذر تحديث الوارد'))},15000)
    let socket,retry,done=false
    function subscribe(){
      socket=new WebSocket((location.protocol==='https:'?'wss://':'ws://')+location.host+'/connect/live')
      socket.onopen=()=>{flush().then(refresh).catch(()=>{})};socket.onmessage=()=>refresh().catch(()=>{})
      socket.onclose=()=>{if(!done)retry=setTimeout(subscribe,10000)}
    }
    stream={close:()=>{done=true;clearInterval(timer);clearTimeout(retry);socket?.close()}}
    subscribe()
    document.addEventListener('visibilitychange',()=>{if(!document.hidden)flush().then(refresh).catch(()=>{})})
  }else{
  stream=new EventSource('/connect/events')
  stream.addEventListener('expired',()=>{stream.close();location.reload()})
  stream.onmessage=()=>refresh().catch(()=>msg('تعذر تحديث الوارد'))
  stream.onerror=()=>msg('انقطع الاتصال، سيعاد الاتصال تلقائيًا')
  }
  await flush();await refresh();await loadTeam();await loadFavorites()
}
on('login',async()=>{
  await api('login',{phone:yemeni('phone'),name:val('name'),kind:val('kind')})
  await enter()
})
on('logout',async()=>{await api('logout');stream.close();location.reload()})
window.addEventListener('pageshow',event=>{if(event.persisted)location.reload()})
let lookupDelay
$('target').oninput=()=>{
  peer=null;showPeer();clearTimeout(lookupDelay)
  if(/^\+9677\d{8}$/.test(yemeni('target')))lookupDelay=setTimeout(()=>$('lookup').click(),350)
}
on('lookup',async()=>{
  const phone=yemeni('target');if(!/^\+9677\d{8}$/.test(phone))throw Error('أدخل رقمًا يمنيًا صحيحًا من ٩ أرقام');peer=null;showPeer()
  try{
    const result=await api('lookup',{phone})
    if(phone===yemeni('target')){peer=result;showPeer()}
  }catch(e){msg(e.message||'تعذر البحث')}
})
on('favorite-toggle',async()=>{
  if(!peer)return
  if(peer.favourite){await api('favoriteRemove',{phone:peer.phone});peer.favourite=false}
  else{await api('favoriteAdd',{phone:peer.phone,label:peer.name});peer.favourite=true}
  showPeer();await loadFavorites()
})
function mode(){
  const invoice=['sale','buy'].includes(val('type'))
  $('beneficiary-box').hidden=invoice||val('method')!=='jaib'
  $('payment').hidden=invoice;$('lines').hidden=!invoice;$('refbox').hidden=val('method')==='cash'
}
$('type').onchange=$('method').onchange=mode
$('search').oninput=render
$('account-search').oninput=renderAccounts
$('list-from').onchange=$('list-to').onchange=$('status-filter').onchange=render
function reset(){
  $('send-owner').value='';previous='';peer=null;scanResult=null;$('target').disabled=false
  for(const id of ['amount','target','note','file','reference','items','beneficiary'])$(id).value=''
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
async function readJaib(){
  const root=location.origin+'/connect/runtime/'
  const {default:T}=await import('/connect/runtime/tesseract.esm.min.js')
  const w=await T.createWorker('eng',1,{langPath:root.slice(0,-1),workerPath:root+'worker.min.js',
    corePath:root+'tesseract-core-lstm.wasm.js',workerBlobURL:false})
  try{
    const bitmap=await createImageBitmap($('file').files[0])
    const field=async(x,y,width,height,red=false)=>{
      const c=document.createElement('canvas')
      c.width=Math.round(width*2250);c.height=Math.round(height*4600)
      const ctx=c.getContext('2d',{willReadFrequently:true})
      ctx.drawImage(bitmap,x*bitmap.width,y*bitmap.height,width*bitmap.width,height*bitmap.height,0,0,c.width,c.height)
      const data=ctx.getImageData(0,0,c.width,c.height),p=data.data
      for(let i=0;i<p.length;i+=4){
        const v=(red?p[i]-p[i+1]>52:p[i]>148)?0:255
        p[i]=p[i+1]=p[i+2]=v
      }
      ctx.putImageData(data,0,0)
      await w.setParameters({tessedit_pageseg_mode:'7',tessedit_char_whitelist:red?'0123456789,':'0123456789'})
      const result=(await w.recognize(c)).data
      return result.text.trim().replaceAll(',','')
    }
    const a=await field(.49,.34,.19,.035,true)
    const r=await field(.085,.402,.31,.034)
    const n=await field(.084,.588,.22,.032)
    bitmap.close()
    return {amount:/^[1-9]\d{0,11}$/.test(a)?Number(a):undefined,reference:/^\d{11,24}$/.test(r)?r:undefined,
      beneficiary:/^7\d{8}$/.test(n)?'+967'+n:undefined}
  }finally{await w.terminate()}
}

$('file').onchange=()=>{
  scanResult=null;$('suggest').textContent=''
  if(user?.edge&&val('method')==='jaib'&&$('file').files[0])$('scan').click()
}
on('scan',async()=>{
  const file=$('file').files[0]
  if(!file)throw Error('أرفق الإشعار أولًا')
  if(file.size>8000000)throw Error('حجم الصورة كبير')
  if(user.edge&&val('method')!=='jaib')throw Error('القراءة المحلية لإشعارات جيب')
  const result=user.edge?await readJaib():await api('scan',{proof:await picture(),crop:val('method')==='jaib'?await picture(true):undefined})
  if(file!==$('file').files[0])return
  scanResult=result
  if(result.beneficiary&&!val('beneficiary'))$('beneficiary').value=result.beneficiary
  if(result.amount&&!val('amount'))$('amount').value=result.amount
  if(result.reference&&!val('reference'))$('reference').value=result.reference
  $('suggest').textContent='قراءة تقريبية، راجع الأصل · '+(result.reference||'لم يتضح المرجع')+' · '+(result.amount||'لم يتضح المبلغ')+' · '+(result.beneficiary||'طابق المستفيد يدويًا')
})
on('send',async()=>{
  if($('scan').disabled)throw Error('انتظر اكتمال القراءة')
  if(!peer)throw Error('ابحث عن الطرف أولًا')
  const kind=val('type'),invoice=['sale','buy'].includes(kind),amount=Number(digits(val('amount')))
  const method=invoice?'credit':val('method'),reference=invoice||method==='cash'?'':ref('reference')
  const items=invoice?val('items').split('\n').map(line=>{
    const [name,qty,price,free=0,discount=0,...extra]=digits(line).split('|').map(x=>x.trim())
    if(extra.length||!name||![qty,price,free,discount].every(x=>Number.isSafeInteger(Number(x))&&Number(x)>=0)||!Number(qty)||Number(qty)*Number(price)<=Number(discount))throw Error('راجع كمية وسعر وخصم كل صنف')
    return {name,qty:Number(qty),price:Number(price),free:Number(free),discount:Number(discount)}
  }):[]
  if(!Number.isSafeInteger(amount)||amount<=0||invoice&&items.reduce((a,i)=>a+i.qty*i.price-i.discount,0)!==amount)throw Error('راجع المبلغ والأصناف')
  if(!invoice&&method!=='cash'&&!/^[A-Z0-9-]{5,60}$/.test(reference))throw Error('أدخل رقم المرجع')
  if(!invoice&&scanResult&&(scanResult.amount&&scanResult.amount!==amount||scanResult.reference&&scanResult.reference!==reference))throw Error('المبلغ أو المرجع لا يطابق القراءة، راجع الإثبات')
  const beneficiary=method==='jaib'?yemeni('beneficiary'):undefined
  if(method==='jaib'&&(!beneficiary||scanResult?.beneficiary&&beneficiary!==scanResult.beneficiary))throw Error('تحقق من رقم المستفيد في الإشعار')
  const owner=val('send-owner')
  if(owner&&(previous||!['sale','receive','buy'].includes(kind)))throw Error('راجع صلاحية الإرسال باسم النشاط')
  // OYO-SYNC-01: explicit confirmation naming the beneficiary, number, operation,
  // amount and note before anything is queued or delivered.
  const summary=$('send-summary');summary.replaceChildren()
  for(const [label,value] of [
    ['المستفيد',peer.name],['رقمه',peer.phone],['نوع العملية',labels[kind]],
    ['المبلغ',money(amount)],['البيان',val('note')||'—'],
    ['العملة','الريال اليمني'],['الإرسال باسم',$('send-owner').selectedOptions[0].textContent]
  ]){
    const row=add(summary,'div','');add(row,'small',label);add(row,'strong',value)
  }
  pendingSend={owner,beneficiary,reading:method==='jaib'?scanResult:undefined,
    id:crypto.randomUUID(),peer:peer.id,kind,amount,method,reference,items,note:val('note'),previous,invoice}
  $('send-confirm').showModal()
})
let pendingSend=null
on('send-back',()=>{pendingSend=null;$('send-confirm').close()})
on('send-go',async()=>{
  if(!pendingSend)return
  const data=pendingSend;pendingSend=null;$('send-confirm').close()
  try{
    data.proof=data.invoice?'':await picture()
    delete data.invoice
    await enqueue(data);reset();go('pending');await flush();if(navigator.onLine)await refresh()
  }catch(e){alert(e.message||'تعذر الإرسال')}
})
on('cancel',()=>$('review').close())
on('approve',async()=>{
  try{
    await api('decide',{id:review.id,digest:review.digest,action:'accepted',beneficiary:yemeni('verified'),amount:Number(digits(val('actual'))),reference:ref('actualRef'),confirm:$('confirm').checked})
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
  for(const o of team.owners){
    const name=o.name+' '+o.phone+' • '+roles[o.role]
    if(o.role!=='observer')select.add(new Option(name,o.id))
  }
}
on('refresh-team',loadTeam)
on('assign',async()=>{
  const phone=yemeni('staff-phone'),role=val('staff-role')
  const employee=await api('lookup',{phone})
  if(!confirm(roles[role]+' • '+employee.name+' '+phone+'؟'))return
  await api('assign',{phone,role});await loadTeam()
})
on('audit-team',async()=>{
  const log=await api('teamLog')
  $('team-log').replaceChildren()
  for(const r of log)add($('team-log'),'small',time(r.at)+' • '+r.name+' • '+(roles[r.operation]||labels[r.operation])+' • '+r.target)
})
async function archive(previous){
  const scope=val('scope')
  const {encrypted,revision}=await api('archive',{scope,previous})
  if(!encrypted)return msg('لا توجد نسخة لهذا الإصدار')
  const link=document.createElement('a')
  link.download='OYO-'+scope+'-'+revision+'.oyobak'
  link.href=URL.createObjectURL(new Blob([encrypted]))
  link.click();setTimeout(()=>URL.revokeObjectURL(link.href),30000)
}
on('latest',()=>archive(false))
on('prior',()=>archive(true))

// The Drive bearer never enters the ledger, storage, logs or the Connect API.
let driveSession,driveWindow,driveNonce,driveTimer
function stopDrive(){
  driveSession=driveNonce=null;clearInterval(driveTimer)
  driveWindow?.close();driveWindow=null
  $('drive-state').textContent='توقف النسخ لهذا المتصفح'
}
on('stop-drive',stopDrive)
window.addEventListener('pagehide',stopDrive)
on('drive',()=>{
  if(!user.driveClient)throw Error('اضبط GOOGLE_CLIENT_ID في الخادم')
  stopDrive()
  driveNonce=crypto.randomUUID()
  const params=new URLSearchParams({client_id:user.driveClient,redirect_uri:location.origin+'/connect/drive-callback',
    response_type:'token',scope:'https://www.googleapis.com/auth/drive.file',state:driveNonce,prompt:'select_account'})
  driveWindow=window.open('https://accounts.google.com/o/oauth2/v2/auth?'+params,'_blank','popup,width=540,height=690')
  if(!driveWindow)throw Error('اسمح بفتح نافذة تفويض Google في المتصفح')
  $('drive-state').textContent='بانتظار تفويض Google'
})
window.addEventListener('message',event=>{
  if(!driveNonce||event.origin!==location.origin||event.source!==driveWindow||event.data?.state!==driveNonce)return
  const token=event.data.access_token,seconds=Number(event.data.expires_in)
  stopDrive()
  if(!token||!Number.isFinite(seconds)||seconds<30)return msg('تعذّر تفويض Google Drive')
  driveSession={token,scope:val('scope'),known:0,until:Date.now()+Math.min(seconds-20,3600)*1000}
  driveTimer=setInterval(saveDrive,60000);saveDrive()
})
async function saveDrive(){
  const s=driveSession
  if(!s||s.busy)return
  if(Date.now()>=s.until)return stopDrive()
  s.busy=true
  const show=value=>{if(s===driveSession)$('drive-state').textContent=value}
  try{
    const {revision,encrypted}=await api('archive',{scope:s.scope,known:s.known})
    if(!revision)return show('بانتظار المزامنة الأولى')
    if(!encrypted||s!==driveSession)return
    const data=new FormData()
    const name='OYO-'+user.id.slice(0,8)+'-'+s.scope+'-v'+revision+'.oyobak'
    data.append('metadata',new Blob([JSON.stringify({name})],{type:'application/json'}))
    data.append('file',new Blob([encrypted],{type:'application/octet-stream'}),name)
    const r=await fetch('https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id',{
      method:'POST',headers:{Authorization:'Bearer '+s.token},body:data,credentials:'omit',redirect:'error',signal:AbortSignal.timeout(60000)})
    if(!r.ok||!(await r.json()).id)throw Error()
    s.known=revision
    show('حُفظت النسخة المشفرة '+name)
  }catch{show('لم يكتمل النسخ إلى Drive. ستتم إعادة المحاولة.')}
  finally{s.busy=false}
}

let engine
async function unload(){
  const old=engine;engine=null
  if(old)await old.exit()
}
on('unload',async()=>{await unload();$('answer').textContent='';$('gguf').value=''})
$('gguf').onchange=()=>unload().catch(()=>{})
on('generate',async()=>{
  const file=$('gguf').files[0],question=val('question')
  if(!file||!question||await file.slice(0,4).text()!=='GGUF')throw Error('اختر نموذج GGUF واكتب السؤال')
  if(!loaded)throw Error('انتظر تحميل الكشف')
  $('gguf').disabled=$('unload').disabled=true
  try{
    const totals={receive:0n,pay:0n,sale:0n,buy:0n}
    for(const r of rows)if(r.status==='accepted'){
      const kind=r.author===user.id?r.body.kind:inverse[r.body.kind]
      totals[kind]+=BigInt(r.body.amount)
    }
    const facts=Object.entries(totals).map(([k,v])=>labels[k]+' '+v).join('، ')
    $('answer').textContent='تحميل النموذج على الجهاز…'
    if(!engine){
      const {Wllama}=await import('/connect/runtime/wllama.js')
      engine=new Wllama({'single-thread/wllama.wasm':location.origin+'/connect/runtime/wllama.wasm'},{suppressNativeLog:true})
      await engine.loadModel([file],{n_ctx:1024,n_threads:1})
    }
    $('answer').textContent='توليد الإجابة…'
    const messages=[{role:'system',content:'أجب باختصار بالعربية. هذه حركات إجمالية بالريال اليمني تشمل القيود العكسية. لا تستنتج الربح أو رصيد الصندوق منها. لا تخترع أرقامًا. '+facts},
      {role:'user',content:question}]
    const result=await engine.createChatCompletion(messages,{nPredict:160,sampling:{temp:0.2}})
    $('answer').textContent=facts+' — '+result
  }catch{
    await unload().catch(()=>{})
    $('answer').textContent='تعذر تشغيل نموذج المحادثة. تحقق من توافق الملف وذاكرة الجهاز.'
  }finally{$('gguf').disabled=$('unload').disabled=false}
})
