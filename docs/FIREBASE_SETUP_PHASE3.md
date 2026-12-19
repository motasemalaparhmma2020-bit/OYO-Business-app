# Firebase Setup Guide — Phase 3

## ✅ What's Been Done Automatically

We've created the following configuration files:
- ✅ `firebase.json` — Firebase CLI configuration with Emulator settings
- ✅ `database.rules.json` — Realtime Database security rules
- ✅ `storage.rules` — Cloud Storage security rules
- ✅ Updated `FirebaseConfig.kt` — Ready to accept your credentials

---

## 📋 Manual Setup Steps (Do These Next)

### Step 1: Create Firebase Project

1. Go to **https://console.firebase.google.com**
2. Click **"Create a new project"**
3. Enter Project Name: `oyo-business-app`
4. ✅ Uncheck "Enable Google Analytics" (optional for now)
5. Click **"Create project"**
6. Wait for project creation (~2 minutes)

### Step 2: Enable Required Services

Once project is created:

#### 2a. Enable Authentication
1. Left sidebar → **Authentication**
2. Click **"Get Started"**
3. Enable: **Phone Number**
   - Click on "Phone Number"
   - Toggle **"Enable"**
   - Save

#### 2b. Enable Realtime Database
1. Left sidebar → **Realtime Database**
2. Click **"Create Database"**
3. Select Region: `us-central1` (or closest to you)
4. Start in **"Test mode"** (we'll add security rules later)
5. Click **"Create"**

#### 2c. Enable Cloud Messaging
1. Left sidebar → **Cloud Messaging**
2. Under **"Sender ID"** copy the number (you'll need it in Step 3)
3. Web Push Certificates: Click **"Generate Key Pair"** and save

#### 2d. Enable Cloud Storage
1. Left sidebar → **Storage**
2. Click **"Get Started"**
3. Select Region: Same as Database (e.g., `us-central1`)
4. Start in **"Test mode"**
5. Click **"Done"**

### Step 3: Get Your Firebase Credentials

1. Click **"Project Settings"** (gear icon, top right)
2. Go to **"Your apps"** section
3. Click **"Web"** (or create new Web app if not exist)
4. Copy the config object that looks like:
   ```javascript
   const firebaseConfig = {
     apiKey: "AIzaSyDxxx...",
     authDomain: "oyo-business-app.firebaseapp.com",
     databaseURL: "https://oyo-business-app-default-rtdb.firebaseio.com",
     projectId: "oyo-business-app",
     storageBucket: "oyo-business-app.appspot.com",
     messagingSenderId: "123456789012",
     appId: "1:123456789012:web:abcdef123456"
   };
   ```

### Step 4: Update FirebaseConfig.kt

Open `shared/src/commonMain/kotlin/com/oyoplast/myoyobusinessapp/firebase/FirebaseConfig.kt`

Replace these values with your actual credentials from Step 3:
```kotlin
const val API_KEY = "AIzaSyDxxx..."              // From apiKey
const val MESSAGING_SENDER_ID = "123456789012"   // From messagingSenderId
const val APP_ID = "1:123456789012:web:abcdef"   // From appId
```

**⚠️ Important:** Do NOT commit credentials to Git! Add to `.gitignore`:
```
# .gitignore
FirebaseConfig.kt
google-services.json
```

### Step 5: Deploy Security Rules

Once you're ready for production, deploy the rules we created:

```bash
firebase deploy --only database,storage
```

---

## 🧪 Testing with Firebase Emulator

### Local Development Setup

1. **Start the Emulator Suite:**
   ```bash
   firebase emulators:start
   ```

2. **Emulator will run on:**
   - 🌐 UI: http://localhost:4000
   - 🔐 Auth: localhost:9099
   - 💾 Database: localhost:9000
   - 📦 Storage: localhost:9199

3. **Enable Emulator in Code (Development Only):**
   
   In `FirebaseConfig.kt`, set:
   ```kotlin
   const val USE_EMULATOR_FOR_DEVELOPMENT = true
   ```

4. **Run Tests:**
   ```bash
   ./gradlew :shared:test
   ```

---

## 📱 Android Integration

### Add Google Services Credential

1. Firebase Console → **Project Settings**
2. Tab: **"Service Accounts"**
3. Click **"Generate New Private Key"** → Saves `oyo-business-app-xxxxx.json`
4. Place in `android/app/` directory

### Add to build.gradle

```gradle
plugins {
    id 'com.google.gms.google-services'
}

dependencies {
    implementation platform('com.google.firebase:firebase-bom:33.0.0')
    implementation 'com.google.firebase:firebase-database-ktx'
    implementation 'com.google.firebase:firebase-auth-ktx'
    implementation 'com.google.firebase:firebase-messaging-ktx'
    implementation 'com.google.firebase:firebase-storage-ktx'
}
```

---

## 🌐 Web Integration

### Initialize in JavaScript

```javascript
import { initializeApp } from "firebase/app";
import { getDatabase } from "firebase/database";
import { getAuth } from "firebase/auth";

const firebaseConfig = { /* from Step 3 */ };
const app = initializeApp(firebaseConfig);
const database = getDatabase(app);
const auth = getAuth(app);
```

---

## ✅ Verification Checklist

- [ ] Firebase project created
- [ ] Authentication (Phone) enabled
- [ ] Realtime Database created
- [ ] Cloud Messaging enabled
- [ ] Storage bucket created
- [ ] Credentials copied to `FirebaseConfig.kt`
- [ ] Security Rules deployed
- [ ] Emulator runs successfully
- [ ] Android/Web integration tested

---

## 📚 Reference Files

| File | Purpose |
|------|---------|
| `firebase.json` | Firebase CLI config & Emulator settings |
| `database.rules.json` | Realtime Database security rules |
| `storage.rules` | Cloud Storage security rules |
| `FirebaseConfig.kt` | Kotlin configuration with credentials |
| `docs/firebase-migration-plan.md` | Full technical architecture |

---

## ❓ Common Issues

**Q: "Firebase project creation is pending"**
- Wait 2-5 minutes and refresh the page

**Q: "Cannot connect to Emulator"**
- Ensure `firebase emulators:start` is running
- Check firewall isn't blocking localhost:9000

**Q: "Credentials not working"**
- Double-check you copied the EXACT values from Project Settings
- Ensure no extra spaces or quotes

---

**Last Updated:** 2026-12-20 | Phase 3: Firebase Setup
