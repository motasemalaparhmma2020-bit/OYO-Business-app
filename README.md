# OYO-Business-app

**أويو للأفراد والمحلات التجارية** · مشروع واحد لأندرويد والويب.

| المرجع | المعتمد |
| --- | --- |
| المستودع | [motasemalaparhmma2020-bit/OYO-Business-app](https://github.com/motasemalaparhmma2020-bit/OYO-Business-app) |
| فرع العمل والتسليم | [main](https://github.com/motasemalaparhmma2020-bit/OYO-Business-app/tree/main) |
| تعليمات ChatGPT وCodex وGemini والفريق | [AGENTS.md](./AGENTS.md) |

### الانتقال من نسخة أندرويد السابقة

أصبح كود أندرويد والويب وسجل التطوير في `main`. الفروع القديمة مراجع تاريخية فقط. احتفظ بمجلد المشروع نفسه. لقراءة تعليمات الانتقال قبل تبديل الفرع، نفّذ الأمرين التاليين من جذر المشروع بعد التأكد من عنوان `origin`.

```sh
git fetch origin main
git show origin/main:AGENTS.md
```

اتبع خطوات الانتقال في الملف. إذا كنت على فرع قديم فإن تحديثه وحده لا يغيّر اسم فرعك المحلي. حافظ على أي عمل لم يُرفع.

### حارس الدفع المحلي الاختياري

يوجد [فحص قبل الدفع](./.githooks/pre-push) يمنع دفع شيفرة فرع إلى مستودع آخر أو فرع غير `main` عند تفعيله. يعمل مع Git المحلي فقط. لا يغيّر إعدادات GitHub ولا يمنع التعديل عبر المتصفح أو الموصلات.

بعد الانتقال إلى `main`، افحص `git config --show-origin --get core.hooksPath` ومجلد خطافات Git الحالي. إذا لم توجد خطافات مخصصة، يمكن تفعيل الفحص لهذه النسخة مرة واحدة بالأمر `git config --local core.hooksPath .githooks`. إذا وجدت خطافات مخصصة فحافظ عليها وادمج الفحص معها عند الحاجة.

### الهوية البصرية الموحدة

واجهات التطبيق (الأعمال والأفراد وOYO Connect والمتجر ومساعد أويو) تعتمد نظام تصميم مركزيًا مستخرجًا من مرجع Lovable المعتمد. الرموز في `shared/src/commonMain/kotlin/com/oyoplast/myoyobusinessapp/ui/theme/OyoTokens.kt` والمكونات المشتركة في `ui/screens/OyoComponents.kt`. جدول المطابقة والفجوات الموثقة في [docs/oyo-design-system.md](./docs/oyo-design-system.md).

### تشغيل المشروع

على Windows استخدم `gradlew.bat` من جذر المشروع. على Linux وmacOS استخدم `sh gradlew` مع المهام أدناه.

This is a Kotlin Multiplatform project targeting Android, Web.

* [/shared](./shared/src) is for code that will be shared across your Compose Multiplatform applications.
  It contains several subfolders:
  - [commonMain](./shared/src/commonMain/kotlin) is for code that’s common for all targets.
  - Other folders are for Kotlin code that will be compiled for only the platform indicated in the folder name.
    For example, if you want to use Apple’s CoreCrypto for the iOS part of your Kotlin app,
    the [iosMain](./shared/src/iosMain/kotlin) folder would be the right place for such calls.
    Similarly, if you want to edit the Desktop (JVM) specific part, the [jvmMain](./shared/src/jvmMain/kotlin)
    folder is the appropriate location.

### Running the apps

Use the run configurations provided by the run widget in your IDE's toolbar. You can also use these commands and options:

- Android app: `sh gradlew :androidApp:assembleDebug`
- Web app:
  - Wasm target (faster, modern browsers): `sh gradlew :webApp:wasmJsBrowserDevelopmentRun`
  - JS target (slower, supports older browsers): `sh gradlew :webApp:jsBrowserDevelopmentRun`

### Running tests

Use the run button in your IDE's editor gutter, or run tests using Gradle tasks:

- Android tests: `sh gradlew :shared:testAndroidHostTest`
- Web tests:
  - Wasm target: `sh gradlew :shared:wasmJsTest`
  - JS target: `sh gradlew :shared:jsTest`

---

Learn more about [Kotlin Multiplatform](https://www.jetbrains.com/help/kotlin-multiplatform-dev/get-started.html),
[Compose Multiplatform](https://kotlinlang.org/compose-multiplatform/),
[Kotlin/Wasm](https://kotl.in/wasm/)…

We would appreciate your feedback on Compose/Web and Kotlin/Wasm in the public Slack channel [#compose-web](https://slack-chats.kotlinlang.org/c/compose-web).
If you face any issues, please report them on [YouTrack](https://youtrack.jetbrains.com/newIssue?project=CMP).
