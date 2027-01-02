# Firebase Migration Plan — استبدال Cloudflare

**التاريخ:** 2026-12-20
**الحالة:** خطة البدء الفوري
**المدة المتوقعة:** 1-2 أسبوع

---

## 1. لماذا استبدال Cloudflare؟

### المشاكل الحالية:
- ❌ Cloudflare Durable Objects معقد جداً (20% من الكود لم يُفهم)
- ❌ SQLite hybrid model غير مثبت في الاستخدام الحقيقي
- ❌ لا توجد conflict resolution واضحة
- ❌ صعب الصيانة والتطور
- ❌ لا توجد اختبارات توضح النجاح

### فوائد Firebase:
- ✅ أبسط بكثير (APIs واضحة ومتطورة)
- ✅ Authentication native للـ phone numbers
- ✅ Realtime Database مع auto-sync
- ✅ Cloud Messaging للإشعارات الفورية
- ✅ Cloud Storage للنسخ الاحتياطية
- ✅ موثق جداً وملايين المشاريع تستخدمه
- ✅ Firebase Rules واضحة للـ access control

---

## 2. Firebase Architecture

### 2.1 Firebase Components المطلوبة

```
Firebase Project: oyo-business-app
├─ Authentication (phone number)
├─ Realtime Database
│  ├─ /users/{userId}
│  ├─ /transactions/{transactionId}
│  ├─ /ledgers/{userId}
│  └─ /sync-queue/{userId}
├─ Cloud Messaging (FCM)
├─ Cloud Storage (backups)
└─ Cloud Functions (optional: auto-reconciliation)
```

### 2.2 Database Schema

#### `/users/{userId}`
```json
{
  "phone": "+967772228851",
  "name": "أحمد",
  "kind": "personal|shop|supplier",
  "profile": {
    "avatar": "url",
    "storeName": "بقالة الربيع",
    "address": "صنعاء"
  },
  "createdAt": 1703081000000,
  "updatedAt": 1703081000000
}
```

#### `/transactions/{transactionId}`
```json
{
  "id": "txn_abc123",
  "sender": {
    "id": "user1",
    "phone": "+967771234567",
    "name": "أحمد"
  },
  "receiver": {
    "id": "user2",
    "phone": "+967772228851",
    "name": "محمد"
  },
  "type": "pay|receive|sale|buy|transfer",
  "amount": 10000,
  "currency": "YER",
  "status": "pending|approved|rejected|synced",
  "items": [
    {
      "name": "أرز",
      "qty": 5,
      "price": 2000,
      "discount": 0
    }
  ],
  "note": "فاتورة شراء",
  "createdAt": 1703081000000,
  "approvedAt": null,
  "syncedAt": null,
  "version": 1
}
```

#### `/ledgers/{userId}`
```json
{
  "account": {
    "user1": {
      "balance": 50000,
      "pending": 10000,
      "lastSync": 1703081000000
    }
  },
  "transactions": ["txn_abc123", "txn_def456"],
  "lastUpdated": 1703081000000
}
```

#### `/sync-queue/{userId}`
```json
{
  "pending": [
    {
      "id": "sync_1",
      "transaction": "txn_abc123",
      "status": "pending",
      "retries": 0,
      "createdAt": 1703081000000
    }
  ]
}
```

---

## 3. Firebase Rules (Security)

```
rules_version = '2';
service cloud.firebasestore {
  match /databases/{database}/documents {
    
    // User can only read/write their own data
    match /users/{userId} {
      allow read, write: if request.auth.uid == userId;
    }
    
    // Transactions: sender and receiver can read
    match /transactions/{transactionId} {
      allow read: if 
        resource.data.sender.id == request.auth.uid ||
        resource.data.receiver.id == request.auth.uid;
      allow create: if request.auth.uid == request.resource.data.sender.id;
      allow update: if 
        (request.auth.uid == resource.data.sender.id && resource.data.status == 'pending') ||
        (request.auth.uid == resource.data.receiver.id && resource.data.status == 'pending');
    }
    
    // Ledgers: owner only
    match /ledgers/{userId} {
      allow read, write: if request.auth.uid == userId;
    }
  }
}
```

---

## 4. API Endpoints (Firebase Cloud Functions)

### 4.1 `/transactions/send` (POST)
**الوصف:** إرسال سند أو فاتورة
```json
Request:
{
  "receiver_phone": "+967772228851",
  "type": "pay|sale|buy|transfer",
  "amount": 10000,
  "items": [...],
  "note": "فاتورة شراء"
}

Response:
{
  "transaction_id": "txn_abc123",
  "status": "pending",
  "created_at": 1703081000000
}
```

### 4.2 `/transactions/{id}/approve` (POST)
**الوصف:** الموافقة على عملية معلقة
```json
Response:
{
  "status": "approved",
  "ledger_updated": true,
  "synced_at": 1703081000000
}
```

### 4.3 `/transactions/{id}/sync` (POST)
**الوصف:** مزامنة العملية مع الـ SQLite المحلي
```json
Response:
{
  "synced": true,
  "ledger_hash": "abc123def456"
}
```

---

## 5. Conflict Resolution Strategy

عندما يحدث اختلاف بين الطرفين:

### القاعدة الأساسية: Last-Write-Wins (LWW)
```
إذا:
  Sender update_time > Receiver update_time
  → استخدم Sender version

بشرط:
  - الاختلاف أقل من 5 دقائق
  - الفرق أقل من 10% من المبلغ
```

### الحالات الاستثنائية:
1. **تضارب الكمية:** اطلب approval من الطرفين
2. **تضارب السعر:** استخدم متوسط النسختين
3. **حالة معلقة أكثر من 48 ساعة:** auto-reject

---

## 6. Kotlin Integration

### 6.1 Add Firebase Dependencies

**shared/build.gradle.kts**
```gradle
commonMain {
  implementation("com.google.firebase:firebase-auth-ktx:LATEST")
  implementation("com.google.firebase:firebase-database-ktx:LATEST")
  implementation("com.google.firebase:firebase-messaging-ktx:LATEST")
  implementation("com.google.firebase:firebase-storage-ktx:LATEST")
}
```

### 6.2 New File: `FirebaseConnectService.kt`
الموقع: `shared/src/commonMain/kotlin/com/oyoplast/myoyobusinessapp/firebase/`

```kotlin
interface FirebaseConnectService {
  suspend fun sendTransaction(
    receiverPhone: String,
    type: TransactionType,
    amount: Long,
    items: List<Item>,
    note: String
  ): Result<Transaction>
  
  suspend fun approveTransaction(
    transactionId: String
  ): Result<Unit>
  
  suspend fun syncTransaction(
    transaction: Transaction
  ): Result<Unit>
  
  suspend fun observeIncomingTransactions(
    userId: String
  ): Flow<Transaction>
}
```

### 6.3 Platform-specific Implementations
- **androidMain:** Use Firebase Android SDK directly
- **jsMain:** Use Firebase Web SDK

---

## 7. Files to Delete (Phase 2)

### From connect/:
- ❌ `core.mjs` (40KB — Cloudflare Durable Objects logic)
- ❌ `worker.mjs` (Cloudflare worker entry point)
- ❌ `worker-test.mjs` (Tests for Cloudflare)
- ❌ `worker-browser.py` (Cloudflare testing script)

### From root:
- ❌ `wrangler.jsonc` (Cloudflare config)
- ❌ `scripts/cloudflare-build.sh` (Build script)

### From webApp/:
- ❌ `src/webMain/resources/connect-launch.js` (Cloudflare launcher)

### package.json:
- ❌ Remove `wrangler` dependency

---

## 8. Migration Checklist

### Phase 1: Planning (TODAY)
- [ ] Create Firebase project
- [ ] Design database schema
- [ ] Write Firebase Rules
- [ ] Create this documentation

### Phase 2: Cleanup (TOMORROW)
- [ ] Delete Cloudflare files
- [ ] Remove wrangler.jsonc
- [ ] Update build.gradle.kts

### Phase 3: Implementation (WEEK 1-2)
- [ ] Add Firebase dependencies
- [ ] Implement FirebaseConnectService
- [ ] Update ConnectLauncher.kt
- [ ] Implement sync engine
- [ ] Add conflict resolution
- [ ] Implement Cloud Messaging

### Phase 4: Testing (WEEK 2)
- [ ] Unit tests for sync logic
- [ ] Integration tests with Firebase emulator
- [ ] End-to-end tests (peer-to-peer)

### Phase 5: Deployment (WEEK 3)
- [ ] Deploy to Firebase
- [ ] Test on Android + Web
- [ ] Monitor sync issues
- [ ] Go live

---

## 9. References

- Firebase Authentication: https://firebase.google.com/docs/auth
- Realtime Database: https://firebase.google.com/docs/database
- Cloud Messaging: https://firebase.google.com/docs/cloud-messaging
- Security Rules: https://firebase.google.com/docs/database/security

---

**الخطوة التالية:** إنشاء Firebase project وتكوين البيانات الأساسية
