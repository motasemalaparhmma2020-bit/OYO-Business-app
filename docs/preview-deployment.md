# معاينة الويب والنشر التلقائي

الموقع الحيّ: https://oyo-business-os.web.app
مشروع Firebase: `oyo-business-os`
مجلد النشر: `webApp/build/dist/wasmJs/productionExecutable`

## ما يحدث عند كل دفعة

| الحدث | النتيجة |
|---|---|
| Push إلى `main` | بناء `:webApp:wasmJsBrowserDistribution` ثم نشر مباشر على `oyo-business-os.web.app` |
| Pull request | نفس البناء + قناة معاينة مؤقتة على `https://oyo-business-os--pr-<الرقم>-<hash>.web.app` تنتهي بعد 7 أيام |
| يدوي | Actions ← «OYO Web - build, preview and deploy» ← Run workflow |

السير: `.github/workflows/oyo-web-preview.yml`. حتى بدون مفتاح النشر، يبقى البناء أخضر وملف التوزيع متاحاً في Artifacts باسم `oyo-web-dist`.

## خطوة واحدة لتفعيل النشر التلقائي (مرة واحدة)

1. Firebase Console ← إعدادات المشروع ← حسابات الخدمة ← «إنشاء مفتاح خاص جديد» ← ينزل ملف JSON.
2. GitHub ← المستودع ← Settings ← Secrets and variables ← Actions ← New repository secret
   - الاسم: `FIREBASE_SERVICE_ACCOUNT`
   - القيمة: محتوى ملف JSON كاملاً.
3. أعد تشغيل السير (Re-run) — بعدها كل دفعة إلى `main` تنشر تلقائياً.

بدون هذه الخطوة: البناء ينجح ويُرفع كـArtifact، وخطوة النشر تُتخطّى بهدوء.

## النشر من الجهاز (بديل)

`firebase login` مسجّل على هذا الجهاز، فيمكن النشر يدوياً:

    cd /d F:\OYO-Business-app
    gradlew.bat :webApp:wasmJsBrowserDistribution
    firebase deploy --only hosting

## ملاحظات

- السير القديم `firebase-ci-cd.yml` حُذف: كان يشير إلى `web/dist` وJDK 11 ومشروع `oyo-business-app`، وكان يفشل بعد 20 ثانية على كل دفعة.
- سير `oyo-android-check.yml` يبقى كما هو لفحص أندرويد.
