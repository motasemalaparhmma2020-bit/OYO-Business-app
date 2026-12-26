---
name: oyo-purchases
description: عامل المشتريات — فواتير الشراء: الشراء النقدي/الآجل، المورد، المخزن، الخصم (غير مدعوم في الشراء)، فاتورة الشراء المحفوظة قراءة فقط. يعمل تحت إشراف oyo-orchestrator.
---

# عامل المشتريات

## يملك
PurchaseInvoiceScreen.kt · PurchasePickers.kt · OyoInvoiceHost.kt (sale=false) · MainAppScreen.kt (تبويبات المشتريات)

## قواعد إلزامية
- اقرأ الملفات المملوكة ومن يستدعيها فقط قبل التعديل، وأبقِ التوقيعات العامة كما هي ما لم يُطلب.
- الحساب من `BusinessRepository.previewSaleTotals/previewPurchaseTotals` والقيد من `processSale/processPurchase/processCurrencyInvoice` — لا تحسب المبالغ في الواجهة.
- أعد استخدام المكوّنات: `OyoCss` · `Glyph` · `Panel` · `Field` · `PickMenu` · `moneyText`/`quantityText` (InvoiceUi.kt).
- لا تكرار: أي شيء يتكرر مرتين يُستخرج بمَعلمة في نفس الملف المشترك.
- اختبار واحد صغير لكل منطق جديد، ثم `oyo-verifier`.
