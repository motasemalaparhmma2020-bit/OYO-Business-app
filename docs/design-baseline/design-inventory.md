# جرد التصميم — مستخرج آلياً من كود لينكس

المصدر: `motasemalaparhmma2020-bit/lynx-pixel-to-interface` — `src/routes/*.tsx` (23 ملفاً).
مولَّد بـ`tools/extract-inventory.mjs` — لا تُحرّر يدوياً، أعد التشغيل.

## الإجمالي

| النوع | العدد |
|---|---|
| زر (button) | 51 |
| ورقة سفلية (BottomSheet) | 16 |
| رابط (Link) | 13 |
| زر رئيسي (BigButton) | 12 |
| حالة فارغة (EmptyState) | 11 |
| خيارات ورقة (SheetOptions) | 9 |
| عنوان قسم (SectionTitle) | 8 |
| شريحة (Chip) | 5 |
| غير مبني (comingSoon) (comingSoon) | 4 |
| بلاطة خدمة (ServiceTile) | 3 |
| بلاطة إجراء (ActionTile) | 2 |
| عدّاد كمية (QtyStepper) | 1 |
| شريط خطوات (Stepper) | 1 |

المجموع: **136 عنصراً** في 23 ملف مسار.

## لكل شاشة

### `/_layout` — OYO Business OS

- الترويسة: —

| العنصر | النص | الهدف | ملاحظة |
|---|---|---|---|
| رابط | Go home | / |  |
| زر | Try again | — |  |

### `/cart` — سلة المبيعات | OYO Business OS

- الترويسة: BlueHeader — «سلة المبيعات»
- التبويب النشط: المبيعات
- مكونات مستوردة: BigButton، BlueBody، BlueHeader، BottomSheet، EmptyState، Money، Panel، QtyStepper، Screen

| العنصر | النص | الهدف | ملاحظة |
|---|---|---|---|
| زر رئيسي | متابعة | /customer | له حالة تعطيل. أيقونة: ArrowLeft |
| زر رئيسي | تطبيق الخصم | — |  |
| رابط | العودة إلى نقطة البيع | /pos |  |
| زر | حذف ${p.name} | — | أيقونة: Trash2 |
| زر | أيقونة: Pencil | — | أيقونة: Pencil |
| ورقة سفلية | قيمة الخصم | — |  |
| حالة فارغة | السلة فارغة | — |  |
| عدّاد كمية | {± كمية} | — |  |

### `/customer` — العميل والخصم | OYO Business OS

- الترويسة: BlueHeader — «العميل والخصم»
- التبويب النشط: المبيعات
- مكونات مستوردة: BigButton، BlueBody، BlueHeader، comingSoon، EmptyState، Money، Panel، Screen، SectionTitle

| العنصر | النص | الهدف | ملاحظة |
|---|---|---|---|
| زر رئيسي | متابعة للدفع | — | له حالة تعطيل.  |
| رابط | أضف أصنافاً أولاً | /pos |  |
| زر | — | — |  |
| زر | إضافة عميل | comingSoon: إضافة عميل | أيقونة: UserPlus |
| زر | — | — |  |
| حالة فارغة | لا يوجد عميل بهذا الاسم أو الرقم | — |  |
| عنوان قسم | قائمة العملاء ( ) | — |  |
| عنوان قسم | الخصم | — |  |
| غير مبني (comingSoon) | إضافة عميل | comingSoon: إضافة عميل |  |

### `/customers` — العملاء | OYO Business OS

- الترويسة: BlueHeader — «العملاء»
- التبويب النشط: المزيد
- مكونات مستوردة: BlueBody، BlueHeader، BottomSheet، EmptyState، Money، Panel، Screen

| العنصر | النص | الهدف | ملاحظة |
|---|---|---|---|
| زر | بيانات تجريبية | — |  |
| زر | عملائي | — |  |
| زر | تسجيل الخروج | — |  |
| زر | إضافة عميل | — | أيقونة: Plus |
| زر | — | — |  |
| زر | إعادة المحاولة | — |  |
| زر | تفاصيل ${customer.name} | — | أيقونة: UsersRound |
| زر | إعادة ضبط البحث | — |  |
| زر | السابق | — | له حالة تعطيل.  |
| زر | التالي | — | له حالة تعطيل.  |
| زر | تعديل بيانات العميل | — |  |
| زر | إغلاق التفاصيل | — |  |
| ورقة سفلية | — | — |  |
| ورقة سفلية | — | — |  |
| حالة فارغة | إعادة ضبط البحث | — |  |

### `/customize` — تخصيص الخدمات الرئيسية | OYO Business OS

- الترويسة: PageHeader — «تخصيص الخدمات الرئيسية»
- التبويب النشط: الرئيسية
- مكونات مستوردة: BigButton، PageHeader، Panel، Screen، SectionTitle، SERVICE_ICONS، ServiceTile

| العنصر | النص | الهدف | ملاحظة |
|---|---|---|---|
| زر رئيسي | حفظ التخصيص | / |  |
| زر | اسحب لإعادة الترتيب | — | له حالة تعطيل. أيقونة: GripVertical |
| زر | استعادة الافتراضي | — |  |
| بلاطة خدمة | — | — |  |
| عنوان قسم | الخدمات المفعلة ( / ) | — |  |
| عنوان قسم | خدمات إضافية ( ) | — |  |

### `/dashboard` — لوحة التحكم الرئيسية | OYO Business OS

- الترويسة: —
- التبويب النشط: الرئيسية
- مكونات مستوردة: BottomSheet، comingSoon، Money، Panel، Screen، SectionTitle، SheetOptions

| العنصر | النص | الهدف | ملاحظة |
|---|---|---|---|
| رابط | الإشعارات | /notifications |  |
| رابط | كل الأقسام | /sections |  |
| زر | أيقونة: Store | — | أيقونة: Store |
| زر | — | — |  |
| ورقة سفلية | اختر الفرع | — |  |
| خيارات ورقة | {قائمة خيارات} | — |  |
| عنوان قسم | الاختصارات السريعة | — |  |

### `/` — الرئيسية | OYO Business OS

- الترويسة: PageHeader — «صباح الخير»
- التبويب النشط: الرئيسية
- مكونات مستوردة: BottomSheet، comingSoon، Money، PageHeader، Panel، Screen، SectionTitle، SERVICE_ICONS، ServiceTile، SheetOptions، SyncLegend، TXN_ICONS

| العنصر | النص | الهدف | ملاحظة |
|---|---|---|---|
| رابط | تخصيص | /customize |  |
| رابط | عرض الكل | /transactions |  |
| رابط | · | /transactions |  |
| زر | أيقونة: ChevronDown | — | أيقونة: ChevronDown |
| زر | حفظ محلي | — | أيقونة: HardDrive |
| زر | أداء متجرك هذا الأسبوع المبيعات ↑ 12% مقارنة بالأسبوع الماضي | /dashboard | أيقونة: Panel |
| بلاطة خدمة | — | — |  |
| ورقة سفلية | اختر الفرع | — |  |
| ورقة سفلية | حالات العمليات | — |  |
| خيارات ورقة | {قائمة خيارات} | — |  |
| عنوان قسم | خدماتي | — |  |
| عنوان قسم | آخر العمليات | — |  |

### `/inventory` — المخزون | OYO Business OS

- الترويسة: BlueHeader — «المخزون»
- التبويب النشط: المخزون
- مكونات مستوردة: BlueBody، BlueHeader، BottomSheet، Chip، EmptyState، Money، Panel، Screen

| العنصر | النص | الهدف | ملاحظة |
|---|---|---|---|
| شريحة | كل الفئات | — |  |
| شريحة | {خيار ديناميكي} | — |  |
| زر | — | — |  |
| زر | تفاصيل ${p.name} | — | أيقونة: Money |
| زر | إعادة ضبط البحث | — |  |
| زر | إغلاق التفاصيل | — |  |
| ورقة سفلية | — | — |  |
| حالة فارغة | لا توجد أصناف مطابقة | — |  |

### `/notifications` — الإشعارات | OYO Business OS

- الترويسة: BlueHeader — «الإشعارات»
- التبويب النشط: الرئيسية
- مكونات مستوردة: BlueBody، BlueHeader، BottomSheet، EmptyState، Panel، Screen، SheetOptions

| العنصر | النص | الهدف | ملاحظة |
|---|---|---|---|
| زر | أيقونة: ListFilter | — | أيقونة: ListFilter |
| زر | تحديد الكل كمقروء | — | له حالة تعطيل. أيقونة: CheckCheck |
| زر | أيقونة: Check | — | أيقونة: Check |
| ورقة سفلية | تصفية الإشعارات | — |  |
| خيارات ورقة | {قائمة خيارات} | — |  |
| حالة فارغة | لا توجد إشعارات في هذا التصنيف | — |  |

### `/onboarding` — إعداد نشاطك التجاري | OYO Business OS

- الترويسة: —
- مكونات مستوردة: BigButton، BottomSheet، Logo، Panel، Screen، SheetOptions، Stepper

| العنصر | النص | الهدف | ملاحظة |
|---|---|---|---|
| زر رئيسي | حفظ ومتابعة | — |  |
| زر رئيسي | تخطي | / |  |
| زر | أيقونة: ChevronDown | — | أيقونة: ChevronDown |
| زر | أيقونة: ChevronDown | — | أيقونة: ChevronDown |
| ورقة سفلية | نوع النشاط | — |  |
| ورقة سفلية | العملة | — |  |
| خيارات ورقة | {قائمة خيارات} | — |  |
| خيارات ورقة | {قائمة خيارات} | — |  |
| شريط خطوات | {خطوات} | — |  |

### `/payment` — اختيار العميل وطريقة الدفع | OYO Business OS

- الترويسة: BlueHeader — «اختيار العميل وطريقة الدفع»
- التبويب النشط: المبيعات
- مكونات مستوردة: BigButton، BlueBody، BlueHeader، BottomSheet، EmptyState، Money، Panel، Screen، SheetOptions

| العنصر | النص | الهدف | ملاحظة |
|---|---|---|---|
| زر رئيسي | تأكيد البيع | — | أيقونة: Check |
| رابط | العودة إلى نقطة البيع | /pos |  |
| زر | أيقونة: UserRound | — | أيقونة: UserRound |
| زر | أيقونة: CircleCheck | — | أيقونة: CircleCheck |
| ورقة سفلية | اختر العميل | — |  |
| خيارات ورقة | {قائمة خيارات} | — |  |
| حالة فارغة | لا توجد أصناف في السلة | — |  |

### `/pos` — نقطة البيع السريع | OYO Business OS

- الترويسة: BlueHeader — «نقطة البيع السريع (POS)»
- التبويب النشط: المبيعات
- مكونات مستوردة: BigButton، BlueBody، BlueHeader، Chip، comingSoon، EmptyState، Money، Screen

| العنصر | النص | الهدف | ملاحظة |
|---|---|---|---|
| زر رئيسي | إتمام البيع | /cart | له حالة تعطيل. أيقونة: Check |
| شريحة | الكل | — |  |
| شريحة | {خيار ديناميكي} | — |  |
| رابط | الإجمالي | /cart |  |
| رابط | ابحث عن صنف أو امسح الباركود | /product-search |  |
| زر | مسح الباركود | comingSoon: مسح الباركود | أيقونة: ScanBarcode |
| زر | أضف ${p.name} | — | أيقونة: Plus |
| حالة فارغة | لا توجد أصناف في هذه الفئة | — |  |
| غير مبني (comingSoon) | مسح الباركود | comingSoon: مسح الباركود |  |

### `/product-search` — البحث عن الأصناف | OYO Business OS

- الترويسة: BlueHeader — «البحث عن الأصناف»
- التبويب النشط: المبيعات
- مكونات مستوردة: BlueBody، BlueHeader، BottomSheet، comingSoon، EmptyState، Money، Screen، SheetOptions

| العنصر | النص | الهدف | ملاحظة |
|---|---|---|---|
| زر | مسح البحث | — |  |
| زر | مسح الباركود | comingSoon: مسح الباركود | أيقونة: ScanBarcode |
| زر | أيقونة: ChevronDown | — | أيقونة: ChevronDown |
| زر | الترتيب: | — | أيقونة: ChevronDown |
| زر | · متوفر: | — | أيقونة: Money |
| زر | أيقونة: Star | — | أيقونة: Star |
| ورقة سفلية | الفئة | — |  |
| ورقة سفلية | الترتيب | — |  |
| خيارات ورقة | {قائمة خيارات} | — |  |
| حالة فارغة | لا يوجد صنف مطابق | — |  |
| غير مبني (comingSoon) | مسح الباركود | comingSoon: مسح الباركود |  |

### `/purchase-invoice` — فاتورة شراء | OYO Business OS

- الترويسة: —
- لا عناصر تفاعلية مستخرجة

### `/quick` — العمليات السريعة | OYO Business OS

- الترويسة: PageHeader — «العمليات السريعة»
- التبويب النشط: الرئيسية
- مكونات مستوردة: ActionTile، comingSoon، PageHeader، Screen، SectionTitle

| العنصر | النص | الهدف | ملاحظة |
|---|---|---|---|
| بلاطة إجراء | — | — |  |
| بلاطة إجراء | — | — |  |
| عنوان قسم | آخر اختصاراتك | — |  |

### `/receipt` — فاتورة بيع | OYO Business OS

- الترويسة: BlueHeader — «فاتورة بيع»
- التبويب النشط: المبيعات
- مكونات مستوردة: BigButton، BlueBody، BlueHeader، EmptyState، Money، Panel، Screen، SyncPill

| العنصر | النص | الهدف | ملاحظة |
|---|---|---|---|
| زر رئيسي | بيع جديد | /pos | أيقونة: Plus |
| زر رئيسي | طباعة | — | أيقونة: Printer |
| زر رئيسي | مشاركة | — | أيقونة: Share2 |
| رابط | ابدأ بيعًا جديدًا | /pos |  |
| حالة فارغة | لا توجد فاتورة محفوظة على هذا الجهاز بعد | — |  |

### `/sale-invoice` — فاتورة بيع | OYO Business OS

- الترويسة: —
- لا عناصر تفاعلية مستخرجة

### `/sections` — أقسام النظام | OYO Business OS

- الترويسة: BlueHeader — «أقسام النظام»
- التبويب النشط: المزيد
- مكونات مستوردة: BlueBody، BlueHeader، comingSoon، Screen

| العنصر | النص | الهدف | ملاحظة |
|---|---|---|---|
| زر | — | — |  |

### `/services` — كافة الخدمات | OYO Business OS

- الترويسة: PageHeader — «كافة الخدمات»
- التبويب النشط: المزيد
- مكونات مستوردة: BottomSheet، comingSoon، EmptyState، PageHeader، Screen، SERVICE_ICONS، ServiceTile، SheetOptions

| العنصر | النص | الهدف | ملاحظة |
|---|---|---|---|
| زر | أيقونة: Store | — | أيقونة: Store |
| زر | أيقونة: Icon | — | أيقونة: Icon |
| بلاطة خدمة | — | — |  |
| ورقة سفلية | اختر الفرع | — |  |
| خيارات ورقة | {قائمة خيارات} | — |  |
| حالة فارغة | لا توجد خدمة بهذا الاسم | — |  |

### `/splash` — منظومة أويو للأعمال | OYO Business OS

- الترويسة: —
- مكونات مستوردة: Screen
- لا عناصر تفاعلية مستخرجة

### `/support/$threadId` — OYO AI | OYO Business OS

- الترويسة: —
- لا عناصر تفاعلية مستخرجة

### `/support` — محادثات OYO AI | OYO Business OS

- الترويسة: BlueHeader — «OYO AI»
- التبويب النشط: المزيد
- مكونات مستوردة: Screen، BlueHeader

| العنصر | النص | الهدف | ملاحظة |
|---|---|---|---|
| رابط | — | /support/$threadId |  |
| زر | محادثة جديدة | — |  |

### `/transactions` — آخر العمليات التجارية | OYO Business OS

- الترويسة: PageHeader — «آخر العمليات التجارية»
- التبويب النشط: الرئيسية
- مكونات مستوردة: BigButton، BottomSheet، Chip، comingSoon، EmptyState، Money، PageHeader، Panel، Screen، SheetOptions، TXN_ICONS

| العنصر | النص | الهدف | ملاحظة |
|---|---|---|---|
| زر رئيسي | عرض النتائج | — |  |
| شريحة | {خيار ديناميكي} | — |  |
| زر | فلتر | — | أيقونة: SlidersHorizontal |
| زر | تصدير | comingSoon: التصدير | أيقونة: SquareArrowOutUpRight |
| زر | من إلى | — | أيقونة: CalendarDays |
| ورقة سفلية | الفترة | — |  |
| ورقة سفلية | اتجاه العملية | — |  |
| خيارات ورقة | {قائمة خيارات} | — |  |
| حالة فارغة | لا توجد عمليات ضمن هذا التحديد | — |  |
| غير مبني (comingSoon) | التصدير | comingSoon: التصدير |  |
