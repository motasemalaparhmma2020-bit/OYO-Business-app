# Firebase Integration — OYO Connect

**الموقع:** `shared/src/commonMain/kotlin/com/oyoplast/myoyobusinessapp/firebase/`

---

## 📂 هيكل الملفات

```
firebase/
├─ FirebaseConfig.kt                 # Configuration and constants
├─ FirebaseModels.kt                 # Data models and enums
├─ FirebaseConnectService.kt          # Service interfaces
├─ FirebaseConnectServiceImpl.kt       # Base implementation
├─ README.md                          # This file
└─ [Platform-specific implementations]
   ├─ androidMain/FirebaseConnectServiceAndroid.kt
   └─ jsMain/FirebaseConnectServiceWeb.kt
```

---

## 🎯 الغرض من كل ملف

### FirebaseConfig.kt
تكوين Firebase و Feature flags

```kotlin
// Firebase project credentials
const val PROJECT_ID = "oyo-business-app"
const val AUTH_DOMAIN = "oyo-business-app.firebaseapp.com"
const val DATABASE_URL = "https://oyo-business-app.firebaseio.com"

// Feature flags
const val ENABLE_SYNC = true
const val CONFLICT_RESOLUTION_TIMEOUT_HOURS = 48
```

### FirebaseModels.kt
النماذج الأساسية للبيانات

```kotlin
// User, Transaction, Ledger, etc.
@Serializable data class FirebaseUser(...)
@Serializable data class FirebaseTransaction(...)
@Serializable data class FirebaseLedger(...)
```

### FirebaseConnectService.kt
Interfaces للخدمات

```kotlin
interface FirebaseConnectService {
    suspend fun authenticateWithPhone(...): Result<FirebaseUser>
    suspend fun sendTransaction(...): Result<FirebaseTransaction>
    suspend fun approveTransaction(...): Result<FirebaseTransaction>
    // ... 20+ methods
}
```

### FirebaseConnectServiceImpl.kt
Base implementation (تطبيق افتراضي)

```kotlin
class FirebaseConnectServiceImpl : FirebaseConnectService {
    // جميع الـ methods ترمي NotImplementedError
    // يتم تطبيقها في أكلاس مشتقة platform-specific
}
```

---

## 🔄 مسار البيانات (Data Flow)

### عملية إرسال سند

```
User A (Android/Web)
       ↓
       sendTransaction()
       ↓
Firebase Realtime DB
       ↓
       Cloud Messaging (notification)
       ↓
User B (Android/Web)
       ↓
       observeIncomingTransactions()
       ↓
       approveTransaction()
       ↓
Automatic Ledger Update
       ↓
       syncTransaction() (to local SQLite)
       ↓
Completed ✅
```

---

## 🔐 Peer-to-Peer Sync Logic

### المراحل:

1. **Create Transaction (Local)**
   - المستخدم ينشئ عملية محلياً
   - تُخزّن في SQLite مع status=PENDING
   - ✅ يعمل بدون إنترنت

2. **Send to Firebase**
   - عند الاتصال بالإنترنت
   - تُرفع إلى Firebase
   - تُرسل إشعارات

3. **Approval**
   - الطرف الآخر يستقبل الإشعار
   - يراجع العملية
   - يوافق أو يرفض

4. **Reconciliation**
   - تُحدّث أرصدة الطرفين
   - يحدث Ledger reconciliation
   - تُحدّث SQLite المحلية

5. **Conflict Resolution**
   - إذا كان هناك تضارب (Last-Write-Wins)
   - تطبيق القاعدة المناسبة
   - إشعارات للطرفين

---

## 🧪 Testing

### Unit Tests
```
shared/src/commonTest/kotlin/com/oyoplast/myoyobusinessapp/firebase/
├─ FirebaseConnectServiceTest.kt
├─ FirebaseSyncEngineTest.kt
└─ ConflictResolutionTest.kt
```

### Integration Tests
```
اختبر مع Firebase Emulator:
  firebase emulators:start
```

### Manual Testing
```
1. Create Android app
2. Create Firebase project
3. Connect app to Firebase
4. Test phone authentication
5. Test transaction flow
6. Simulate network issues
```

---

## 🚀 الخطوات التالية

1. **إنشاء Firebase Project** (غداً)
2. **تطبيق Android** (أسبوع 1)
3. **تطبيق Web** (أسبوع 1)
4. **Sync Engine** (أسبوع 2)
5. **Conflict Resolution** (أسبوع 2)
6. **Testing & Deployment** (أسبوع 3)

---

## 📚 موارد مفيدة

- [firebase-migration-plan.md](./firebase-migration-plan.md)
- [FIREBASE_GETTING_STARTED.md](./FIREBASE_GETTING_STARTED.md)
- [Firebase Documentation](https://firebase.google.com/docs)

---

**آخر تحديث:** 2026-12-20
