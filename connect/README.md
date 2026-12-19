# OYO Connect | Firebase-Based Service

**🎉 تم الانتقال من Cloudflare إلى Firebase** ✅

تعمل خدمة Connect مع مشروع Kotlin من شاشة اختيار الحساب. يفتحها أندرويد داخل ConnectActivity. يسمح الجهاز غير المرتبط باستخدام محلي مستقل.

---

## 🚀 نشر Firebase (الجديد)

### 1️⃣ التجهيز الأولي

```bash
# Install Firebase CLI
npm install -g firebase-tools

# Login to Google
firebase login

# Create Firebase project
firebase projects:create oyo-business-app
```

### 2️⃣ إعداد Firebase Console

1. اذهب إلى https://console.firebase.google.com
2. انقر "Create Project" واسم المشروع "oyo-business-app"
3. فعّل هذه الخدمات:
   - ✅ Authentication (Phone Number)
   - ✅ Realtime Database
   - ✅ Cloud Messaging (FCM)
   - ✅ Cloud Storage

### 3️⃣ الإعدادات والتكوين

```bash
# Initialize Firebase in project
firebase init

# Copy Firebase config
# → Go to Project Settings
# → Copy Web SDK config
# → Paste into FirebaseConfig.kt
```

### 4️⃣ اختبر على Firebase Emulator

```bash
# Start emulator
firebase emulators:start

# Run tests
npm test
```

### 5️⃣ النشر

```bash
# Deploy to production
firebase deploy --only database,functions,storage
```

---

## 📂 الملفات المتعلقة

| الملف | الوصف |
|------|-------|
| `../docs/firebase-migration-plan.md` | الهندسة الكاملة والـ Schema |
| `../docs/FIREBASE_GETTING_STARTED.md` | خطوات التطبيق خطوة بخطوة |
| `../shared/src/.../firebase/` | الكود الأساسي (Kotlin) |
| `../START_HERE.md` | ملخص سريع |

---

## 🏗️ البنية الأساسية

### Database Structure

```
Firebase Realtime DB
├─ /users/{userId}
│  └─ profile, phone, kind, createdAt
├─ /transactions/{transactionId}
│  └─ sender, receiver, amount, status, items
├─ /ledgers/{userId}
│  └─ accounts, balance, pending
└─ /sync-queue/{userId}
   └─ pending transactions to sync
```

### Security Rules

```
✅ User can only read/write their own data
✅ Transactions visible to both parties
✅ Ledger protected from unauthorized access
✅ Sync queue isolated per user
```

---

## 🔄 مسار البيانات (Data Flow)

```
1. User A creates transaction (local SQLite)
   ↓
2. Upload to Firebase when online
   ↓
3. Send FCM notification to User B
   ↓
4. User B approves/rejects
   ↓
5. Automatic ledger reconciliation
   ↓
6. Sync to User B's local SQLite
   ✅ COMPLETED
```

---

## 🧪 الاختبار

### اختبار محلي

```bash
firebase emulators:start
npm test
```

### اختبار على أجهزة حقيقية

```bash
# Android
./gradlew :androidApp:installDebug

# Web
./gradlew :webApp:wasmJsBrowserDevelopmentRun
```

---

## 📚 موارد إضافية

- [Firebase Docs](https://firebase.google.com/docs)
- [Kotlin Firebase SDK](https://github.com/gitclone-com/firebase-kotlin-sdk)
- [Firebase Security Rules](https://firebase.google.com/docs/database/security)
- [Firebase Authentication](https://firebase.google.com/docs/auth)

---

## ⚠️ ملاحظات مهمة

✅ **افعل:**
- اقرأ firebase-migration-plan.md قبل البدء
- اختبر على Firebase Emulator أولاً
- فعّل Security Rules قبل الإنتاج
- راقب Firebase logs

❌ **لا تفعل:**
- لا تنشر بدون Security Rules
- لا تضع credentials في Git
- لا تهمل اختبار Offline scenarios

---

**تم تحديث هذا الملف:** 2026-12-20
**الحالة:** ✅ Firebase Migration Phase 2 — CLEANUP COMPLETE
