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
| المراجع | `oyo-verifier` | لا يعدّل: يشغّل الاختبارات وCI ويرفض المخالفات |

## التثبيت
- هذا الوكيل: `oyo-orchestrator` مسجَّلة في سجل المهارات.
- Claude Code: `cp -r skills/oyo-* ~/.claude/skills/` · Codex: `~/.codex/skills/` · Cursor: `~/.cursor/skills/` · Gemini: `~/.gemini/skills/`.

## مثال أمر للمنسق
«حلّل شكوى: مبلغ فاتورة الشراء يُحسب مرتين. وزّع على عامل المشتريات وعامل المزامنة، ثم تحقق وانشر.»
