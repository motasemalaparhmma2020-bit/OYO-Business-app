# OYO Design System — مطابق لمرجع Lovable

هذا الملف يوثّق القيم **المقيسة فعلياً** من `styles.css` و`src/components/oyo/*` في مستودع
`lynx-pixel-to-interface`، لا قيماً منسوخة يدوياً. كل رقم هنا قابل لإعادة التوليد بالأدوات المذكورة.

## 1) مصدر الحقيقة

| المصدر | الاستخدام |
|---|---|
| `motasemalaparhmma2020-bit/lynx-pixel-to-interface` → `src/styles.css` | رموز الألوان (`oklch`) وسلّم الزوايا |
| `src/components/oyo/*.tsx` | بنية المكوّنات ومقاساتها |
| `src/routes/*.tsx` | الشاشات والعناصر التفاعلية |
| `https://oyo-business-appdaisein.lovable.app` | المرجع الحيّ للتحقق البصري |
| `tools/extract-inventory.mjs` | يولّد `docs/design-baseline/design-inventory.{md,json}` |
| `tools/token-diff.mjs` | يقارن رموز CSS بقيم Kotlin |
| `tools/gen-css-tokens.mjs` | يولّد كتلة `OyoCss` في Kotlin من CSS |

## 2) الألوان

كل الألوان تُقرأ من `OyoCss` (مرآة camelCase لرموز `:root` في CSS). لا يُسمح بقيمة `Color(0x…)`
داخل أي شاشة؛ الاستثناء الوحيد الموثّق هو ألوان العلم في `PersonalSetupScreen.kt` لأنها رسم لا رمز تصميم.

الرموز المتاحة (28): `background foreground card cardForeground popover popoverForeground primary
primaryForeground primaryStrong primaryDeep primarySoft secondary secondaryForeground muted
mutedForeground accent accentForeground destructive destructiveForeground success successSoft
warning warningSoft border input ring chart1..chart5`.

القيم الأساسية المقيسة: `primary #1677FF` · `background #F5F7FA` · `card #FFFFFF` ·
`foreground #1F2937` · `mutedForeground #6B7280` · `border #E5E9F0` · `primaryDeep #0B2A6B`.

الأسماء البديلة القديمة (`Blue`, `Bg`, `Pale`, `Ink`, `Muted`, `Border`, `Green`, `Red`, `Shape`)
**حُذفت نهائياً** في المرحلة م4، ويحرس `OyoDesignTokensTest` عدم رجوعها.

## 3) الزوايا والظلال

| الرمز | المرجع (CSS) | Kotlin |
|---|---|---|
| `--radius-sm` | 10px | `OyoRadius.sm` |
| `--radius-md` | 12px | `OyoRadius.md` |
| `--radius-lg` | 14px | `OyoRadius.lg` |
| `--radius-xl` | 18px | `OyoRadius.xl` |
| `--radius-2xl` | 22px | `OyoRadius.card` |
| `--radius-3xl` | 26px | `OyoRadius.hero` |
| زر | 22px / ارتفاع 52px | `OyoRadius.buttonShape` / `BigButton` |
| زر عائم | 56px دائري | `OyoElevation.fab` |

## 4) المكوّنات (مقابل واحد لواحد)

| المرجع | Kotlin | ملاحظة |
|---|---|---|
| `Screen` | `OyoScreen` | هيدر + محتوى + فوتر + شريط |
| `PageHeader` | `OyoHeader` | 44dp أيقونات، زاوية 18 |
| `BlueHeader` / `BlueBody` | `PosHeader` / `PosBody` | شريط علوي منحني 26 |
| `BottomNav` | `OyoNavigation` | أيقونة 24، FAB 56، ارتفاعات 54 |
| `Panel` | `Panel` | يقبل `modifier`, `onClick`, `color` |
| `SectionTitle` | `SectionTitle` | عنوان + إجراء اختياري |
| `ServiceTile` / `ActionTile` | `ServiceTile` / `ActionTile` | بلاطة خدمة / بلاطة إجراء |
| `Chip` | `OyoChip` | حبوب pill، نشطة = `primary` |
| `BigButton` | `BigButton` | 52px، 22px، Primary/Outline |
| `Money` | `rials()` | تنسيق موحّد |
| `BottomSheet` + `SheetOptions` | `OyoSheet` + `SheetOptions` | أوراق سفلية |
| `QtyStepper` / `Stepper` | `QtyButton` | عدّاد كمية |
| `EmptyState` | `EmptyState` | حالة فارغة موحدة |
| `Logo` / `AiMark` | `OyoMark` / `AiMark` | العلامة |

## 5) الشاشات المنقولة

الرئيسية · نقطة البيع · السلة · الدفع · الإيصال · المخزون · المشتريات · العملاء والموردون ·
كافة الخدمات · تخصيص الخدمات · العمليات السريعة · التنبيهات · المزيد/الأقسام · الصناديق ·
سجل الحركات · التقارير · اختيار الحساب.

## 6) استثناءات موثّقة من قاعدة «100%»

1. **عناصر `comingSoon` في المرجع** («إضافة عميل»، «مسح الباركود»، «التصدير»): التطبيق يتجاوزها
   لأنها موصولة بمحركات حقيقية.
2. **تذييل «الأرقام المعروضة بيانات تجريبية»**: يظهر فقط في وضع العرض التجريبي؛ إظهاره مع بيانات
   حقيقية ادّعاء كاذب.
3. **«المتاح» وزر الشراء بالكرتون** في بطاقة المنتج: وُضعا في موضعي `unit` و`price` في المرجع
   بدل حذفهما، لأن حذفهما خسارة وظيفية.
4. **`FilterChip` مع `enabled`** في شاشة الأفراد: مكوّن OYO لا يدعم حالة تعطيل، فبقي المكوّن الأصلي.
5. **حالة تعطيل زر الإتمام** في POS: موجودة في المرجع ويجب أن تبقى.

## 7) كيف تتحقق

```bash
node tools/extract-inventory.mjs <lynx-repo> docs/design-baseline   # جرد الشاشات والأزرار
node tools/token-diff.mjs <styles.css> <OyoTokens.kt> out.md        # فرق الألوان
node tools/gen-css-tokens.mjs <styles.css> css-tokens.kt.txt        # توليد OyoCss
gradlew :shared:compileKotlinWasmJs                                 # تحقق الترجمة
gradlew :webApp:wasmJsBrowserDistribution && firebase deploy --only hosting
```

الحد الواقعي: التطابق البايتي غير ممكن بين DOM/Tailwind وCompose/Canvas؛ المعيار هو تطابق الرموز
تماماً، وانحراف ≤2px عند 390px للعناصر الثابتة، وتغطية كاملة للعناصر التفاعلية.
