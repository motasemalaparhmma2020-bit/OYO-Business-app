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
| `/` الرئيسية | `DashboardScreen` | مطابقة كاملة مع بيانات حقيقية |
| `/dashboard` لوحة التحكم | الرئيسية التجارية + التقارير | مدموجة |
| `/pos`, `/cart`, `/customer`, `/receipt` | `MobilePosScreen` | مطابقة مع المحرك الحالي |
| `/product-search` | نقطة البيع + المخزون | بحث وباركود |
| `/transactions` | سجل الحركات `JournalList` | مطابقة |
| `/services`, `/sections`, `/quick`, `/customize` | تبويب خدمات أويو + ورقة العمليات السريعة | `customize` غير منفذ محرّكيًا |
| `/notifications` | تبويب التنبيهات | |
| `/onboarding` | `PersonalSetupScreen` + اختيار الحساب | |
| `/splash` | شاشة تشغيل الويب | |

## 5. لقطات التحقق الفعلية

اللقطات في `docs/ui-captures` ملتقطة من الـ canvas الحقيقي للتطبيق (البناء القديم والجديد)
عبر فرض `preserveDrawingBuffer` وقت التشغيل، لأن أداة التقاط الشاشة في بيئة الفحص لا تُخرج إطارات مرئية:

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
- تخصيص شبكة خدمات الرئيسية: غير منفذ في المحركات؛ زر «الكل» يفتح كل الخدمات.
- مسح الباركود بالكاميرا في نقطة البيع: غير متاح؛ البحث بالباركود النصي يعمل.
- الطباعة والمشاركة من شاشة فاتورة البيع: تعتمد أدوات المنصة الحالية.
- المزامنة السحابية تتطلب ربط الجهاز من OYO Connect؛ تُعرض حالتها الفعلية كما هي دون اختلاق.
