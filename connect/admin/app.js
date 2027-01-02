/* OYO Admin OS V1.0 — 12 mobile-first RTL PWA screens bound to the live server. */
let token = sessionStorage.getItem('oyo_adm') || ''
let me = null
let screen = 'home'
let selectedSubscriber = '', selectedTicket = '', proofData = ''
let state = { reqFilter: 'pending', colFilter: 'all', subFilter: 'all', ticketFilter: 'all', auditFilter: '', subQuery: '', profTab: 'الاشتراك' }

const $ = id => document.getElementById(id)
const esc = v => String(v ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]))
const rials = m => Math.round(Number(m || 0) / 100).toLocaleString('en-US') + ' ر.ي'
const numRial = id => Math.round(Number($(id).value || 0) * 100)
const date = ms => ms ? new Date(ms).toLocaleDateString('ar-EG') : '—'
const time = ms => ms ? new Date(ms).toLocaleTimeString('ar-EG', { hour: '2-digit', minute: '2-digit' }) : '—'
const badgeMap = { pending: ['wait', 'معلّق'], recorded: ['wait', 'قيد المراجعة'], matched: ['info', 'مطابق'], approved: ['ok', 'معتمد'], active: ['ok', 'نشط'], rejected: ['no', 'مرفوض'], cancelled: ['no', 'ملغي'], closed: ['info', 'مغلقة'], renewed: ['ok', 'مجدد'], urgent: ['no', 'عاجلة'], new: ['info', 'جديدة'] }
const bdg = s => { const [c, t] = badgeMap[s] || ['info', s || '—']; return `<span class="badge ${c}">${esc(t)}</span>` }
const chip = (key, val, label) => `<button class="${state[key] === val ? 'on' : ''}" onclick="state['${key}']='${val}';render()">${label}</button>`

function toast(msg) {
  const el = $('toast'); el.textContent = msg; el.classList.remove('hidden')
  clearTimeout(toast._t); toast._t = setTimeout(() => el.classList.add('hidden'), 3000)
}
async function api(op, fields = {}) {
  const r = await fetch('/connect/api', {
    method: 'POST', headers: { 'content-type': 'application/json' },
    body: JSON.stringify({ op, adminToken: token, ...fields })
  })
  const v = await r.json().catch(() => ({}))
  if (r.status === 401) { token = ''; me = null; sessionStorage.removeItem('oyo_adm'); throw new Error('بيانات دخول غير صحيحة أو انتهت الجلسة') }
  if (!r.ok) throw new Error(v.error || 'تعذر إكمال الطلب')
  return v
}
async function run(fn) { try { return await fn() } catch (e) { toast(e.message); return null } }

async function doLogin() {
  const u = $('user').value.trim(), p = $('pass').value
  $('loginErr').textContent = ''
  try {
    const v = u ? await api('adm.login', { username: u, password: p }) : await api('adm.login', { secret: p })
    token = v.token; sessionStorage.setItem('oyo_adm', token)
    me = await api('adm.me')
    $('login').classList.add('hidden'); $('shell').classList.remove('hidden')
    render()
  } catch (e) { $('loginErr').textContent = e.message || 'بيانات دخول غير صحيحة' }
}
async function doLogout() {
  await run(() => api('adm.logout')).catch(() => {})
  token = ''; me = null; sessionStorage.removeItem('oyo_adm')
  $('shell').classList.add('hidden'); $('login').classList.remove('hidden')
}

const NAV = [['home', 'الرئيسية', '🏠'], ['subscribers', 'المشتركون', '👥'], ['finance', 'المالية', '🪙'], ['support', 'الدعم', '🎧'], ['permissions', 'حسابي', '👤']]
function renderNav() { $('nav').innerHTML = NAV.map(([k, t, i]) => `<button class="${screen === k ? 'on' : ''}" onclick="go('${k}')"><span>${i}</span>${t}</button>`).join('') }
function go(s, id = '') { screen = s; if (s === 'profile') selectedSubscriber = id; if (s === 'support' && id) selectedTicket = id; render(); window.scrollTo(0, 0) }
const TITLES = { home: 'الرئيسية', subscribers: 'المشتركون', collections: 'التحصيلات', review: 'مراجعة الدفع', employees: 'الموظفون', permissions: 'صلاحيات الموظف', support: 'مركز الدعم', finance: 'المالية', profile: 'ملف المشترك', packages: 'الباقات والاشتراكات', expense: 'تسجيل مصروف', audit: 'سجل الرقابة' }
async function render() {
  $('pageTitle').textContent = TITLES[screen] || 'OYO Admin'
  renderNav()
  const fn = { home: viewHome, subscribers: viewSubscribers, collections: viewCollections, review: viewReview, employees: viewEmployees, permissions: viewPermissions, support: viewSupport, finance: viewFinance, profile: viewProfile, packages: viewPackages, expense: viewExpense, audit: viewAudit }[screen]
  await run(() => fn())
}

/* 01 — الرئيسية */
async function viewHome() {
  const d = await api('adm.dashboard')
  const reqs = await api('adminRequests')
  const cols = await api('adm.collections')
  $('alertDot').classList.toggle('hidden', !(d.review + d.pending))
  const pending = (Array.isArray(reqs) ? reqs : []).filter(r => r.status === 'pending').slice(0, 3)
  const reviewCols = (Array.isArray(cols) ? cols : []).filter(c => ['recorded', 'matched'].includes(c.status)).slice(0, 3)
  $('view').innerHTML = `
    <div class="top" style="background:none;border:none;padding:0 0 4px;position:static"><div class="top-title" style="text-align:right;font-size:16px">مرحبًا، ${esc(me?.name || 'معتصم')}</div><button class="icon-btn" onclick="go('audit')">🔔</button></div>
    <div class="hero"><div class="lbl">التحصيلات هذا الشهر</div><div class="val">${rials(d.collected)}</div></div>
    <div class="grid2">
      <div class="kpi w"><div class="t">طلبات معلقة</div><div class="v">${d.pending}</div></div>
      <div class="kpi b"><div class="t">المشتركون النشطون</div><div class="v">${d.active}</div></div>
      <div class="kpi g"><div class="t">صافي النتيجة</div><div class="v">${rials(d.net)}</div></div>
      <div class="kpi r"><div class="t">المصروفات</div><div class="v">${rials(d.expenses)}</div></div>
      <div class="kpi w"><div class="t">تذاكر مفتوحة</div><div class="v">${d.openTickets}</div></div>
      <div class="kpi b"><div class="t">تجديدات قريبة</div><div class="v">${d.expiring}</div></div>
    </div>
    <h2>أدوات سريعة</h2>
    <div class="services">
      <button class="svc" onclick="go('finance')"><span>📊</span><span class="lbl">التقارير</span></button>
      <button class="svc" onclick="go('support')"><span>🎫</span><span class="lbl">إنشاء تذكرة</span></button>
      <button class="svc" onclick="go('collections')"><span>🪙</span><span class="lbl">تحصيل</span></button>
      <button class="svc" onclick="go('subscribers');showSubscriberForm()"><span>👤</span><span class="lbl">إضافة مشترك</span></button>
    </div>
    <div class="services" style="margin-top:7px">
      <button class="svc" onclick="go('employees')"><span>👥</span><span class="lbl">الموظفون</span></button>
      <button class="svc" onclick="go('packages')"><span>📦</span><span class="lbl">الباقات</span></button>
      <button class="svc" onclick="go('expense')"><span>🧾</span><span class="lbl">المصروفات</span></button>
      <button class="svc" onclick="go('audit')"><span>🛡️</span><span class="lbl">الرقابة</span></button>
    </div>
    <h2>يحتاج إلى مراجعتك</h2>
    <div class="card">
      ${pending.map(r => `<div class="row"><div class="main"><div class="name">${esc(r.name || r.uid)}</div><div class="meta">${esc(r.plan)} · ${esc(r.transfer || '—')} ${bdg('pending')}</div></div><button class="btn p sm" onclick="go('review','${esc(r.id)}')">مراجعة</button></div>`).join('')}
      ${reviewCols.map(c => `<div class="row"><div class="main"><div class="name">${esc(c.name || c.reference)}</div><div class="meta">${esc(c.reference)} ${bdg(c.status)}</div></div><div class="price">${rials(c.amount)}</div><button class="btn g sm" onclick="go('collections')">مطابقة</button></div>`).join('')}
      ${!pending.length && !reviewCols.length ? '<div class="empty">لا توجد مراجعات معلقة حاليًا</div>' : ''}
    </div>`
}

/* 02 — المشتركون */
async function viewSubscribers() {
  const rows = await api('adm.subscribers', { q: state.subQuery, status: state.subFilter })
  $('view').innerHTML = `
    <div class="search"><input id="subQ" placeholder="ابحث بالاسم أو الهاتف أو المعرف" value="${esc(state.subQuery)}" oninput="state.subQuery=this.value;clearTimeout(window._sq);window._sq=setTimeout(()=>viewSubscribers(),300)"></div>
    <div class="tabs">${chip('subFilter', 'all', 'الكل')}${chip('subFilter', 'active', 'نشط')}${chip('subFilter', 'stopped', 'منتهي')}</div>
    <div class="grid2">
      <div class="kpi g"><div class="t">نشط</div><div class="v">${rows.filter(r => r.activeSubs > 0).length}</div></div>
      <div class="kpi w"><div class="t">تجديد قريب</div><div class="v">${rows.filter(r => r.end && r.end < Date.now() + 30 * 86400000).length}</div></div>
    </div>
    <div class="card" style="padding:0;overflow:visible">
      ${rows.map(r => `<div class="row" style="padding:11px 12px" onclick="go('profile','${esc(r.id)}')"><div class="main"><div class="name">${esc(r.shop_name || r.name || 'مشترك')} ${r.activeSubs ? '<span class="badge ok">نشط</span>' : '<span class="badge">منتهي</span>'}</div><div class="meta">${esc(r.plan || 'بدون باقة')} · ينتهي في ${date(r.end)}</div></div><span style="color:var(--mut)">‹</span></div>`).join('') || '<div class="empty">لا يوجد مشتركون مطابقون</div>'}
    </div>
    <button class="btn p full" onclick="showSubscriberForm()">+ إضافة مشترك</button>
    <div id="subForm" class="card hidden"></div>`
}
function showSubscriberForm(id = '') {
  const host = screen === 'profile' ? document.getElementById('profileFormHost') : $('subForm')
  if (!host) return
  host.classList.remove('hidden')
  host.innerHTML = `<h2>${id ? 'تعديل المشترك' : 'إضافة مشترك'}</h2>
    <div class="field"><label>الاسم</label><input id="fName"></div>
    <div class="field"><label>الهاتف (+9677XXXXXXXX)</label><input id="fPhone" dir="ltr"></div>
    <div class="grid2"><div class="field"><label>اسم المنشأة</label><input id="fShop"></div><div class="field"><label>المحافظة</label><input id="fGov"></div></div>
    <div class="field"><label>النشاط</label><input id="fAct"></div>
    <div class="flex"><button class="btn p" onclick="saveSubscriber('${esc(id)}')">حفظ</button><button class="btn g" onclick="this.closest('.card').classList.add('hidden')">إلغاء</button></div>`
}
async function saveSubscriber(id) {
  await run(async () => {
    await api('adm.subscriberSave', { id, name: $('fName').value.trim(), phone: $('fPhone').value.trim(), shopName: $('fShop').value.trim(), activity: $('fAct').value.trim(), governorate: $('fGov').value.trim() })
    toast('تم حفظ بيانات المشترك'); render()
  })
}

/* 09 — ملف المشترك */
async function viewProfile() {
  const d = await api('adm.subscriber', { id: selectedSubscriber })
  const u = d.user, active = d.subscriptions.find(s => s.status === 'active')
  const tab = state.profTab
  const list = tab === 'الاشتراك' ? d.subscriptions.map(s => `<div class="row"><div class="main"><div class="name">${esc(s.plan)} · ${s.months} أشهر</div><div class="meta">${date(s.start)} → ${date(s.end)}</div></div><div class="price">${rials(s.price)}</div>${bdg(s.status)}</div>`) :
    tab === 'المدفوعات' ? d.collections.map(c => `<div class="row"><div class="main"><div class="name">${esc(c.reference)}</div><div class="meta">${date(c.created)} · ${bdg(c.status)}</div></div><div class="price">${rials(c.amount)}</div></div>`) :
    d.tickets.map(t => `<div class="row"><div class="main"><div class="name">${esc(t.subject)}</div><div class="meta">${esc(t.id)}</div></div>${bdg(t.status)}<button class="btn g sm" onclick="go('support','${esc(t.id)}')">فتح</button></div>`)
  $('view').innerHTML = `
    <div class="card" style="text-align:center">
      <span class="badge ok">نشط</span>
      <h2 style="margin:6px 0 2px">${esc(u.shop_name || u.name || 'مشترك')}</h2>
      <div class="meta" style="color:var(--mut);font-size:12px">${esc(u.id)} · ${esc(u.phone || '')}</div>
      <div class="grid2">
        <div class="kpi b"><div class="t">الباقة الحالية</div><div class="v sm">${esc(active?.plan || '—')}</div></div>
        <div class="kpi g"><div class="t">قيمة الاشتراك</div><div class="v sm">${rials(active?.price)}</div></div>
        <div class="kpi b"><div class="t">تاريخ الانتهاء</div><div class="v sm">${date(active?.end)}</div></div>
        <div class="kpi b"><div class="t">الأجهزة المرتبطة</div><div class="v sm">${d.subscriptions.filter(s => s.status === 'active').length}</div></div>
      </div>
    </div>
    <div class="tabs">${['الاشتراك', 'المدفوعات', 'الدعم'].map(t => `<button class="${tab === t ? 'on' : ''}" onclick="state.profTab='${t}';viewProfile()">${t}</button>`).join('')}</div>
    <h2>سجل ${tab}</h2>
    <div class="card">${list.join('') || '<div class="empty">لا توجد سجلات</div>'}</div>
    <button class="btn p full" onclick="renewSub('${esc(u.id)}')">⟳ تجديد الاشتراك</button>
    <button class="btn d full" onclick="cancelSub('${esc(active?.id || '')}')">⏸ إيقاف مؤقت</button>
    <button class="btn g full" onclick="showSubscriberForm('${esc(u.id)}')">تعديل بيانات المشترك</button>
    <div id="profileFormHost" class="card hidden"></div>`
}
async function renewSub(uid) {
  const days = prompt('أيام التمديد (تُضاف إلى المدة المتبقية):', '30'); if (!days) return
  const subs = await api('adminSubscriptions')
  const active = subs.filter(s => s.uid === uid && s.status === 'active').sort((a, b) => b.end - a.end)[0]
  if (!active) return toast('لا يوجد اشتراك نشط؛ فعّل الاشتراك من مراجعة الدفع')
  await run(async () => { await api('adminSubscriptionEdit', { id: active.id, action: 'extend', days: Number(days) }); toast('تم التجديد مع الحفاظ على المدة المتبقية'); viewProfile() })
}
async function cancelSub(id) {
  if (!id || !confirm('إيقاف هذا الاشتراك مؤقتًا؟')) return
  await run(async () => { await api('adminSubscriptionEdit', { id, action: 'cancel' }); toast('تم إيقاف الاشتراك'); viewProfile() })
}

/* 03 — التحصيلات */
async function viewCollections() {
  const rows = await api('adm.collections', { status: state.colFilter })
  const subs = await api('adm.subscribers', { status: 'all' })
  const funds = await api('adm.funds')
  $('view').innerHTML = `
    <div class="grid2">
      <div class="kpi b"><div class="t">المحصل</div><div class="v">${rials(rows.filter(c => c.status === 'approved').reduce((s, c) => s + c.amount, 0))}</div></div>
      <div class="kpi w"><div class="t">قيد المراجعة</div><div class="v">${rows.filter(c => ['recorded', 'matched'].includes(c.status)).length}</div></div>
    </div>
    <div class="tabs">${[['all', 'الكل'], ['recorded', 'معلقة'], ['matched', 'مطابق'], ['approved', 'معتمدة'], ['rejected', 'مرفوضة']].map(([k, t]) => chip('colFilter', k, t)).join('')}</div>
    <div class="card">
      ${rows.map(c => `<div class="row"><div class="main"><div class="name">${esc(c.name || c.uid)}</div><div class="meta">${esc(c.reference)} · ${date(c.created)} ${bdg(c.status)}</div></div>
        <div class="price">${rials(c.amount)}</div>
        <div class="actions">
          ${c.status === 'recorded' ? `<button class="btn g sm" onclick="matchCollection('${esc(c.id)}')">مطابقة</button>` : ''}
          ${c.status === 'matched' ? `<button class="btn p sm" onclick="approveCollection('${esc(c.id)}','${esc($('cFund')?.value || funds[0]?.name || 'الصندوق الرئيسي')}')">اعتماد</button><button class="btn d sm" onclick="rejectCollection('${esc(c.id)}')">رفض</button>` : ''}
        </div></div>`).join('') || '<div class="empty">لا توجد تحصيلات</div>'}
    </div>
    <h2>تسجيل تحصيل جديد</h2>
    <div class="card">
      <div class="field"><label>المشترك</label><select id="cUid">${subs.map(s => `<option value="${esc(s.id)}">${esc(s.shop_name || s.name || s.phone)}</option>`).join('')}</select></div>
      <div class="grid2"><div class="field"><label>المبلغ (ريال)</label><input id="cAmount" type="number" min="1"></div>
      <div class="field"><label>رقم الحوالة</label><input id="cRef" dir="ltr"></div></div>
      <div class="grid2"><div class="field"><label>الوسيلة</label><select id="cMethod"><option value="bank">بنك</option><option value="jaib">جيب</option><option value="cash">نقدًا</option></select></div>
      <div class="field"><label>الصندوق</label><select id="cFund">${funds.map(f => `<option>${esc(f.name)}</option>`).join('')}</select></div></div>
      <button class="btn p full" onclick="recordCollection()">تسجيل التحصيل</button>
    </div>`
}
async function recordCollection() {
  await run(async () => {
    await api('adm.collectionRecord', { uid: $('cUid')?.value, amount: numRial('cAmount'), reference: $('cRef').value.trim(), method: $('cMethod').value })
    toast('تم تسجيل التحصيل بانتظار المطابقة'); viewCollections()
  })
}
async function matchCollection(id) { await run(async () => { await api('adm.collectionMatch', { id }); toast('تمت المطابقة'); viewCollections() }) }
async function approveCollection(id, fund) { await run(async () => { await api('adm.collectionApprove', { id, fund }); toast('تم الاعتماد النهائي'); viewCollections() }) }
async function rejectCollection(id) { const reason = prompt('سبب الرفض:'); if (!reason) return; await run(async () => { await api('adm.collectionReject', { id, reason }); viewCollections() }) }

/* 04 — مراجعة الدفع */
async function viewReview() {
  const all = await api('adminRequests')
  const rows = all.filter(r => state.reqFilter === 'all' || r.status === state.reqFilter)
  const current = rows.find(r => r.id === selectedTicket) || rows[0]
  $('view').innerHTML = `
    <div class="tabs">${[['pending', 'معلقة'], ['approved', 'معتمدة'], ['rejected', 'مرفوضة'], ['all', 'الكل']].map(([k, t]) => chip('reqFilter', k, t)).join('')}</div>
    <div class="card" style="padding:0">
      ${rows.map(r => `<div class="row" style="padding:10px 12px"><div class="main"><div class="name">${esc(r.name || r.uid)} ${bdg(r.status)}</div><div class="meta">${esc(r.plan)} · ${esc(r.transfer || '—')}</div></div>
        <div class="price">${rials(r.price)}</div>${r.status === 'pending' ? `<button class="btn p sm" onclick="selectedTicket='${esc(r.id)}';viewReview()">مراجعة الإثبات</button>` : ''}</div>`).join('') || '<div class="empty">لا توجد طلبات</div>'}
    </div>
    ${current && current.status === 'pending' ? `<div class="card">
      <h2>مراجعة إثبات الدفع</h2>
      <div class="row"><div class="main"><div class="name">${esc(current.name || current.uid)}</div><div class="meta">الباقة: ${esc(current.plan)} · المدة: ${current.months} أشهر</div></div></div>
      <div class="grid2"><div class="kpi g"><div class="t">مبلغ الحوالة</div><div class="v sm">${rials(current.price)}</div></div><div class="kpi b"><div class="t">تاريخ الطلب</div><div class="v sm">${date(current.created)}</div></div></div>
      <div class="row"><span class="meta">مرجع الحوالة</span><span dir="ltr" style="font-weight:700">${esc(current.transfer || '—')}</span></div>
      <h2>إثبات الحوالة</h2>
      <div id="proofBox" class="empty">اضغط «عرض الإثبات» للتحقق من الصورة</div>
      <button class="btn g full" onclick="showProof('${esc(current.id)}')">📎 عرض الإثبات</button>
      <div class="checks">
        <label class="check"><input type="checkbox" id="chkAmt"> مطابقة المبلغ</label>
        <label class="check"><input type="checkbox" id="chkRef"> مطابقة المرجع</label>
        <label class="check"><input type="checkbox" id="chkAcc"> مطابقة الحساب</label>
      </div>
      <div class="field"><label>ملاحظات (اختياري)</label><input id="revNote" placeholder="أضف ملاحظة..."></div>
      <div class="flex"><button class="btn d" onclick="decideReq('${esc(current.id)}','rejected')">رفض</button><button class="btn p" onclick="decideReq('${esc(current.id)}','approved')">إرسال للاعتماد ✓</button></div>
    </div>` : ''}`
}
async function showProof(id) {
  await run(async () => {
    const p = await api('adminProof', { id })
    $('proofBox').innerHTML = `<img class="proof" src="${esc(p.data)}" alt="إثبات الدفع">`
    $('proofBox').classList.remove('empty')
  })
}
async function decideReq(id, action) {
  if (action === 'approved' && (!$('chkAmt')?.checked || !$('chkRef')?.checked || !$('chkAcc')?.checked)) return toast('أكمل التحقق من المبلغ والمرجع والحساب أولًا')
  let reviewNote = $('revNote')?.value.trim() || ''
  if (action === 'rejected') { reviewNote = prompt('سبب الرفض:') || ''; if (!reviewNote) return }
  await run(async () => { await api('adminDecide', { id, action, reviewNote }); selectedTicket = ''; toast(action === 'approved' ? 'تم الاعتماد وتفعيل الاشتراك' : 'تم رفض الطلب'); viewReview() })
}

/* 05 — الموظفون */
async function viewEmployees() {
  const rows = await api('adm.employees')
  const roles = await api('adm.roles')
  $('view').innerHTML = `
    <div class="grid2"><div class="kpi b"><div class="t">موظفون</div><div class="v">${rows.length}</div></div>
    <div class="kpi g"><div class="t">نشط</div><div class="v">${rows.filter(r => r.active).length}</div></div></div>
    <button class="btn p full" onclick="showEmployeeForm()">+ إضافة موظف</button>
    <div id="empForm" class="card hidden"></div>
    <div class="card">
      ${rows.map(e => `<div class="row"><div class="main"><div class="name">${esc(e.name)} <span class="badge ${e.active ? 'ok' : 'no'}">${e.active ? 'نشط' : 'معطّل'}</span></div><div class="meta">${esc(e.username)} · ${esc(e.role)} · آخر نشاط ${date(e.changed)}</div></div>
        <div class="actions"><button class="btn g sm" onclick="go('permissions')">صلاحيات</button>${e.active ? `<button class="btn d sm" onclick="disableEmployee('${esc(e.id)}')">إيقاف</button>` : ''}</div></div>`).join('') || '<div class="empty">لا يوجد موظفون بعد</div>'}
    </div>`
}
function showEmployeeForm() {
  const el = $('empForm'); el.classList.remove('hidden')
  el.innerHTML = `<h2>إضافة موظف</h2>
    <div class="grid2"><div class="field"><label>اسم المستخدم</label><input id="eUser" dir="ltr"></div><div class="field"><label>الاسم</label><input id="eName"></div></div>
    <div class="grid2"><div class="field"><label>الدور الوظيفي</label><select id="eRole">${['collector', 'operations', 'support', 'accountant'].map(r => `<option value="${r}">${r}</option>`).join('')}</select></div>
    <div class="field"><label>كلمة المرور (٨ أحرف+)</label><input id="ePass" type="password"></div></div>
    <button class="btn p full" onclick="saveEmployee()">حفظ الموظف</button>`
}
async function saveEmployee() {
  await run(async () => {
    await api('adm.employeeUpsert', { username: $('eUser').value.trim(), name: $('eName').value.trim(), role: $('eRole').value, password: $('ePass').value })
    toast('تم إنشاء الموظف'); viewEmployees()
  })
}
async function disableEmployee(id) { if (!confirm('إيقاف الحساب وإلغاء جلساته؟')) return; await run(async () => { await api('adm.employeeDelete', { id }); viewEmployees() }) }

/* 06 — صلاحيات الموظف */
const PERM_LABELS = { 'view.subscribers': 'عرض المشتركين', 'view.subscribers.limited': 'عرض محدود للمشتركين', 'edit.subscribers': 'تعديل المشتركين', 'create.subscriber': 'إضافة مشترك', 'view.requests': 'عرض طلبات الاشتراك', 'view.proof': 'عرض إثبات الدفع', 'decide.request': 'اعتماد الطلبات', 'record.collection': 'تسجيل تحصيل', 'match.collection': 'مطابقة التحصيل', 'approve.collection': 'الاعتماد النهائي للتحصيل', 'view.packages': 'عرض الباقات', 'edit.packages': 'تعديل الباقات والأسعار', 'edit.discounts': 'إدارة الخصومات', 'view.finance': 'عرض المالية', 'record.expense': 'تسجيل المصروفات', 'view.reports': 'عرض التقارير', 'view.support': 'عرض الدعم', 'reply.support': 'الرد على العملاء', 'close.support': 'إغلاق التذاكر', 'manage.employees': 'إدارة الموظفين', 'manage.permissions': 'تعديل الصلاحيات', 'manage.backup': 'إدارة النسخ الاحتياطي', 'view.audit': 'سجل الرقابة الكامل', 'view.audit.limited': 'سجل رقابة محدود' }
let permRole = 'collector', permSet = new Set()
async function viewPermissions() {
  const roles = await api('adm.roles')
  const r = roles.find(x => x.role === permRole) || roles[0]
  permRole = r.role; permSet = new Set(JSON.parse(r.permissions))
  $('view').innerHTML = `
    <div class="card" style="text-align:center"><div class="icon-btn" style="width:40px;height:40px;font-size:20px;margin:0 auto 6px">👤</div>
      <div class="meta" style="color:var(--mut);font-size:12px">الدور الوظيفي</div><h2 style="margin:2px">${esc(permRole)}</h2>
      <div class="meta" style="color:var(--mut);font-size:11px">${esc(me?.name || 'المالك')}</div></div>
    <div class="tabs">${roles.map(x => `<button class="${x.role === permRole ? 'on' : ''}" onclick="permRole='${esc(x.role)}';viewPermissions()">${esc(x.role)}</button>`).join('')}</div>
    <div class="card">
      ${permRole === 'owner' ? '<div class="empty">المالك يملك جميع الصلاحيات</div>' :
        Object.entries(PERM_LABELS).map(([k, label]) => `<div class="row"><span style="font-size:12.5px;font-weight:600">${esc(label)}</span><button class="toggle ${permSet.has(k) ? 'on' : ''}" onclick="permSet.has('${k}')?permSet.delete('${k}'):permSet.add('${k}');viewPermissions()"></button></div>`).join('') +
        `<button class="btn p full" onclick="saveRolePerms()">حفظ الصلاحيات ✓</button>`}
      <button class="btn d full" onclick="doLogout()">⏻ تسجيل الخروج</button>
    </div>`
}
async function saveRolePerms() { await run(async () => { await api('adm.roleSave', { role: permRole, permissions: [...permSet] }); toast('تم حفظ الصلاحيات على الخادم') }) }

/* 07 — مركز الدعم */
async function viewSupport() {
  const tickets = await api('adminTickets')
  window._tickets = tickets
  const rows = tickets.filter(t => state.ticketFilter === 'all' || (state.ticketFilter === 'open' ? t.status !== 'closed' : t.status === 'closed'))
  const msgs = selectedTicket ? await api('adminSupportMessages', { id: selectedTicket }) : []
  $('view').innerHTML = `
    <div class="search"><input id="supQ" placeholder="ابحث برقم التذكرة أو الموضوع" oninput="state.supQ=this.value;document.getElementById('supList').innerHTML=filterTickets()"></div>
    <div class="tabs">${[['all', 'الكل'], ['open', 'مفتوحة'], ['closed', 'منجزة']].map(([k, t]) => chip('ticketFilter', k, t)).join('')}</div>
    <div class="grid2"><div class="kpi w"><div class="t">مفتوحة</div><div class="v">${tickets.filter(t => t.status !== 'closed').length}</div></div><div class="kpi g"><div class="t">منجزة</div><div class="v">${tickets.filter(t => t.status === 'closed').length}</div></div></div>
    <div class="card" id="supList">${rows.map(t => `<div class="row" onclick="go('support','${esc(t.id)}')"><div class="main"><div class="name">${esc(t.subject)}</div><div class="meta">TK-${esc(t.id)} · ${esc(t.name || '')} ${bdg(t.status)}</div></div><span style="color:var(--mut)">‹</span></div>`).join('') || '<div class="empty">لا تذاكر</div>'}</div>
    ${selectedTicket ? `<div class="card"><h2>محادثة TK-${esc(selectedTicket)}</h2>
      ${msgs.map(m => `<div class="row"><div class="main"><div class="name">${m.sender === 'admin' ? 'الإدارة' : 'العميل'}</div><div style="font-size:12.5px">${esc(m.body)}</div><div class="meta">${time(m.created || m.at)}</div></div></div>`).join('') || '<div class="empty">لا رسائل</div>'}
      <div class="field" style="margin-top:10px"><input id="supReply" placeholder="اكتب ردك..."></div>
      <div class="flex"><button class="btn p" onclick="supportReply()">إرسال</button><button class="btn g" onclick="supportClose()">إغلاق التذكرة</button></div>
    </div>` : ''}
    <button class="btn p full" onclick="go('support')">+ إنشاء تذكرة</button>`
}
function filterTickets() { const q = (state.supQ || '').toLowerCase(); const rows = (window._tickets || []).filter(t => !q || String(t.subject).toLowerCase().includes(q) || String(t.id).includes(q)); return rows.length ? rows.map(t => `<div class="row" onclick="go('support','${esc(t.id)}')"><div class="main"><div class="name">${esc(t.subject)}</div><div class="meta">TK-${esc(t.id)} ${bdg(t.status)}</div></div></div>`).join('') : '<div class="empty">لا نتائج</div>' }
async function supportReply() { const body = $('supReply').value.trim(); if (!body) return; await run(async () => { await api('adminSupportReply', { id: selectedTicket, body }); toast('تم إرسال الرد'); viewSupport() }) }
async function supportClose() { await run(async () => { await api('adminSupportClose', { id: selectedTicket }); toast('تم إغلاق التذكرة'); viewSupport() }) }

/* 08 — المالية */
async function viewFinance() {
  const r = await api('adm.reports')
  const funds = await api('adm.funds')
  const ex = await api('adm.expenses')
  const cols = await api('adm.collections')
  const months = Array.from({ length: 6 }, (_, i) => { const d = new Date(); d.setDate(1); d.setMonth(d.getMonth() - (5 - i)); return { key: d.getMonth(), label: d.toLocaleDateString('ar-EG', { month: 'short' }), sum: 0 } })
  for (const c of cols) if (c.status === 'approved') { const m = months.find(x => x.key === new Date(c.created).getMonth()); if (m) m.sum += c.amount }
  const max = Math.max(1, ...months.map(m => m.sum))
  $('view').innerHTML = `
    <div class="hero"><div class="lbl">صافي النتيجة</div><div class="val">${rials(r.net)}</div></div>
    <div class="grid2"><div class="kpi g"><div class="t">الإيرادات</div><div class="v">${rials(r.collectedCash)}</div></div>
    <div class="kpi r"><div class="t">المصروفات</div><div class="v">${rials(r.expenses)}</div></div></div>
    <div class="services" style="margin-top:9px">
      <button class="svc" onclick="go('audit')"><span>📋</span><span class="lbl">القيود</span></button>
      <button class="svc" onclick="go('expense')"><span>🧾</span><span class="lbl">المصروفات</span></button>
      <button class="svc" onclick="go('collections')"><span>🪙</span><span class="lbl">التحصيلات</span></button>
      <button class="svc" onclick="go('collections')"><span>✅</span><span class="lbl">المطابقة</span></button>
    </div>
    <div class="card"><h2 style="margin:0 0 6px">الإيرادات خلال 6 أشهر</h2>
      <div class="chart">${months.map(m => `<div class="col"><div class="bar" style="height:${Math.max(3, Math.round(m.sum / max * 92))}px" title="${rials(m.sum)}"></div><div class="cap">${esc(m.label)}</div></div>`).join('')}</div>
    </div>
    <div class="card"><h2>الصناديق والمحافظ</h2>${funds.map(f => `<div class="row"><span style="font-size:12.5px;font-weight:600">${esc(f.name)}</span><span class="price">${rials(f.balance)}</span></div>`).join('')}</div>
    <button class="btn p full" onclick="go('expense')">+ تسجيل مصروف</button>`
}

/* 10 — الباقات والاشتراكات */
async function viewPackages() {
  const plans = await api('adm.packages')
  window._plans = plans
  const discounts = await api('adm.discounts')
  $('view').innerHTML = `
    <button class="btn p full" onclick="showPlanForm()">+ إضافة باقة</button>
    <div id="planForm" class="card hidden"></div>
    ${plans.map(p => `<div class="card">
      <div class="row"><div class="main"><div class="name">${esc(p.name)} <span class="badge ${p.active ? 'ok' : 'no'}">${p.active ? 'نشط' : 'معطّل'}</span></div><div class="meta">${esc(p.code)} · سنوي ${rials(p.m12)}</div></div><button class="toggle ${p.active ? 'on' : ''}" onclick="togglePlan('${esc(p.code)}')"></button></div>
      <div class="grid3">
        <div class="kpi sm"><div class="t">3 أشهر</div><div class="v sm">${rials(p.m3)}</div></div>
        <div class="kpi sm"><div class="t">6 أشهر</div><div class="v sm">${rials(p.m6)}</div></div>
        <div class="kpi sm"><div class="t">12 شهرًا</div><div class="v sm">${rials(p.m12)}</div></div>
      </div>
      <button class="btn g full" onclick="showPlanForm('${esc(p.code)}')">✎ تعديل الباقة</button>
    </div>`).join('') || '<div class="empty">لا باقات</div>'}
    <h2>الخصومات</h2><div class="card">
      <div class="grid2"><div class="field"><label>النوع</label><select id="dKind"><option value="percent">نسبة %</option><option value="amount">مبلغ ريال</option></select></div>
      <div class="field"><label>القيمة</label><input id="dVal" type="number" min="1"></div></div>
      <div class="field"><label>السبب</label><input id="dReason"></div>
      <button class="btn p full" onclick="addDiscount()">إضافة خصم</button>
      ${discounts.map(d => `<div class="row"><div class="main"><div class="name">${d.kind === 'percent' ? d.value + '%' : rials(d.value)}</div><div class="meta">${esc(d.reason || '')}</div></div>${d.active ? `<button class="btn d sm" onclick="delDiscount('${esc(d.id)}')">إلغاء</button>` : '<span class="badge no">منتهي</span>'}</div>`).join('') || '<div class="empty">لا خصومات</div>'}
    </div>`
}
function showPlanForm(code = '') {
  const el = $('planForm'); el.classList.remove('hidden')
  const p = (window._plans || []).find(x => x.code === code)
  el.innerHTML = `<h2>${code ? 'تعديل الباقة' : 'إضافة باقة'}</h2>
    <div class="grid2"><div class="field"><label>الكود</label><input id="pCode" dir="ltr" value="${esc(p?.code || '')}"></div><div class="field"><label>الاسم</label><input id="pName" value="${esc(p?.name || '')}"></div></div>
    <div class="grid3"><div class="field"><label>3 أشهر ر.ي</label><input id="pM3" type="number" value="${p ? p.m3 / 100 : ''}"></div>
    <div class="field"><label>6 أشهر ر.ي</label><input id="pM6" type="number" value="${p ? p.m6 / 100 : ''}"></div>
    <div class="field"><label>سنة ر.ي</label><input id="pM12" type="number" value="${p ? p.m12 / 100 : ''}"></div></div>
    <button class="btn p full" onclick="savePlan()">حفظ الباقة</button>`
}
async function savePlan() {
  await run(async () => {
    await api('adminPlanUpsert', { code: $('pCode').value.trim(), name: $('pName').value.trim(), m3: numRial('pM3'), m6: numRial('pM6'), m12: numRial('pM12'), features: [] })
    toast('تم حفظ الباقة'); viewPackages()
  })
}
async function togglePlan(code) { await run(async () => { await api('adm.packageToggle', { code }); viewPackages() }) }
async function addDiscount() { await run(async () => { await api('adminDiscountUpsert', { kind: $('dKind').value, value: Number($('dVal').value), reason: $('dReason').value.trim() }); toast('تمت إضافة الخصم'); viewPackages() }) }
async function delDiscount(id) { await run(async () => { await api('adminDiscountDelete', { id }); viewPackages() }) }

/* 11 — تسجيل مصروف */
let expenseProof = ''
async function viewExpense() {
  const funds = await api('adm.funds')
  const rows = await api('adm.expenses')
  $('view').innerHTML = `
    <div class="card">
      <div class="field"><label>* نوع المصروف</label><select id="xKind">${['تشغيل وصيانة', 'رواتب', 'تطوير وصيانة', 'تسويق', 'خوادم وبنية تحتية', 'أخرى'].map(k => `<option>${k}</option>`).join('')}</select></div>
      <div class="field"><label>* المبلغ</label><input id="xAmt" type="number" min="1" placeholder="25,000"></div>
      <div class="field"><label>* الصندوق</label><select id="xFund">${funds.map(f => `<option>${esc(f.name)}</option>`).join('')}</select></div>
      <div class="field"><label>* التاريخ</label><input id="xDate" type="date" value="${new Date().toISOString().slice(0, 10)}"></div>
      <div class="field"><label>البيان</label><textarea id="xNote" rows="2" placeholder="صيانة دورية للمحل"></textarea></div>
      <div class="field"><label>إرفاق صورة (اختياري)</label><input id="xProof" type="file" accept="image/jpeg" onchange="attachExpenseProof(this)"></div>
      <button class="btn p full" onclick="saveExpense()">إرسال للمراجعة 📤</button>
    </div>
    <h2>آخر المصروفات</h2><div class="card">${rows.slice(0, 10).map(e => `<div class="row"><div class="main"><div class="name">${esc(e.kind)}</div><div class="meta">${date(e.created)} · ${esc(e.fund)} ${e.has_proof ? '📎' : ''}</div></div><span class="price" style="color:var(--no)">− ${rials(e.amount)}</span>${e.has_proof ? `<button class="btn g sm" onclick="showExpenseProof('${esc(e.id)}')">📎</button>` : ''}</div>`).join('') || '<div class="empty">لا مصروفات</div>'}</div>
    <div id="expProofBox" class="card hidden"></div>`
}
function attachExpenseProof(input) {
  const f = input.files?.[0]; if (!f) return
  if (f.size > 2500000) { toast('الصورة كبيرة جدًا'); input.value = ''; return }
  const rd = new FileReader(); rd.onload = () => { expenseProof = String(rd.result); toast('تم إرفاق الصورة') }; rd.readAsDataURL(f)
}
async function saveExpense() {
  await run(async () => {
    await api('adm.expenseAdd', { kind: $('xKind').value, amount: numRial('xAmt'), fund: $('xFund').value, note: $('xNote').value.trim(), proof: expenseProof || undefined })
    expenseProof = ''; toast('تم تسجيل المصروف'); viewExpense()
  })
}
async function showExpenseProof(id) {
  await run(async () => {
    const p = await api('adm.expenseProof', { id })
    const el = $('expProofBox'); el.classList.remove('hidden'); el.innerHTML = `<img class="proof" src="${esc(p.data)}" alt="إثبات المصروف">`
    el.scrollIntoView({ behavior: 'smooth' })
  })
}

/* 12 — سجل الرقابة */
async function viewAudit() {
  const rows = await api('adm.audit', { entity: state.auditFilter })
  const today = new Date().toDateString()
  $('view').innerHTML = `
    <div class="grid2"><div class="kpi g"><div class="t">عملية اليوم</div><div class="v">${rows.filter(a => new Date(a.created).toDateString() === today).length}</div></div>
    <div class="kpi w"><div class="t">تحتاج مراجعة</div><div class="v">${rows.filter(a => a.action.includes('approve') || a.action.includes('record')).length}</div></div></div>
    <div class="search"><input placeholder="ابحث في السجل" value="${esc(state.auditSearch || '')}" oninput="state.auditSearch=this.value;const q=this.value.toLowerCase();document.querySelectorAll('#auditList .row').forEach(r=>r.style.display=r.innerText.toLowerCase().includes(q)?'':'none')"></div>
    <div class="tabs">${[['', 'الكل'], ['collection', 'مالية'], ['sub_request', 'اشتراكات'], ['employee', 'صلاحيات'], ['expense', 'مصروفات']].map(([k, t]) => `${
      `<button class="${state.auditFilter === k ? 'on' : ''}" onclick="state.auditFilter='${k}';viewAudit()">${t}</button>`}`).join('')}</div>
    <div class="card" id="auditList">
      ${rows.map(a => `<div class="row"><div class="main"><div class="name">${esc(a.action)} <span class="badge ${a.action.includes('approve') ? 'ok' : 'wait'}">${a.action.includes('approve') ? 'معتمد' : 'قيد المراجعة'}</span></div><div class="meta">بواسطة: ${esc(a.actor)} · ${time(a.created)} · ${date(a.created)}${a.reason ? ' · ' + esc(a.reason) : ''}</div></div><span style="color:var(--mut)">‹</span></div>`).join('') || '<div class="empty">لا توجد عمليات مسجلة</div>'}
    </div>
    <div class="card" style="background:var(--ps);border:none;color:var(--p);text-align:center;font-size:12px;font-weight:700">ℹ️ السجل للقراءة فقط</div>`
}

// Load storefront helper caches for edit forms / search
async function hydrateCache() {
  await Promise.allSettled([
    api('adm.packages').then(v => { window._plans = v }),
    api('adminTickets').then(v => { window._tickets = v })
  ])
}
if (token) {
  api('adm.me').then(m => {
    me = m; $('login').classList.add('hidden'); $('shell').classList.remove('hidden')
    hydrateCache(); render()
  }).catch(() => { token = ''; sessionStorage.removeItem('oyo_adm') })
}
if ('serviceWorker' in navigator) {
  navigator.serviceWorker.register('/admin/sw.js').catch(() => {})
}
