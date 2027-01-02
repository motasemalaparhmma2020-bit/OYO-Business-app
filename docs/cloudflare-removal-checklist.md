# Cloudflare Removal Checklist

**التاريخ:** 2026-12-20
**المرحلة:** 2 — الحذف النظيف

---

## ملفات يجب حذفها

### 1. من `connect/` directory

```bash
# معقد جداً - 40KB من الكود
rm connect/core.mjs

# Entry point للـ Cloudflare worker
rm connect/worker.mjs

# Worker testing
rm connect/worker-test.mjs
rm connect/worker-browser.py
```

### 2. من root directory

```bash
# Cloudflare configuration
rm wrangler.jsonc

# Build script
rm scripts/cloudflare-build.sh
```

### 3. من `webApp/` directory

```bash
# Cloudflare launcher
rm webApp/src/webMain/resources/connect-launch.js
```

---

## Dependencies يجب حذفها

### package.json
```json
// Remove:
"dependencies": {
  "wrangler": "^x.x.x"  ← DELETE
}
```

### build.gradle.kts
```gradle
// Remove:
dependencies {
  // wrangler dependencies
}
```

---

## Code Changes Required

### 1. `ConnectLauncher.android.kt`
**الحالي:**
```kotlin
// الـ URL تشير إلى Cloudflare worker
val url = info.metaData?.getString("oyo.connect.origin") 
// مثال: "https://oyo-business-app.workers.dev"
val c = URL("$base/connect/$target").openConnection() as HttpsURLConnection
```

**الجديد:**
```kotlin
// سيتم تعديله للعمل مع Firebase مباشرة
// بدلاً من استدعاء Cloudflare worker
val firebaseService = FirebaseConnectServiceImpl()
firebaseService.sendTransaction(...)
```

### 2. `ConnectLauncher.js.kt`
```kotlin
// الحالي: يفتح Cloudflare تطبيق
@Composable internal actual fun connectLauncher(): (() -> Unit)? = { launchConnect() }

// الجديد:
@Composable internal actual fun connectLauncher(): (() -> Unit)? = { launchFirebaseConnect() }
```

---

## Git Commands

```bash
# خطوة 1: حذف الملفات
git rm connect/core.mjs
git rm connect/worker.mjs
git rm connect/worker-test.mjs
git rm connect/worker-browser.py
git rm wrangler.jsonc
git rm scripts/cloudflare-build.sh
git rm webApp/src/webMain/resources/connect-launch.js

# خطوة 2: Commit
git commit -m "🔥 Remove Cloudflare workers - migrating to Firebase"

# خطوة 3: Push
git push origin main
```

---

## ملفات يجب الاحتفاظ بها (من connect/)

```
connect/
├─ .gitignore              ← KEEP
├─ README.md               ← KEEP (update to Firebase docs)
├─ index.html              ← KEEP (update for Firebase)
├─ connect.js              ← UPDATE (Firebase integration)
├─ store.html              ← KEEP
├─ store.js                ← KEEP
├─ statement.mjs           ← KEEP
├─ firebase-init.js        ← NEW (Firebase setup)
└─ firebase-sync.js        ← NEW (Sync engine for web)
```

---

## Checklist

### Before Deletion
- [ ] Backup current `connect/` directory
- [ ] Export any important test data from `test.mjs`
- [ ] Save OYO Connect documentation

### Deletion
- [ ] Delete core.mjs
- [ ] Delete worker.mjs
- [ ] Delete worker-test.mjs
- [ ] Delete wrangler.jsonc
- [ ] Remove from build.gradle.kts

### Verification
- [ ] Confirm git status shows only deleted files
- [ ] No Cloudflare references in remaining code
- [ ] All Firebase imports are in place

### Push
- [ ] Create commit
- [ ] Push to main
- [ ] Verify on GitHub

---

## What Stays in `connect/`

الملف `connect/index.html` و `connect.js` سيبقى لكن سيتم تحديثهما:

### index.html (جديد)
```html
<!-- Firebase initialization -->
<script src="/__/firebase/init.js"></script>

<!-- Firebase app setup -->
<script src="firebase-init.js"></script>

<!-- OYO Connect UI -->
<script src="connect.js"></script>
```

### firebase-init.js (جديد)
```javascript
// Initialize Firebase with config from environment
import { initializeApp } from 'firebase/app';
import { getAuth } from 'firebase/auth';
import { getDatabase } from 'firebase/database';

const firebaseConfig = {
  apiKey: process.env.FIREBASE_API_KEY,
  authDomain: process.env.FIREBASE_AUTH_DOMAIN,
  databaseURL: process.env.FIREBASE_DATABASE_URL,
  // ... etc
};

export const app = initializeApp(firebaseConfig);
export const auth = getAuth(app);
export const db = getDatabase(app);
```

---

## Expected Result

**قبل الحذف:**
```
connect/: 217 KB
  - معقد جداً
  - Cloudflare-specific logic
  - 60% من الكود لم يُفهم
```

**بعد الحذف:**
```
connect/: ~50 KB
  - بسيط وواضح
  - Firebase-based logic
  - 100% من الكود مفهوم
```

---

**الخطوة التالية:** تطبيق Firebase في الـ Code
