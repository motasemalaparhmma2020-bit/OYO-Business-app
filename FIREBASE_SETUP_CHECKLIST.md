# Firebase Phase 3 Setup Checklist

**Objective:** Complete manual Firebase Console setup

---

## ✅ Pre-Setup Verification

- [x] firebase-tools installed (v16.0.1)
- [x] firebase.json created
- [x] database.rules.json created
- [x] storage.rules created
- [x] FirebaseConfig.kt updated
- [x] .gitignore updated
- [x] Documentation ready

**Status:** ✅ Automated setup complete

---

## 📋 Manual Setup Checklist

### 1. Create Firebase Project

- [ ] Go to https://console.firebase.google.com
- [ ] Click "Create a new project"
- [ ] Project name: `oyo-business-app`
- [ ] Uncheck "Enable Google Analytics" (optional)
- [ ] Click "Create project"
- [ ] Wait for project creation (2-5 minutes)

**Verification:** You see "Welcome to Firebase" screen

---

### 2. Enable Authentication

- [ ] Left sidebar → Click "Authentication"
- [ ] Click "Get Started"
- [ ] Click on "Phone Number" provider
- [ ] Toggle "Enable"
- [ ] Click "Save"

**Verification:** Phone Number shows "✅ Enabled"

---

### 3. Enable Realtime Database

- [ ] Left sidebar → Click "Realtime Database"
- [ ] Click "Create Database"
- [ ] Select region (e.g., `us-central1`)
- [ ] Start in "Test mode" (temporary for setup)
- [ ] Click "Create"
- [ ] Copy the URL that appears (looks like: `https://oyo-business-app-xxxxx.firebaseio.com`)

**Verification:** You see empty database structure

---

### 4. Enable Cloud Messaging

- [ ] Left sidebar → Click "Cloud Messaging"
- [ ] Copy the "Sender ID" number (12 digits)
- [ ] Save this number for later
- [ ] Under "Web push certificates": Click "Generate Key Pair"
- [ ] Save the generated files

**Verification:** You have the Sender ID written down

---

### 5. Enable Cloud Storage

- [ ] Left sidebar → Click "Storage"
- [ ] Click "Get Started"
- [ ] Select same region as Database (e.g., `us-central1`)
- [ ] Start in "Test mode"
- [ ] Click "Done"

**Verification:** You see empty storage bucket

---

### 6. Get Firebase Credentials

- [ ] Click gear icon (⚙️ Project Settings) top right
- [ ] Go to "Your apps" section
- [ ] Click on the "Web" app (or create if not exist)
- [ ] Copy the config object:

```javascript
const firebaseConfig = {
  apiKey: "AIzaSyDxxx...",              // ← Copy this
  authDomain: "oyo-business-app.firebaseapp.com",
  databaseURL: "https://oyo-business-app-xxxxx.firebaseio.com",
  projectId: "oyo-business-app",
  storageBucket: "oyo-business-app.appspot.com",
  messagingSenderId: "123456789012",    // ← Copy this
  appId: "1:123456789012:web:abcdef"    // ← Copy this
};
```

**Save these values:**
- [ ] API Key: `_______________`
- [ ] Sender ID: `_______________`
- [ ] App ID: `_______________`

---

### 7. Update FirebaseConfig.kt

Open: `shared/src/commonMain/kotlin/com/oyoplast/myoyobusinessapp/firebase/FirebaseConfig.kt`

Replace:
```kotlin
const val API_KEY = "AIzaSyDxxx..."              // From apiKey above
const val MESSAGING_SENDER_ID = "123456789012"   // From messagingSenderId
const val APP_ID = "1:123456789012:web:abcdef"   // From appId
```

- [ ] Updated API_KEY
- [ ] Updated MESSAGING_SENDER_ID
- [ ] Updated APP_ID
- [ ] Saved file

**⚠️ IMPORTANT:** Do NOT commit this file with real credentials to public Git!

---

### 8. Test Emulator Locally

```bash
cd OYO-Business-app
firebase emulators:start
```

- [ ] Emulator starts without errors
- [ ] Emulator UI accessible at http://localhost:4000
- [ ] Database emulator running on localhost:9000
- [ ] Auth emulator running on localhost:9099

**Verification:** All services show "✅ Running"

---

### 9. Create Test User in Emulator

In Emulator UI (http://localhost:4000):

- [ ] Go to "Authentication" tab
- [ ] Click "Create user"
- [ ] Phone: `+966 50 123 4567`
- [ ] Password: `test123456`
- [ ] Click "Add user"

**Verification:** User appears in the list

---

### 10. Test Realtime Database Connection

```bash
# In another terminal while emulator is running:
./gradlew :shared:test
```

- [ ] Tests pass successfully
- [ ] No connection errors to database

---

### 11. Deploy Security Rules (Production)

When ready for real Firebase (not test mode):

```bash
firebase deploy --only database,storage
```

- [ ] Database rules deployed
- [ ] Storage rules deployed
- [ ] No errors in deployment

**⚠️ Wait until:** You've fully tested in emulator

---

### 12. Git Commit & Push

```bash
git add .
git commit -m "🔐 Phase 3: Firebase credentials configured"
git push origin main
```

- [ ] Changes committed
- [ ] Pushed to origin

---

## ✅ Verification Checklist

- [ ] Firebase project created
- [ ] All 4 services enabled (Auth, DB, Messaging, Storage)
- [ ] Credentials obtained and saved
- [ ] FirebaseConfig.kt updated with real credentials
- [ ] Emulator runs successfully
- [ ] Test user created in emulator
- [ ] Database rules deployed
- [ ] Git committed

---

## 📚 Reference

**Documentation Files:**
- `docs/FIREBASE_SETUP_PHASE3.md` — Detailed step-by-step guide
- `docs/firebase-migration-plan.md` — Technical architecture
- `docs/FIREBASE_MIGRATION_STATUS.txt` — Overall progress

**Configuration Files:**
- `firebase.json` — Firebase CLI config
- `database.rules.json` — Security rules
- `storage.rules` — Storage rules
- `FirebaseConfig.kt` — Kotlin configuration

---

## ⏭️ Next Phase

Once all checkboxes are ✅, proceed to:

**Phase 4: Android Integration**
- Implement Firebase SDK in Android app
- Set up phone authentication
- Test on Android device

---

**Timeline:** 20-30 minutes to complete

**Questions?** See `docs/FIREBASE_SETUP_PHASE3.md` FAQ section
