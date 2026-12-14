# معاينة أويو على Cloudflare

الخدمة `oyo-business-app` مرتبطة بفرع `main` من مستودع أويو. تستخدم واجهات Kotlin المشتركة مع أندرويد. لا ترفع ملفات البناء إلى GitHub.

| الإعداد | القيمة |
| --- | --- |
| Root | `/` |
| Build command | `bash scripts/cloudflare-build.sh` |
| Deploy command | `npx wrangler deploy` |
| Gradle | `:webApp:wasmJsBrowserDistribution` |
| رابط المعاينة | [فتح أويو](https://oyo-business-app.motasemalaparh-m-m-a2020.workers.dev/) |
| التحقق من النسخة | [معرّف التحديث المنشور](https://oyo-business-app.motasemalaparh-m-m-a2020.workers.dev/version.txt) |

عند تعديل التطبيق من ChatGPT أو Android Studio، تحقّق من نجاح البناء في Cloudflare ومن تطابق معرّف النسخة المنشورة مع التحديث المطلوب على GitHub. اختبر ظهور اختيار الحساب وفتح كل مسار. الدفع إلى المستودع وحده لا يثبت اكتمال النشر.

يبني السكربت على لينكس بمعمارية x64 ويجهّز JDK 21 عند الحاجة ويتحقق من بصمة التنزيل. يستخدم نسخة مؤقتة من المصادر كي تظل إعدادات أندرويد المحلية كما هي. يقرأ Wrangler مخرجات الويب فقط. لا يتضمن النشر مفاتيح وصول أو ملفات بيانات. يجري حفظ حركات الويب محليًا في المتصفح ولا تنتقل تلقائيًا إلى تطبيق الهاتف. استخدم بيانات تجريبية في المعاينة.
