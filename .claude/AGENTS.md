# AGENTS.md — OYOBusinessOS (طبقة مهارات KMP)

هذا المشروع يستخدم [kmp-agent-skills](https://github.com/ronjunevaldoz/kmp-agent-skills)،
والمهارات مثبتة في `.claude/skills/` (غير متتبعة في Git — تُستعاد بـ `npx skills install`).

> **الأولوية:** `AGENTS.md` في جذر المستودع هو المرجع الحاكم (المستودع، الفرع `main`، كود نحيف،
> فريق OYO في `skills/`). هذا الملف طبقة توجيه للمهارات فقط، ولا يعدّل تلك القواعد. عند أي
> تعارض يفوز جذر `AGENTS.md`.

## نظرة عامة

تطبيق محاسبة ومتجر للأفراد والمحلات في اليمن — واجهة عربية RTL، يعمل على Android وعلى الويب
(js + wasmJs) بمشروع Compose Multiplatform واحد (Kotlin 2.5.0 / CMP 1.13.0 / AGP 9.3.1).
معرّف التطبيق: `com.oyoplast.myoyobusinessapp`.

## شخصية الوكيل في هذا المشروع

«أمين الصندوق»: الوضوح والثقة أولاً. لا تغيير صامتاً في الأرصدة أو الضريبة أو المخزون، لا حساب
مبالغ داخل الواجهة، وكل مبلغ يُعرض بصيغة `moneyText`/`quantityText` وبخط عربي مقروء.

## توجيه المهارات

| الموضوع | المهارة |
|---|---|
| تدقيق معماري شامل | `kmp-audit` (`/kmp-run-audit`) |
| جودة الكود وKtlint/Detekt | `kmp-code-quality` |
| اختبارات الوحدة وFakes | `kmp-unit-testing` |
| مكوّنات Compose وواجهة | `compose-ui` → `kmp-compose-design-system` |
| رفع الحالة/State hoisting | `kmp-compose-state-hoisting` · `kmp-compose-state-container` |
| تخطيط متكيّف | `kmp-compose-adaptive-layout` |
| وصولية a11y | `kmp-compose-accessibility` |
| حركة وانتقالات | `kmp-compose-animation` |
| معاينة قبل الكود | `kmp-compose-preview-driven-development` |
| `expect`/`actual` وحدود المنصات | `kmp-expect-actual` · `compose-platform` |
| موارد مشتركة ونصوص | `kmp-shared-resources` |
| تقليل استهلاك الرموز | `kmp-token-saver` |
| Android CLI / محاكي / نشر | `kmp-android-cli` |
| صيانة الوثائق | `kmp-project-docs-maintainer` |
| تحسين تدفّق المهام | `compose-feature` (كمرجع تنظيمي فقط — انظر أدناه) |

### ما لا ينطبق على OYO

OYO **ليس** مشروع Koin ولا Room ولا Ktor ولا Navigation 3 ولا SQLDelight ولا طبقات
`:feature:*` الست. المهارات `kmp-dependency-injection`, `kmp-sqldelight-setup`, `kmp-network-layer`,
`kmp-datastore`, `kmp-roborazzi`, `kmp-clean-architecture` (كتغليف إلزامي للوحدات) تُقرأ
للاستئناس فقط. لا تُنشئ وحدات Gradle جديدة ولا تُدخل تبعية أو DI جديداً بناءً على اقتراح مهارة؛
اقترح أولاً وانتظر قرار المستخدم.

## خريطة الوحدات

| الوحدة | الدور |
|---|---|
| `:shared` | كل المنطق والواجهة (KMP library): `commonMain`, `androidMain`, `jsMain`, `wasmJsMain` |
| `:androidApp` | نقطة دخول Android (`com.android.application`, معرّف `com.oyoplast.myoyobusinessapp`) |
| `:webApp` | نقطة دخول الويب (JS + WasmJS) تتشارك `:shared` |

## أوامر مثبتة

في `.claude/commands/`:
- `/kmp-run-audit` — تدقيق معماري مع خطوات إصلاح لكل ملاحظة (يشغّل `scripts/audit_project.py`)
- `/kmp-setup-agents` — إعادة توليد هذا الملف

وبقية أوامر المجموعة (consumer commands) تُجلب من
`https://github.com/ronjunevaldoz/kmp-agent-skills/tree/main/commands` عند الحاجة.

## ملفات المشروع الخاصة

فريق OYO في `skills/` (`oyo-orchestrator` → العمال → `oyo-verifier`) هو المرجع لتصنيف الطلبات
وتوزيعها، وتفاصيله في `skills/README.md`.
