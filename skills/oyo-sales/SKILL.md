---
name: oyo-sales
description: عامل المبيعات — فواتير البيع: البيع النقدي/الآجل، العميل (مطلوب في الآجل)، الخصم، سجل المبيعات، نقطة البيع. يعمل تحت إشراف oyo-orchestrator.
---

# عامل المبيعات

## يملك
InvoiceLedgerScreen.kt · OyoInvoiceHost.kt (sale=true) · MobilePosScreen.kt

## قواعد إلزامية
- اقرأ الملفات المملوكة ومن يستدعيها فقط قبل التعديل، وأبقِ التوقيعات العامة كما هي ما لم يُطلب.
- الحساب من `BusinessRepository.previewSaleTotals/previewPurchaseTotals` والقيد من `processSale/processPurchase/processCurrencyInvoice` — لا تحسب المبالغ في الواجهة.
- أعد استخدام المكوّنات: `OyoCss` · `Glyph` · `Panel` · `Field` · `PickMenu` · `moneyText`/`quantityText` (InvoiceUi.kt).
- لا تكرار: أي شيء يتكرر مرتين يُستخرج بمَعلمة في نفس الملف المشترك.
- اختبار واحد صغير لكل منطق جديد، ثم `oyo-verifier`.
