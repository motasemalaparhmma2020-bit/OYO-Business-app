# Deliberate Technical Debt — ديون تقنية مقصودة

**التاريخ:** 27 ديسمبر 2026 · **الأساس:** تدقيق `kmp-audit` على `main` (`python3 .claude/skills/kmp-audit/scripts/audit_project.py`) · **القاعدة:** مسجَّل هنا = لا يُصلَح الآن، ولا يُعاد فتحه بلا طلب.

النتيجة الإجمالية للتدقيق: 4 HIGH · 138 MEDIUM · 1431 LOW · 13 INFO. البنود أدناه مقصودة، وما ليس هنا يبقى مرشّحاً للعمل.

---

## 1. شاشات «إله» — HIGH الثلاثة

| الموضع | الملاحظة | القرار |
| --- | --- | --- |
| `shared/.../ui/MainAppScreen.kt:94` | 13 `LaunchedEffect` | نمط OYO — شاشات تحمل حالتها بلا NavHost. لا تُرحَّل حتى إشعار آخر. الترحيل = عمل شهور بلا عائد مستخدم. |
| `shared/.../ui/OyoExchangeScreen.kt:190` | 8 `LaunchedEffect` | كما أعلاه |
| `shared/.../ui/SecureTools.kt:65` | 5 `LaunchedEffect` | كما أعلاه |

**سبب القبول:** الحالة والآثار الجانبية ممسوكة داخل الشاشة عمداً؛ لا ViewModel ولا NavHost في التطبيق. «الإصلاح» يعني إدخال طبقة معمارية كاملة (NavHost + ViewModel + حقن) لا يطلبها المستخدم ولا يغيّر سلوكاً يراه.

**شرط إعادة الفتح:** قرار صريح بالانتقال إلى نمط مضيف تنقّل — وحينها تُعالَج الثلاثة في دفعة واحدة، لا متفرقة.

---

## 2. `raw component bypass` (56) + `OyoTheme`/`MaterialTheme`

**القرار:** دين مقصود حتى لوحة التوكنز — أولوية القادمة.

- 56 موضعاً يستخدم مكوّن Material خاماً (`Button`, `Card`, `AlertDialog`, `OutlinedTextField`, `TextButton`, `OutlinedButton`, `FilterChip`, `IconButton`) بدل `App*` في نظام التصميم.
- `ui/theme/OyoTheme.kt` يلفّ `MaterialTheme` فيمنع امتلاك التوكنز عبر `CompositionLocalProvider` + `AppTheme` (ملاحظة `kmp-audit` من نوع `design-system`).

**لماذا الآن؟** لأن الأثر مضاعف: لوحة توكنز واحدة + `App*` تُغلق 56 ملاحظة وتضمن تناسق الوضع الفاتح/الداكن في وقت واحد.

---

## 3. `hardcoded ui string` (1297)

**القرار:** طبيعي في تطبيق عربي أحادي اللغة. لا تُحوَّل إلى `Res.string`.

**سبب القبول:** الواجهة عربية بالكامل ولا جمهور متعدد اللغات. تحويل 1297 نصاً إلى `composeResources` يضيف ملفات ومراجع بلا فائدة مستخدم، ويزيد كلفة كل تعديل واجهة لاحق. يبقى النص داخل `Text()` مقبولاً ما لم يُطلب تعريب/تعدد لغات.

---

## 4. ملاحظات تدقيق لا تُعالَج

| الملاحظة | العدد | لماذا لا |
| --- | --- | --- |
| `agent-setup` | 3 | لا `agents/` ولا `rules/` ولا `.agents/` مزدوجة — قواعد OYO في جذر `AGENTS.md` و`skills/README.md`، والنسخ المزدوجة تشعّب المصدر |
| `inline unnamed regex` · `value class opportunity` · `duplicate code block` | 33 · 28 · 53 | مرشّحة لعمل لاحق رخيص، وليست ديناً مقصوداً — تُقاس عند لمس ملفاتها |
