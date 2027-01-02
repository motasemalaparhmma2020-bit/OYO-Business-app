---
name: oyo-sync
description: عامل المزامنة والخادم — مسار المستندات (docs → journal → book-feed) في Cloudflare Worker، إشعارات FCM، قوالب PDF والمشاركة. يعمل تحت إشراف oyo-orchestrator.
---

# عامل المزامنة والخادم

## يملك
`connect/core.mjs` · `connect/worker.mjs` · `connect/fcm.mjs` · `InvoiceDocs.kt` · `DocOutbox.kt` · `ConnectPosting.kt` · `ConnectBookFeed.kt` · `SecureTools.kt` · `DocShareTemplate.kt`

## قواعد إلزامية
- المستند يمر بمسار واحد: إرسال ← قرار المستلم ← قيد في الدفترين ← كشف الحساب. لا قيد محلي عند المرسل قبل الموافقة.
- إشعار FCM: نوع الحدث فقط (`kind`) — لا مبالغ ولا أرقام ولا أرقام هواتف.
- السطور على السلك أعداد صحيحة بالريال ومجموعها = المبلغ (`buildInvoiceDoc` يرفض غير القابل للتمثيل).
- كل تغيير في الخادم يُثبت باختبار node جديد في `connect/*-test.mjs` ويُدرج في الـworkflowين.
