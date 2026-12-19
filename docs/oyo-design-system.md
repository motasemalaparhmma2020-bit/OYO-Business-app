# OYO Design System — من مرجع Lovable إلى تطبيق Compose

هذه الوثيقة هي العقد البصري المركزي. القيم مستخرجة من مستودع التصميم المرجعي المعتمد
`motasemalaparhmma2020-bit/lynx-pixel-to-interface` (ملف `src/styles.css` والمكونات في
`src/components/oyo`)، ومنفَّذة في التطبيق الحقيقي عبر
`shared/src/commonMain/kotlin/com/oyoplast/myoyobusinessapp/ui/theme/OyoTokens.kt`
و`ui/screens/OyoComponents.kt`.

## 1. الألوان (oklch → sRGB)

| الدور | المصدر oklch | القيمة | Compose |
|---|---|---|---|
| الخلفية | `oklch(0.975 0.005 258.3)` | `#F5F7FA` | `OyoBackground` |
| النص الأساسي | `oklch(0.278 0.03 256.8)` | `#1F2937` | `OyoTextPrimary` |
| الأساسي | `oklch(0.599 0.219 259)` | `#1677FF` | `OyoPrimary` |
| الأساسي القوي | `oklch(0.504 0.21 261)` | `#0958D9` | `OyoPrimaryStrong` |
| الأساسي العميق | `oklch(0.309 0.119 262.5)` | `#0B2A6B` | `OyoPrimaryDeep` |
| الأساسي الناعم | `oklch(0.942 0.028 256.5)` | `#E0EDFF` | `OyoPrimarySoft` |
| الثانوي/الحيادي | `oklch(0.96 0.008 253.9)` | `#EEF2F7` | `OyoMuted` |
| نص ثانوي | `oklch(0.551 0.023 264.4)` | `#6B7280` | `OyoTextSecondary` |
| النجاح | `oklch(0.627 0.17 149.2)` | `#16A34A` | `OyoSuccess` |
| خلفية النجاح | `oklch(0.962 0.043 156.7)` | `#DCFCE7` | `OyoSuccessSoft` |
| التحذير | `oklch(0.75 0.16 70)` | `#ED990E` | `OyoWarning` |
| خلفية التحذير | `oklch(0.96 0.05 85)` | `#FFF0CC` | `OyoWarningSoft` |
| الخطأ | `oklch(0.582 0.224 25.6)` | `#E11D2A` | `OyoDanger` |
| الحدود | `oklch(0.933 0.01 261.8)` | `#E5E9F0` | `OyoBorder` |

التدرج الأساسي: `linear-gradient(135deg, primary, primary-strong)` → `OyoGradientBrush`.

## 2. المقاسات والمسافات (مقيسة من الموقع المرجعي المباشر)

قياسات فعلية من الصفحة الرئيسية في المتصفح عند عرض 320px:

| العنصر | المرجع | Compose |
|---|---|---|
| عنوان الشاشة | 24px / 700 / سطر 30px | `OyoType.screenTitle` = 24sp Bold |
| البطاقة المالية | نصف قطر 26px، حشو 16px، تدرج 135° | `OyoRadius.hero` = 26dp، `OyoGradientBrush` |
| البطاقة العادية | نصف قطر 22px، ظل ناعم | `OyoRadius.card` = 22dp، `OyoElevation.card` = 3dp |
| الشريط السفلي | ارتفاع 62px، نصف قطر علوي 26px | `OyoNavigation` مع FAB |
| الزر العائم | 56×56px دائري، ظل أزرق | FAB = 56dp |
| أيقونة الترويسة | 44×44px، نصف قطر 18px | `HeaderIcon` = 44dp، `OyoRadius.xl` |
| بلاطة خدمة | 88-106×90px | `ServiceTile` (وزن متساوٍ، ارتفاع أدنى ~86dp) |
| مسافات | 4/8/12/16/20/24px | `OyoSpace` |
| الخط | IBM Plex Sans Arabic 400/600/700 | نفسه مضمّنًا في `composeResources` |

ظلال: البطاقة `0 1px 2px 4% + 0 4px 16px 5%`، الزر العائم `0 8px 20px 40% primary`.

## 3. المكونات المشتركة (Lovable → Compose)

| Lovable | Compose | ملاحظات |
|---|---|---|
| `Screen` | تركيبة `MainAppScreen`/`PersonalFinanceScreen` | المحتوى يتمدد، الشريط السفلي ثابت |
| `PageHeader` | `OyoHeader` | عنوان + جمع فرعي + أيقونة إشعارات/صلاحيات + شعار OYO + الدعم |
| `BlueHeader`/`BlueBody` | `PosHeader` داخل شاشات البيع | ترويسة متدرجة مع شريط فاصل مستدير |
| `BottomNav` | `OyoNavigation` | تبويبات + زر إضافة مركزي عائم |
| `Panel` | `Panel` | ظل ناعم بدون حدود، 22dp |
| `SectionTitle` | `SectionTitle` | مع إجراء اختياري |
| `ServiceTile` / `ActionTile` | `ServiceTile` / `ActionTile` | أيقونات 24-30dp |
| `Chip` | `OyoChip` | حبوب قابلة للتمرير أفقيًا |
| `BigButton` (primary/outline) | `BigButton(OyoButtonVariant)` | ارتفاع 52dp، نصف قطر 22dp |
| `Money` | `Text` + `rials()`/`money()` | التنسيق من المحركات الحقيقية |
| `EmptyState` | `EmptyState` | أيقونة + عنوان + تلميح |
| `BottomSheet` + `SheetOptions` | `OyoSheet` + `SheetOptions` | Material3 ModalBottomSheet |
| `SyncPill`/`SyncLegend` | `OyoPill` + شريحة المزامنة في الرئيسية | حالات المزامنة الحقيقية |
| `QtyStepper` | `QtyButton` في نقطة البيع | |
| `Stepper` | خطوات النماذج القائمة | |

## 4. مطابقة الواجهات

| Lovable | التطبيق الحقيقي | الحالة |
|---|---|---|
| `__root.tsx` غلاف التطبيق | `MainAppScreen` + `OyoHeader` + `OyoNavigation` | تخطيط Compose موحد |
| `/` الرئيسية | `DashboardScreen` | تخطيط المرجع مع بيانات حقيقية |
| `/dashboard` لوحة التحكم | الرئيسية التجارية + `ReportsScreen` | مدموجة |
| `/pos`, `/cart`, `/customer`, `/payment`, `/receipt` | `MobilePosScreen` وتدفق إتمام البيع | مربوطة بمحرك البيع |
| `/sale-invoice` | `PosScreen` | إنشاء البيع عبر محرك POS |
| `/purchase-invoice` | `PurchasesScreen` | مربوطة بمحرك المشتريات |
| `/inventory` | `MobileInventoryScreen` | إدارة مخزون فعلية؛ تتجاوز نموذج العرض |
| `/product-search` | بحث POS والمخزون | بحث وباركود نصي |
| `/transactions` | سجل الحركات `JournalList` | بحث وفلاتر على قيود المحاسبة |
| `/services`, `/sections` | دليل خدمات أويو المصنّف، مع ربط العناصر بالوجهات المتاحة فعليًا | لا يُعرض فرع غير مدعوم بمحرك |
| `/quick` | ورقة العمليات السريعة | أوامر حقيقية فقط |
| `/customize` | شاشة تخصيص مستقلة للخدمات الرئيسية | حفظ محلي، مع ترتيب قابل للتغيير |
| `/notifications` | تنبيهات مخزون حقيقية | لا تُنسخ إشعارات المزامنة التجريبية |
| `/onboarding` | `PersonalSetupScreen` + اختيار الحساب | |
| `/splash` | شاشة تشغيل الويب | |

يغطي الجدول ملفات المسارات العشرين الحالية في `src/routes`، بما فيها المسارات المدمجة في تدفقات Compose بدل إنشاء شاشة منفصلة لكل URL.

### 4.1 تغطية واجهات الحساب التجاري (القائمة المطلوبة)

| # | الواجهة | التنفيذ | الحالة |
|---|---|---|---|
| 1 | الصفحة الرئيسية | `DashboardScreen` | مطابقة كاملة بالبيانات الحقيقية |
| 2 | نقطة البيع POS | `MobilePosScreen` | مطابقة |
| 3 | المبيعات | `InvoiceControlsScreen` (SALES) | موحدة |
| 4 | فاتورة بيع جديدة | تدفق `MobilePosScreen` | مطابقة |
| 5 | تفاصيل فاتورة البيع | خطوة الإيصال + `InvoiceControlsScreen` | مطابقة |
| 6 | مرتجعات المبيعات | `InvoiceControlsScreen` | موحدة |
| 7 | المشتريات | `PurchasesScreen` | موحدة |
| 8 | فاتورة شراء جديدة | `PurchasesScreen` | موحدة |
| 9 | مرتجعات المشتريات | `InvoiceControlsScreen` | موحدة |
| 10 | المخزون | `MobileInventoryScreen` | مطابقة |
| 11 | إضافة وتعديل المنتجات | `MobileInventoryScreen` | مطابقة |
| 12 | الباركود | صفحة البحث بالباركود | مكتمل (بدون كاميرا) |
| 13 | العملاء | `CustomersSuppliersScreen` | موحدة |
| 14 | الموردون | `CustomersSuppliersScreen` | موحدة |
| 15 | الديون والذمم | العملاء/الموردون + ديون الحساب الشخصي | موحدة |
| 16 | التحصيل | `VoucherEditor` | موحدة |
| 17 | سندات القبض | `VoucherEditor` | موحدة |
| 18 | سندات الصرف | `VoucherEditor` | موحدة |
| 19 | الصناديق والحسابات | `CashStatementScreen` | موحدة |
| 20 | العملات وأسعار الصرف | `CurrencyManagement` | موحدة |
| 21 | التقارير المالية | `ReportsScreen` | مطابقة |
| 22 | الأرباح والخسائر | `ReportsScreen` | مطابقة |
| 23 | كشوف الحسابات | `JournalList` / الصناديق | موحدة |
| 24 | الفروع | لا محرك فروع؛ مبدّل الحسابات الحقيقي | فجوة موثقة |
| 25 | الموظفون والصلاحيات | `demoRole` + حوار الصلاحيات | موحدة |
| 26 | الإشعارات | تبويب التنبيهات | موحدة |
| 27 | الإعدادات | تبويب حسابي | موحدة |
| 28 | الحساب التجاري | تبويب حسابي | موحدة |
| 29 | النسخ الاحتياطي | `EncryptedBusinessBackup` | موحدة |
| 30 | المزامنة | `SyncPanel` | موحدة |
| 31 | مساعد أويو AI | `OyoAssistantChat` | مطابقة |
| 32 | أوامر الشراء | `PurchasesScreen` | موحدة |
| 33 | الخصومات والعروض | خصم نقطة البيع | مكتملة |
| 34 | الطباعة وتصدير PDF | أدوات المنصة | جزئية موثقة |
| 35 | إدارة المتجر الإلكتروني | `MobileInventoryScreen` (المتجر) | موحدة |
| 36 | الطلبات الواردة والصادرة | `MobileInventoryScreen` (الطلبات) | موحدة |

«موحدة» تعني أن الشاشة ترث نظام التصميم المركزي (الترويسة، البطاقات، الأزرار، الشريط السفلي) دون إعادة بناء كاملة. الحساب الشخصي (15 واجهة) وOYO Connect والمتجر ومساعد أويو موحدة بنفس المكونات أو نفس الرموز في ملفات الويب.

## 5. لقطات التحقق الفعلية

اللقطات في `docs/ui-captures` ملتقطة من الـ canvas الحقيقي للتطبيق (البناء القديم والجديد)
عبر فرض `preserveDrawingBuffer` وقت التشغيل، لضمان التقاط الإطار المرسوم نفسه بدقة دون أي طبقة وسيطة:

| الملف | الوصف |
|---|---|
| `01-before-home-390.png` | الرئيسية التجارية قبل التعديل (البناء الحالي على main) |
| `02-after-home-320.png` | الرئيسية بعد التعديل عند 320px |
| `03-after-home-390.png` | الرئيسية بعد التعديل عند 390px |
| `04-after-home-480.png` | الرئيسية بعد التعديل عند 480px |
| `05-after-quick-actions-390.png` | ورقة العمليات السريعة مفتوحة من الزر العائم |
| `06-compare-home-390.png` | مقارنة جانبية قبل/بعد |

## 6. الفجوات الحقيقية (موثقة، غير مدّعى إنجازها)

- اختيار الفروع: لا يوجد محرك فروع في التطبيق؛ زر المحل يفتح مبدّل الحسابات الحقيقي.
- إشعارات المزامنة والنسخ الاحتياطي في نموذج Lovable تجريبية؛ يعرض التطبيق تنبيهات المخزون الفعلية فقط.
- مسح الباركود بالكاميرا في نقطة البيع: غير متاح؛ البحث بالباركود النصي يعمل.
- الطباعة والمشاركة من شاشة فاتورة البيع: تعتمد أدوات المنصة الحالية.
- المزامنة السحابية تتطلب ربط الجهاز من OYO Connect؛ تُعرض حالتها الفعلية كما هي دون اختلاق.
