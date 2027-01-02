# فريق أويو — مهارات مقسّمة بالأدوار (SKILL.md)

فكرة «الرئيس والعمال»: مهارة **المنسق** (`oyo-orchestrator`) تقرأ الطلب، تحدّد المجال، ثم تفوّض لعامل واحد أو أكثر من العمال المتخصصين، ثم تتحقق وتدمج وتنشر. كل مهارة مجلد فيه `SKILL.md` بصيغة Anthropic المفتوحة (تعمل في Claude Code وCursor وCodex وGemini CLI وهذا الوكيل).

| الدور | المهارة | يملك الملفات |
|---|---|---|
| المنسق (الرئيس) | `oyo-orchestrator` | يقرأ فقط، يوزّع، يدمج، ينشر، يتحقق |
| عامل المشتريات | `oyo-purchases` | `OyoInvoiceHost.kt` (sale=false) · `PurchaseInvoiceScreen.kt` · `PurchasePickers.kt` (جزء الشراء) |
| عامل المبيعات | `oyo-sales` | `OyoInvoiceHost.kt` (sale=true) · `InvoiceLedgerScreen.kt` · `MobilePosScreen.kt` |
| عامل المرتجعات | `oyo-returns` | `returnInvoice*` في `BusinessRepository.kt` + زر «مرتجع» في الفاتورة/السجل |
| عامل الأصناف والمخزون | `oyo-items` | `Product` · `addProduct` · `QuantitySheet`/`ItemPickerSheet` · أرصدة المخازن |
| عامل المزامنة والخادم | `oyo-sync` | `connect/*.mjs` · `InvoiceDocs.kt` · `DocOutbox.kt` · `ConnectPosting.kt` · `ConnectBookFeed.kt` · FCM |
| عامل واجهة المتجر | `oyo-storefront` | `connect/store.html` · `connect/store.js` · `storeCatalogEnvelope` · `ProductStorefront` · `publicStore` (catalog/directory) |
| عامل طلبات المتجر | `oyo-orders` | `StoreOrder` · `submitStoreOrder`/`approveStoreOrder`/`rejectStoreOrder`/`deliverStoreOrder` · `receiveStoreOrder` · `store-feed`/`store-status` |
| التصميم إلى كود | `oyo-design-code` | لا يملك ملفات: يحوّل تصميمًا/صورة إلى واجهة بـ`OyoTokens` و`OyoComponents` ثم يتحقق بصريًا |
| المراجع | `oyo-verifier` | لا يعدّل: يشغّل الاختبارات وCI ويرفض المخالفات |

## مرجع التجارة الإلكترونية (مستورد)
`skills/vendor/` يحوي 22 مهارة مفتوحة المصدر (MIT) للمتاجر: الكتالوج، الدفع، الطلبات، الإرجاع، RTL، الأداء، الترتيب، التسويات. للقراءة عند الحاجة فقط، وليست بديلًا عن العمال أعلاه — التفاصيل والالتزامات في [vendor/README.md](vendor/README.md).

## التثبيت
- هذا الوكيل: `oyo-orchestrator` · `oyo-lean-code` · `oyo-storefront` · `oyo-orders` · `oyo-design-code` مسجَّلة في سجل المهارات.
- Claude Code: `cp -r skills/oyo-* ~/.claude/skills/` · Codex: `~/.codex/skills/` · Cursor: `~/.cursor/skills/` · Gemini: `~/.gemini/skills/`.

## مثال أمر للمنسق
«حلّل شكوى: مبلغ فاتورة الشراء يُحسب مرتين. وزّع على عامل المشتريات وعامل المزامنة، ثم تحقق وانشر.»
