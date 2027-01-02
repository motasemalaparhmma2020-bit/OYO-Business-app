/* OYO Admin OS V1.0 — 12 RTL screens bound to the live Cloudflare Worker API. */
let token = sessionStorage.getItem('oyo_adm') || ''
let me = null
let screen = 'home'
let selectedSubscriber = ''
let selectedTicket = ''
let proofData = ''
let state = { reqFilter: 'pending', colFilter: 'all', subFilter: 'all', auditFilter: '' }

const $ = id => document.getElementById(id)
const esc = v => String(v ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]))
const rials = m => Math.round((Number(m || 0) / 100)).toLocaleString('en-US') + ' ر.ي'
const date = ms => ms ? new Date(ms).toLocaleDateString('ar-EG') : '—'
const badge = s => ({ pending: ['wait', 'معلّق'], recorded: ['wait', 'مسجّل'], matched: ['info', 'مطابق'], approved: ['ok', 'معتمد'], active: ['ok', 'نشط'], rejected: ['no', 'مرفوض'], cancelled: ['no', 'ملغي'], closed: ['info', 'مغلق'], renewed: ['ok', 'مجدد'] }[s] || ['info', s || '—'])
const bdg = s => { const [c, t] = badge(s); return `<span class="badge ${c}">${esc(t)}</span>` }
const rialsInput = id => Math.round(Number($(id).value || 0) * 100)

function toast(msg) {
  const el = $('toast'); el.textContent = msg; el.classList.remove('hidden')
  setTimeout(() => el.classList.add('hidden'), 3200)
}
async function api(op, fields = {}) {
  const r = await fetch('/connect/api', {
    method: 'POST', headers: { 'content-type': 'application/json' },
    body: JSON.stringify({ op, adminToken: token, ...fields })
  })
  const v = await r.json().catch(() => ({}))
  if (r.status === 401) { doLogout(true); throw new Error('انتهت الجلسة، سجّل الدخول مجددًا') }
  if (!r.ok) throw new Error(v.error || 'تعذر إكمال الطلب')
  return v
}
async function run(fn) { try { await fn() } catch (e) { toast(e.message) } }

async function doLogin() {
  const u = $('user').value.trim(), p = $('pass').value
  $('loginErr').textContent = ''
  await run(async () => {
    const v = u ? await api('adm.login', { username: u, password: p }) : await api('adm.login', { secret: p })
    token = v.token; sessionStorage.setItem('oyo_adm', token)
    me = await api('adm.me')
    $('login').classList.add('hidden'); $('shell').classList.remove('hidden')
    $('whoami').textContent = v.name || 'حسابي'
    render()
  })
  if ($('shell').classList.contains('hidden')) $('loginErr').textContent = 'تحقق من بيانات الدخول'
}
async function doLogout(expired = false) {
  await run(() => api('adm.logout')).catch(() => {})
  token = ''; me = null; sessionStorage.removeItem('oyo_adm')
  $('shell').classList.add('hidden'); $('login').classList.remove('hidden')
  if (expired) $('loginErr').textContent = 'انتهت الجلسة، سجّل الدخول مجددًا'
}

const NAV = [
  ['home', 'الرئيسية', '🏠'], ['subscribers', 'المشتركون', '👥'], ['collections', 'المالية', '🪙'],
  ['support', 'الدعم', '🎧'], ['permissions', 'حسابي', '👤']
]
function renderNav() {
  $('nav').innerHTML = NAV.map(([k, t, i]) => `<button class="${screen === k ? 'on' : ''}" onclick="go('${k}')"><span>${i}</span>${t}</button>`).join('')
}
function go(s, id = '') {
  screen = s
  if (s === 'profile') selectedSubscriber = id
  if (s === 'support' && id) selectedTicket = id
  render()
  window.scrollTo(0, 0)
}
const TITLES = {
  home: 'الرئيسية', subscribers: 'المشتركون', collections: 'التحصيلات', review: 'مراجعة الدفع',
  employees: 'الموظفون', permissions: 'صلاحيات الموظف', support: 'مركز الدعم', finance: 'المالية',
  profile: 'ملف المشترك', packages: 'الباقات والاشتراكات', expense: 'تسجيل مصروف', audit: 'سجل الرقابة'
}
async function render() {
  $('pageTitle').textContent = TITLES[screen] || 'OYO Admin'
  renderNav()
  const fn = {
    home: viewHome, subscribers: viewSubscribers, collections: viewCollections, review: viewReview,
    employees: viewEmployees, permissions: viewPermissions, support: viewSupport, finance: viewFinance,
    profile: viewProfile, packages: viewPackages, expense: viewExpense, audit: viewAudit
  }[screen]
  await run(() => fn())
}

/* 01 — الرئيسية */
async function viewHome() {
  const d = await api('adm.dashboard')
  const reqs = await api('adminRequests')
  const cols = await api('adm.collections')
  const pending = (Array.isArray(reqs) ? reqs : []).filter(r => r.status === 'pending').slice(0, 4)
  const reviewCols = (Array.isArray(cols) ? cols : []).filter(c => ['recorded', 'matched'].includes(c.status)).slice(0, 4)
  $('alertDot').style.display = (d.review + d.pending) > 0 ? '' : 'none'
  $('view').innerHTML = `
    <div class="hero"><div class="lbl">تحصيلات هذا الشهر (معتمدة)</div><div class="val">${rials(d.collected)}</div><div class="lbl">مرحبًا، ${esc(me?.name || 'المالك')}</div></div>
    <div class="grid2">
      <div class="kpi w"><div class="t">طلبات معلقة</div><div class="v">${d.pending}</div></div>
      <div class="kpi b"><div class="t">المشتركون النشطون</div><div class="v">${d.active}</div></div>
      <div class="kpi g"><div class="t">صافي النتيجة</div><div class="v">${rials(d.net)}</div></div>
      <div class="kpi r"><div class="t">المصروفات</div><div class="v">${rials(d.expenses)}</div></div>
      <div class="kpi w"><div class="t">تذاكر مفتوحة</div><div class="v">${d.openTickets}</div></div>
      <div class="kpi w"><div class="t">اشتراكات قاربت الانتهاء</div><div class="v">${d.expiring}</div></div>
    </div>
    <h2>خدمات سريعة</h2>
    <div class="services">
      ${[['employees','👤','الموظفون'],['collections','🪙','التحصيلات'],['subscribers','👥','المشتركون'],['finance','📊','التقارير'],['expense','🧾','المصروفات'],['support','🎧','الدعم الفني'],['audit','🛡️','الرقابة'],['packages','📦','الباقات'],['reviews','🏷️','خصومات']]
        .map(([k,i,t]) => `<button class="svc" onclick="go('${k === 'reviews' ? 'packages' : k}')"><span>${i}</span>${t}</button>`).join('')}
    </div>
    <h2>يحتاج إلى مراجعتك</h2>
    <div class="card">
      ${pending.map(r => `<div class="row"><div class="main"><div class="name">${esc(r.name || r.uid)}</div><div class="meta">${esc(r.plan)} · ${esc(r.transfer || 'بدون مرجع')}</div></div><div class="price">${rials(r.price)}</div><button class="btn p sm" onclick="go('review')">مراجعة</button></div>`).join('')}
      ${reviewCols.map(c => `<div class="row"><div class="main"><div class="name">${esc(c.reference)}</div><div class="meta">${bdg(c.status)} · ${esc(c.method)}</div></div><div class="price">${rials(c.amount)}</div><button class="btn g sm" onclick="go('collections')">مطابقة</button></div>`).join('')}
      ${!pending.length && !reviewCols.length ? '<div class="empty">لا توجد مراجعات معلقة</div>' : ''}
    </div>`
}

/* 02 — المشتركون */
async function viewSubscribers() {
  const rows = await api('adm.subscribers', { q: state.subQuery || '', status: state.subFilter })
  $('view').innerHTML = `
    <div class="search"><input id="subQ" placeholder="ابحث بالاسم أو الهاتف أو المعرف" value="${esc(state.subQuery || '')}" oninput="state.subQuery=this.value;clearTimeout(window._t);window._t=setTimeout(viewSubscribers,300)"></div>
    <div class="tabs">${[['all','الكل'],['active','نشط'],['stopped','متوقف']].map(([k,t]) => `<button class="${state.subFilter===k?'on':''}" onclick="state.subFilter='${k}';viewSubscribers()">${t}</button>`).join('')}</div>
    <button class="btn p full" onclick="showSubscriberForm()">+ إضافة مشترك</button>
    <div id="subForm" class="card hidden"></div>
    <div class="card">
      ${rows.map(r => `<div class="row" onclick="go('profile','${esc(r.id)}')"><div class="main"><div class="name">${esc(r.shop_name || r.name || 'بدون اسم')} ${r.activeSubs ? '<span class="badge ok">نشط</span>' : '<span class="badge">متوقف</span>'}</div><div class="meta">${esc(r.phone || '')} · ${esc(r.plan || 'بدون باقة')} · ينتهي ${date(r.end)}</div></div><span>‹</span></div>`).join('') || '<div class="empty">لا يوجد مشتركون مطابقون</div>'}
    </div>`
}
function showSubscriberForm(id = '') {
  const el = $('subForm'); el.classList.remove('hidden')
  el.innerHTML = `<h2>${id ? 'تعديل المشترك' : 'إضافة مشترك'}</h2>
    <div class="field"><label>الاسم</label><input id="fName"></div>
    <div class="field"><label>الهاتف (+9677XXXXXXXX)</label><input id="fPhone" dir="ltr"></div>
    <div class="field"><label>اسم المنشأة</label><input id="fShop"></div>
    <div class="field"><label>النشاط</label><input id="fAct"></div>
    <div class="field"><label>المحافظة</label><input id="fGov"></div>
    <div class="flex"><button class="btn p" onclick="saveSubscriber('${esc(id)}')">حفظ</button> <button class="btn g" onclick="document.getElementById('subForm').classList.add('hidden')">إلغاء</button></div>`
}
async function saveSubscriber(id) {
  await run(async () => {
    await api('adm.subscriberSave', { id, name: $('fName').value.trim(), phone: $('fPhone').value.trim(), shopName: $('fShop').value.trim(), activity: $('fAct').value.trim(), governorate: $('fGov').value.trim() })
    toast('تم حفظ بيانات المشترك'); $('subForm').classList.add('hidden'); viewSubscribers()
  })
}

/* 09 — ملف المشترك */
async function viewProfile() {
  const d = await api('adm.subscriber', { id: selectedSubscriber })
  const u = d.user
  $('view').innerHTML = `
    <div class="card" style="text-align:center"><span class="badge ${u.kind === 'personal' ? 'info' : 'ok'}">${u.kind === 'personal' ? 'فردي' : 'منشأة تجارية'}</span>
      <h2 style="margin:6px 0">${esc(u.shop_name || u.name || 'مشترك')}</h2><div class="meta">${esc(u.name || '')} · ${esc(u.phone || '')} · ${esc(u.id)}</div>
      <div class="grid2"><div class="kpi"><div class="t">الباقة الحالية</div><div class="v" style="font-size:16px">${esc(d.subscriptions.find(s => s.status === 'active')?.plan || '—')}</div></div>
      <div class="kpi"><div class="t">تاريخ الانتهاء</div><div class="v" style="font-size:16px">${date(d.subscriptions.find(s => s.status === 'active')?.end)}</div></div></div>
      <div class="grid2"><button class="btn p" onclick="showSubscriberForm('${esc(u.id)}');document.getElementById('subForm').classList.remove('hidden')">تعديل البيانات</button>
      <button class="btn g" onclick="go('collections')">تسجيل تحصيل</button></div>
    </div>
    <h2>سجل الاشتراكات</h2><div class="card">
      ${d.subscriptions.map(s => `<div class="row"><div class="main"><div class="name">${esc(s.plan)} · ${s.months} شهر</div><div class="meta">${date(s.start)} → ${date(s.end)}</div></div><div class="price">${rials(s.price)}</div>${bdg(s.status)}</div>`).join('') || '<div class="empty">لا توجد اشتراكات</div>'}
    </div>
    <h2>المدفوعات والتحصيلات</h2><div class="card">
      ${d.collections.map(c => `<div class="row"><div class="main"><div class="name">${esc(c.reference)}</div><div class="meta">${date(c.created)}</div></div><div class="price">${rials(c.amount)}</div>${bdg(c.status)}</div>`).join('') || '<div class="empty">لا توجد تحصيلات</div>'}
    </div>
    <h2>طلبات الدعم</h2><div class="card">
      ${d.tickets.map(t => `<div class="row"><div class="main"><div class="name">${esc(t.subject)}</div><div class="meta">${esc(t.id)}</div></div>${bdg(t.status)}<button class="btn g sm" onclick="go('support','${esc(t.id)}')">فتح</button></div>`).join('') || '<div class="empty">لا تذاكر</div>'}
    </div>`
}
// allow inline form on profile
const _origShowSubscriberForm = showSubscriberForm
showSubscriberForm = function (id = '') {
  const host = screen === 'profile' ? document.createElement('div') : null
  if (host) { host.id = 'subForm'; $('view').prepend(host) }
  _origShowSubscriberForm(id)
}

/* 03 — التحصيلات */
async function viewCollections() {
  const rows = await api('adm.collections', { status: state.colFilter })
  const subs = await api('adm.subscribers', { status: 'all' })
  const funds = await api('adm.funds')
  $('view').innerHTML = `
    <div class="tabs">${[['all','الكل'],['recorded','مسجّل'],['matched','مطابق'],['approved','معتمد'],['rejected','مرفوض']].map(([k,t]) => `<button class="${state.colFilter===k?'on':''}" onclick="state.colFilter='${k}';viewCollections()">${t}</button>`).join('')}</div>
    <div class="card"><h2>تسجيل تحصيل جديد</h2>
      <div class="field"><label>المشترك</label><select id="cUid">${subs.map(s => `<option value="${esc(s.id)}">${esc(s.shop_name || s.name || s.phone)} — ${esc(s.phone || '')}</option>`).join('')}</select></div>
      <div class="grid2"><div class="field"><label>المبلغ (ريال)</label><input id="cAmount" type="number" min="1"></div>
      <div class="field"><label>رقم الحوالة / المرجع</label><input id="cRef" dir="ltr"></div></div>
      <div class="grid2"><div class="field"><label>الوسيلة</label><select id="cMethod"><option value="bank">بنك</option><option value="jaib">جيب</option><option value="cash">نقدًا</option></select></div>
      <div class="field"><label>الصندوق عند الاعتماد</label><select id="cFund">${funds.map(f => `<option>${esc(f.name)}</option>`).join('')}</select></div></div>
      <button class="btn p full" onclick="recordCollection('${esc($('cFund')?.value || '')}')">تسجيل التحصيل</button>
    </div>
    <div class="card">
      ${rows.map(c => `<div class="row"><div class="main"><div class="name">${esc(c.name || c.uid)} · <span dir="ltr">${esc(c.reference)}</span></div><div class="meta">${date(c.created)} · ${esc(c.method)} ${bdg(c.status)}</div></div>
        <div class="price">${rials(c.amount)}</div>
        ${c.status === 'recorded' ? `<button class="btn g sm" onclick="matchCollection('${esc(c.id)}')">مطابقة</button>` : ''}
        ${c.status === 'matched' ? `<button class="btn ok sm" onclick="approveCollection('${esc(c.id)}')">اعتماد</button> <button class="btn d sm" onclick="rejectCollection('${esc(c.id)}')">رفض</button>` : ''}
      </div>`).join('') || '<div class="empty">لا توجد تحصيلات</div>'}
    </div>`
}
async function recordCollection() {
  await run(async () => {
    await api('adm.collectionRecord', { uid: $('cUid').value, amount: rialsInput('cAmount'), reference: $('cRef').value.trim(), method: $('cMethod').value })
    toast('تم تسجيل التحصيل بانتظار المطابقة'); viewCollections()
  })
}
async function matchCollection(id) { await run(async () => { await api('adm.collectionMatch', { id }); toast('تمت المطابقة'); viewCollections() }) }
async function approveCollection(id) {
  await run(async () => { await api('adm.collectionApprove', { id, fund: $('cFund')?.value || 'الصندوق الرئيسي' }); toast('تم الاعتماد النهائي وإضافة الرصيد'); viewCollections() })
}
async function rejectCollection(id) {
  const reason = prompt('سبب رفض التحصيل:'); if (!reason) return
  await run(async () => { await api('adm.collectionReject', { id, reason }); toast('تم رفض التحصيل'); viewCollections() })
}

/* 04 — مراجعة الدفع */
async function viewReview() {
  const all = await api('adminRequests')
  const rows = all.filter(r => state.reqFilter === 'all' || r.status === state.reqFilter)
  $('view').innerHTML = `
    <div class="tabs">${[['pending','معلّق'],['approved','معتمد'],['rejected','مرفوض'],['all','الكل']].map(([k,t]) => `<button class="${state.reqFilter===k?'on':''}" onclick="state.reqFilter='${k}';viewReview()">${t}</button>`).join('')}</div>
    <div class="card">
      ${rows.map(r => `<div class="row"><div class="main"><div class="name">${esc(r.name || r.uid)} · ${esc(r.plan)}</div><div class="meta">${esc(r.transfer || '—')} · ${date(r.created)} ${bdg(r.status)}</div></div>
        <div class="price">${rials(r.price)}</div>
        ${r.status === 'pending' ? `<button class="btn p sm" onclick="showProof('${esc(r.id)}')">الإثبات</button> <button class="btn ok sm" onclick="decideReq('${esc(r.id)}','approved')">اعتماد</button> <button class="btn d sm" onclick="decideReq('${esc(r.id)}','rejected')">رفض</button>` : ''}
      </div>`).join('') || '<div class="empty">لا توجد طلبات</div>'}
    </div>
    <div id="proofBox" class="card hidden"></div>`
}
async function showProof(id) {
  await run(async () => {
    const p = await api('adminProof', { id }); proofData = p.data
    const box = $('proofBox'); box.classList.remove('hidden')
    box.innerHTML = `<h2>إثبات الدفع</h2><img class="proof" src="${esc(proofData)}" alt="إثبات الدفع">`
    box.scrollIntoView({ behavior: 'smooth' })
  })
}
async function decideReq(id, action) {
  let reviewNote = ''
  if (action === 'rejected') { reviewNote = prompt('سبب الرفض:') || ''; if (!reviewNote) return }
  await run(async () => { await api('adminDecide', { id, action, reviewNote }); toast(action === 'approved' ? 'تم الاعتماد وتفعيل الاشتراك' : 'تم رفض الطلب'); viewReview() })
}

/* 05 — الموظفون */
async function viewEmployees() {
  const rows = await api('adm.employees')
  const roles = await api('adm.roles')
  $('view').innerHTML = `
    <div class="grid2"><div class="kpi b"><div class="t">إجمالي الموظفين</div><div class="v">${rows.length}</div></div>
    <div class="kpi g"><div class="t">نشط</div><div class="v">${rows.filter(r => r.active).length}</div></div></div>
    <div class="card"><h2>إضافة موظف</h2>
      <div class="grid2"><div class="field"><label>اسم المستخدم</label><input id="eUser" dir="ltr"></div><div class="field"><label>الاسم</label><input id="eName"></div></div>
      <div class="grid2"><div class="field"><label>الدور الوظيفي</label><select id="eRole">${roles.filter(r => r.role !== 'owner').map(r => `<option value="${esc(r.role)}">${esc(r.role)}</option>`).join('')}</select></div>
      <div class="field"><label>كلمة المرور (٨ أحرف+)</label><input id="ePass" type="password"></div></div>
      <button class="btn p full" onclick="saveEmployee()">+ إضافة موظف</button>
    </div>
    <div class="card">${rows.map(e => `<div class="row"><div class="main"><div class="name">${esc(e.name)} ${e.active ? '<span class="badge ok">نشط</span>' : '<span class="badge no">معطّل</span>'}</div><div class="meta">${esc(e.username)} · ${esc(e.role)}</div></div>
      <button class="btn g sm" onclick="go('permissions')">الصلاحيات</button> ${e.active ? `<button class="btn d sm" onclick="disableEmployee('${esc(e.id)}')">إيقاف</button>` : ''}</div>`).join('') || '<div class="empty">لا يوجد موظفون بعد</div>'}</div>`
}
async function saveEmployee() {
  await run(async () => {
    await api('adm.employeeUpsert', { username: $('eUser').value.trim(), name: $('eName').value.trim(), role: $('eRole').value, password: $('ePass').value })
    toast('تم إنشاء الموظف'); viewEmployees()
  })
}
async function disableEmployee(id) {
  if (!confirm('إيقاف حساب الموظف وإلغاء جميع جلساته؟')) return
  await run(async () => { await api('adm.employeeDelete', { id }); toast('تم إيقاف الحساب'); viewEmployees() })
}

/* 06 — صلاحيات الموظف */
const PERM_LABELS = {
  'view.subscribers': 'عرض المشتركين', 'view.subscribers.limited': 'عرض محدود للمشتركين', 'edit.subscribers': 'تعديل المشتركين',
  'create.subscriber': 'إضافة مشترك', 'view.requests': 'عرض طلبات الاشتراك', 'view.proof': 'عرض إثبات الدفع',
  'decide.request': 'اعتماد أو رفض الطلبات', 'record.collection': 'تسجيل تحصيل', 'match.collection': 'مطابقة التحصيل',
  'approve.collection': 'الاعتماد النهائي للتحصيل', 'view.packages': 'عرض الباقات', 'edit.packages': 'تعديل الباقات والأسعار',
  'edit.discounts': 'إدارة الخصومات', 'view.finance': 'عرض المالية', 'record.expense': 'تسجيل المصروفات',
  'view.reports': 'عرض التقارير', 'view.support': 'عرض الدعم', 'reply.support': 'الرد على العملاء',
  'close.support': 'إغلاق التذاكر', 'manage.employees': 'إدارة الموظفين', 'manage.permissions': 'تعديل الصلاحيات',
  'manage.backup': 'إدارة النسخ الاحتياطي', 'view.audit': 'سجل الرقابة الكامل', 'view.audit.limited': 'سجل رقابة محدود'
}
let permRole = 'collector', permSet = new Set()
async function viewPermissions() {
  const roles = await api('adm.roles')
  const r = roles.find(x => x.role === permRole) || roles[0]
  permRole = r.role; permSet = new Set(JSON.parse(r.permissions))
  $('view').innerHTML = `
    <div class="card"><div class="row"><div class="main"><div class="name">الدور الوظيفي: ${esc(permRole)}</div><div class="meta">${esc(me?.name || '')} · ${esc(me?.role || '')}</div></div></div>
      <div class="tabs">${roles.map(x => `<button class="${x.role===permRole?'on':''}" onclick="permRole='${esc(x.role)}';viewPermissions()">${esc(x.role)}</button>`).join('')}</div>
      ${permRole === 'owner' ? '<div class="empty">المالك يملك جميع الصلاحيات افتراضيًا</div>' :
        Object.entries(PERM_LABELS).map(([k, label]) => `<div class="row"><span>${esc(label)}</span><button class="toggle ${permSet.has(k)?'on':''}" onclick="togglePerm('${k}')"></button></div>`).join('') +
        `<button class="btn p full" onclick="saveRolePerms()">حفظ الصلاحيات ✓</button>`}
    </div>`
}
function togglePerm(k) { permSet.has(k) ? permSet.delete(k) : permSet.add(k); viewPermissions() }
async function saveRolePerms() {
  await run(async () => { await api('adm.roleSave', { role: permRole, permissions: [...permSet] }); toast('تم حفظ الصلاحيات على الخادم') })
}

/* 07 — مركز الدعم */
async function viewSupport() {
  const tickets = await api('adminTickets')
  const msgs = selectedTicket ? await api('adminSupportMessages', { id: selectedTicket }) : []
  $('view').innerHTML = `
    <div class="card">
      ${tickets.map(t => `<div class="row" onclick="go('support','${esc(t.id)}')"><div class="main"><div class="name">${esc(t.subject)}</div><div class="meta">${esc(t.id)} · ${esc(t.name || t.phone || '')} ${bdg(t.status)}</div></div><span>‹</span></div>`).join('') || '<div class="empty">لا توجد تذاكر</div>'}
    </div>
    ${selectedTicket ? `<div class="card"><h2>محادثة ${esc(selectedTicket)}</h2>
      ${msgs.map(m => `<div class="row"><div class="main"><div class="name">${m.sender === 'admin' ? 'الإدارة' : 'العميل'}</div><div>${esc(m.body)}</div></div></div>`).join('') || '<div class="empty">لا رسائل</div>'}
      <div class="field" style="margin-top:10px"><input id="supReply" placeholder="اكتب ردك..."></div>
      <div class="grid2"><button class="btn p" onclick="supportReply()">إرسال الرد</button><button class="btn d" onclick="supportClose()">إغلاق التذكرة</button></div>
    </div>` : ''}`
}
async function supportReply() {
  const body = $('supReply').value.trim(); if (!body) return
  await run(async () => { await api('adminSupportReply', { id: selectedTicket, body }); toast('تم إرسال الرد'); viewSupport() })
}
async function supportClose() {
  await run(async () => { await api('adminSupportClose', { id: selectedTicket }); toast('تم إغلاق التذكرة'); viewSupport() })
}

/* 08 — المالية */
async function viewFinance() {
  const r = await api('adm.reports')
  const funds = await api('adm.funds')
  const ex = await api('adm.expenses')
  $('view').innerHTML = `
    <div class="hero"><div class="lbl">صافي النتيجة (نقد معتمد − مصروفات)</div><div class="val">${rials(r.net)}</div></div>
    <div class="grid2"><div class="kpi g"><div class="t">الإيرادات المحصلة</div><div class="v">${rials(r.collectedCash)}</div></div>
    <div class="kpi r"><div class="t">المصروفات</div><div class="v">${rials(r.expenses)}</div></div>
    <div class="kpi b"><div class="t">إيراد الاشتراكات النشطة (MRR)</div><div class="v">${rials(r.mrr)}</div></div>
    <div class="kpi"><div class="t">الإيراد السنوي (ARR)</div><div class="v">${rials(r.arr)}</div></div></div>
    <h2>الصناديق والمحافظ</h2><div class="card">${funds.map(f => `<div class="row"><span>${esc(f.name)}</span><span class="price">${rials(f.balance)}</span></div>`).join('')}</div>
    <button class="btn p full" onclick="go('expense')">+ تسجيل مصروف</button>
    <h2>آخر المصروفات</h2><div class="card">${ex.slice(0, 10).map(e => `<div class="row"><div class="main"><div class="name">${esc(e.kind)}</div><div class="meta">${date(e.created)} · ${esc(e.fund)}</div></div><span class="price" style="color:var(--no)">− ${rials(e.amount)}</span></div>`).join('') || '<div class="empty">لا مصروفات</div>'}</div>`
}

/* 10 — الباقات والاشتراكات */
async function viewPackages() {
  const plans = await api('adm.packages')
  const discounts = await api('adm.discounts')
  $('view').innerHTML = `
    <button class="btn p full" onclick="showPlanForm()">+ إضافة باقة</button>
    <div id="planForm" class="card hidden"></div>
    <h2>الباقات</h2><div class="card">
      ${plans.map(p => `<div class="row"><div class="main"><div class="name">${esc(p.name)} <span class="badge ${p.active?'ok':'no'}">${p.active?'نشط':'معطّل'}</span></div>
        <div class="meta">${esc(p.code)} · 3 أشهر ${rials(p.m3)} · 6 أشهر ${rials(p.m6)} · سنة ${rials(p.m12)}</div></div>
        <button class="btn ${p.active?'g':'ok'} sm" onclick="togglePlan('${esc(p.code)}')">${p.active?'تعطيل':'تفعيل'}</button></div>`).join('') || '<div class="empty">لا باقات</div>'}
    </div>
    <h2>الخصومات</h2><div class="card">
      <div class="grid3"><div class="field"><label>النوع</label><select id="dKind"><option value="percent">نسبة %</option><option value="amount">مبلغ ريال</option></select></div>
      <div class="field"><label>القيمة</label><input id="dVal" type="number" min="1"></div>
      <div class="field"><label>السبب</label><input id="dReason"></div></div>
      <button class="btn p full" onclick="addDiscount()">إضافة خصم</button>
      ${discounts.map(d => `<div class="row"><div class="main"><div class="name">${d.kind === 'percent' ? d.value + '%' : rials(d.value)}</div><div class="meta">${esc(d.reason || '')} · ${esc(d.uid || 'عام')}</div></div>
        ${d.active ? `<button class="btn d sm" onclick="delDiscount('${esc(d.id)}')">إلغاء</button>` : bdg('cancelled')}</div>`).join('') || '<div class="empty">لا خصومات</div>'}
    </div>`
}
function showPlanForm() {
  const el = $('planForm'); el.classList.remove('hidden')
  el.innerHTML = `<h2>باقة جديدة</h2>
    <div class="grid2"><div class="field"><label>الكود</label><input id="pCode" dir="ltr" placeholder="starter"></div><div class="field"><label>الاسم</label><input id="pName"></div></div>
    <div class="grid3"><div class="field"><label>3 أشهر (ريال)</label><input id="pM3" type="number"></div>
    <div class="field"><label>6 أشهر (ريال)</label><input id="pM6" type="number"></div>
    <div class="field"><label>سنة (ريال)</label><input id="pM12" type="number"></div></div>
    <button class="btn p full" onclick="savePlan()">حفظ الباقة</button>`
}
async function savePlan() {
  await run(async () => {
    const num = id => Math.round(Number($(id).value || 0) * 100)
    await api('adminPlanUpsert', { code: $('pCode').value.trim(), name: $('pName').value.trim(), m3: num('pM3'), m6: num('pM6'), m12: num('pM12'), features: [] })
    toast('تم حفظ الباقة'); viewPackages()
  })
}
async function togglePlan(code) { await run(async () => { await api('adm.packageToggle', { code }); viewPackages() }) }
async function addDiscount() {
  await run(async () => {
    await api('adminDiscountUpsert', { kind: $('dKind').value, value: Number($('dVal').value), reason: $('dReason').value.trim() })
    toast('تمت إضافة الخصم'); viewPackages()
  })
}
async function delDiscount(id) { await run(async () => { await api('adminDiscountDelete', { id }); viewPackages() }) }

/* 11 — تسجيل مصروف */
async function viewExpense() {
  const funds = await api('adm.funds')
  const rows = await api('adm.expenses')
  $('view').innerHTML = `
    <div class="card"><h2>تسجيل مصروف جديد</h2>
      <div class="field"><label>نوع المصروف</label><select id="xKind">${['رواتب','تطوير وصيانة','تسويق','خوادم وبنية تحتية','أخرى'].map(k => `<option>${k}</option>`).join('')}</select></div>
      <div class="grid2"><div class="field"><label>المبلغ (ريال)</label><input id="xAmt" type="number" min="1"></div>
      <div class="field"><label>الصندوق</label><select id="xFund">${funds.map(f => `<option>${esc(f.name)}</option>`).join('')}</select></div></div>
      <div class="field"><label>البيان</label><textarea id="xNote" rows="2"></textarea></div>
      <button class="btn p full" onclick="saveExpense()">إرسال للمراجعة 📤</button>
    </div>
    <h2>سجل المصروفات</h2><div class="card">${rows.map(e => `<div class="row"><div class="main"><div class="name">${esc(e.kind)}</div><div class="meta">${esc(e.note || '')} · ${date(e.created)} · ${esc(e.fund)}</div></div><span class="price" style="color:var(--no)">${rials(e.amount)}</span></div>`).join('') || '<div class="empty">لا توجد مصروفات</div>'}</div>`
}
async function saveExpense() {
  await run(async () => {
    await api('adm.expenseAdd', { kind: $('xKind').value, amount: rialsInput('xAmt'), fund: $('xFund').value, note: $('xNote').value.trim() })
    toast('تم تسجيل المصروف'); viewExpense()
  })
}

/* 12 — سجل الرقابة (للقراءة فقط) */
async function viewAudit() {
  const rows = await api('adm.audit', { entity: state.auditFilter || '' })
  $('view').innerHTML = `
    <div class="card"><div class="row"><div class="main"><div class="name">سجل الرقابة الإداري</div><div class="meta">للقراءة فقط · كل عملية موثقة بهوية المنفذ والوقت</div></div></div>
      <div class="tabs">${[['','الكل'],['collection','التحصيلات'],['sub_request','الاشتراكات'],['employee','الموظفون'],['expense','المصروفات']].map(([k,t]) => `<button class="${state.auditFilter===k?'on':''}" onclick="state.auditFilter='${k}';viewAudit()">${t}</button>`).join('')}</div>
      ${rows.map(a => `<div class="row"><div class="main"><div class="name">${esc(a.action)} <span class="badge info">${esc(a.actor_role)}</span></div><div class="meta">${esc(a.actor)} · ${esc(a.entity)} · ${date(a.created)} ${a.reason ? '· ' + esc(a.reason) : ''}</div></div></div>`).join('') || '<div class="empty">لا توجد عمليات مسجلة</div>'}
    </div>`
}

if (token) {
  run(async () => {
    me = await api('adm.me')
    $('login').classList.add('hidden'); $('shell').classList.remove('hidden')
    $('whoami').textContent = me.name || 'حسابي'
    render()
  })
}
