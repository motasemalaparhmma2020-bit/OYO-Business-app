---
name: oyo-returns
description: عامل المرتجعات — المرتجعات: returnInvoice/returnInvoicePart، زر «مرتجع» في الفاتورة (يغيّر العنوان فقط)، لا مرتجع جديد مستقل بعد. يعمل تحت إشراف oyo-orchestrator.
---

# عامل المرتجعات

## يملك
BusinessRepository.kt (returnInvoice*) · PurchaseInvoiceScreen.kt (isReturn) · InvoiceLedgerScreen.kt

## قواعد إلزامية
- اقرأ الملفات المملوكة ومن يستدعيها فقط قبل التعديل، وأبقِ التوقيعات العامة كما هي ما لم يُطلب.
- الحساب من `BusinessRepository.previewSaleTotals/previewPurchaseTotals` والقيد من `processSale/processPurchase/processCurrencyInvoice` — لا تحسب المبالغ في الواجهة.
- أعد استخدام المكوّنات: `OyoCss` · `Glyph` · `Panel` · `Field` · `PickMenu` · `moneyText`/`quantityText` (InvoiceUi.kt).
- لا تكرار: أي شيء يتكرر مرتين يُستخرج بمَعلمة في نفس الملف المشترك.
- اختبار واحد صغير لكل منطق جديد، ثم `oyo-verifier`.
