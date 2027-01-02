---
name: oyo-orders
description: عامل طلبات المتجر — دورة حياة StoreOrder (استيراد للمراجعة، قبول يُنشئ فاتورة بيع، رفض، إلغاء، تسليم)، وأساس الدفع عند الاستلام وطرق الدفع والتوصيل. يعمل تحت إشراف oyo-orchestrator.
---

# عامل طلبات المتجر

## يملك
`StoreOrder`/`StoreOrderLine` في `BusinessModels.kt` · `submitStoreOrder` · `receiveStoreOrder` · `applyRemoteStoreStatus` · `approveStoreOrder` · `rejectStoreOrder` · `deliverStoreOrder` · `validStoreOrderEvolution` · `validateStoreOrders` في `BusinessRepository.kt` · `StoreOrdersScreen` في `MobileInventoryScreen.kt` · `store-feed`/`store-status` في `connect/core.mjs` · `StoreOrder` في `BusinessNotices.kt`

## قواعد إلزامية
- الطلب لا يمسّ الدفاتر ولا المخزون قبل قبول صريح من المالك داخل `transact(BusinessAction.SALE)`؛ القيد من `processSaleInternal` بمعرّف ثابت `STORE-<id>` حتى لا يتكرر عند إعادة المحاولة.
- الوارد من الشبكة يُستورد لقائمة المراجعة فقط (`receiveStoreOrder`)؛ نفس المعرّف بنفس المحتوى يُقبل مرة واحدة، وبمحتوى مختلف يُرفض.
- الانتقالات المسموحة: PENDING→COMPLETED/REJECTED/CANCELLED ثم COMPLETED→DELIVERED؛ إلغاء العميل في PENDING فقط.
- `approveStoreOrder` حاليًا يسجّل بيعًا آجلًا (`paid = 0`) ويترك التحصيل لسند قبض؛ أي إضافة لطريقة دفع أو توصيل = حقل جديد في الطلب + رفع رقم المخطط + اختبار ترقية لقطة قديمة.
- المبالغ من حقول الطلب المحفوظة وقت الطلب (`unitPrice`/`total`)، لا من سعر الصنف الحالي.
- اختبار لكل انتقال أو رفض جديد في `connect/test.mjs` أو `shared/commonTest`، ثم `oyo-verifier`.
