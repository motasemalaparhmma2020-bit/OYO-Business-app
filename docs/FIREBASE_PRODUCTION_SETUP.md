# Production Firebase Configuration Guide

## 1. Create Production Firebase Project

### Via Firebase Console
1. Go to [Firebase Console](https://console.firebase.google.com)
2. Click "Add project"
3. Project name: `oyo-business-app-prod`
4. Enable Google Analytics (recommended)
5. Select region: **US (us-central1)** for optimal latency
6. Click "Create project"

### Project ID
```
oyo-business-app-prod
```

## 2. Setup Firebase Services

### 2.1 Authentication
```bash
# Enable Phone Authentication
# In Firebase Console:
# - Authentication → Sign-in method
# - Enable Phone
# - Set test phone numbers (if needed for testing)

# Configure OTP settings:
- OTP timeout: 120 seconds ✅
- Maximum sign-in attempts: 5 per IP per hour
- Block suspicious IPs: Enabled
```

### 2.2 Realtime Database
```json
{
  "databaseURL": "https://oyo-business-app-prod-default-rtdb.firebaseio.com"
}
```

**Create production database:**
- Region: **us-central1**
- Mode: **Locked** (strict security rules)

### 2.3 Cloud Messaging
```bash
# Configure FCM
# Cloud Messaging → Project credentials
# Server API Key: Generate and store securely

# Topics to create:
- "transactions"
- "payments"
- "reconciliation"
- "user_${userId}"
```

### 2.4 Cloud Storage
```
Bucket: oyo-business-app-prod.appspot.com
Region: us-central1
Versioning: Enabled
Lifecycle:
  - Delete objects after 30 days (archived backups)
  - Archive objects after 7 days
```

## 3. Security Rules

### 3.1 Authentication Rules
```json
{
  "rules": {
    "rules_version": "2",
    "match": "/databases/{database}/documents {
      match /users/{userId} {
        allow read: if request.auth.uid == userId || request.auth.token.admin == true;
        allow write: if request.auth.uid == userId;
        allow create: if request.auth.uid != null;
      }
      
      match /transactions/{transactionId} {
        allow read: if request.auth.uid != null;
        allow write: if 
          request.auth.uid != null && 
          request.resource.data.userId == request.auth.uid &&
          request.resource.data.amount > 0 &&
          request.resource.data.timestamp == now;
        allow delete: if request.auth.token.admin == true;
      }
      
      match /ledgers/{ledgerId} {
        allow read: if request.auth.uid != null;
        allow write: if request.auth.token.admin == true;
      }
      
      match /sync-queue/{queueId} {
        allow read: if request.auth.uid == request.resource.data.userId;
        allow write: if request.auth.uid != null;
        allow delete: if request.auth.token.admin == true;
      }
      
      match /backups/{backupId} {
        allow read: if request.auth.token.admin == true;
        allow write: if request.auth.token.admin == true;
      }
    }"
  }
}
```

### 3.2 Storage Rules
```
rules_version = '2';
service firebase.storage {
  match /b/{bucket}/o {
    match /users/{userId}/profile-image/{allPaths=**} {
      allow read: if request.auth.uid != null;
      allow write: if request.auth.uid == userId && 
        resource.size < 10 * 1024 * 1024;
    }
    
    match /transactions/{transactionId}/attachments/{allPaths=**} {
      allow read: if request.auth.uid != null;
      allow write: if request.auth.uid != null && 
        resource.size < 10 * 1024 * 1024;
    }
    
    match /backups/{allPaths=**} {
      allow read: if request.auth.token.admin == true;
      allow write: if request.auth.token.admin == true;
    }
  }
}
```

## 4. Data Structure

### Users Collection
```json
{
  "users": {
    "userId123": {
      "phone": "+1234567890",
      "name": "John Doe",
      "email": "john@example.com",
      "profileImage": "gs://bucket/users/userId123/profile.jpg",
      "createdAt": 1234567890,
      "lastSync": 1234567890,
      "syncStatus": "SYNCED"
    }
  }
}
```

### Transactions Collection
```json
{
  "transactions": {
    "tx123": {
      "id": "tx123",
      "userId": "userId123",
      "amount": "1000.00",
      "type": "PAYMENT",
      "status": "COMPLETED",
      "timestamp": 1234567890,
      "syncedAt": 1234567890,
      "conflictResolved": false,
      "notes": "Payment for services"
    }
  }
}
```

### Ledgers Collection
```json
{
  "ledgers": {
    "ledger123": {
      "userId": "userId123",
      "balance": "15000.00",
      "pendingAmount": "0.00",
      "rejectedAmount": "0.00",
      "lastReconciliation": 1234567890,
      "healthScore": 100,
      "discrepanciesFound": 0
    }
  }
}
```

## 5. Backup Configuration

### Automated Backups
```bash
# Enable automated backups
- Frequency: Daily at 02:00 UTC
- Retention: 30 days
- Location: Cloud Storage (oyo-business-app-prod.appspot.com/backups)
```

### Backup Structure
```
backups/
├── daily/
│   ├── 2024-01-01/
│   │   ├── users.json
│   │   ├── transactions.json
│   │   └── ledgers.json
│   ├── 2024-01-02/
│   │   └── ...
├── weekly/
│   ├── 2024-W01/
│   │   └── ...
└── monthly/
    ├── 2024-01/
    │   └── ...
```

## 6. Monitoring & Alerting

### Key Metrics to Monitor
1. **Authentication**
   - Failed OTP attempts
   - Account lockouts
   - Auth errors

2. **Realtime Database**
   - Write latency (target: <100ms)
   - Read latency (target: <50ms)
   - Sync failures
   - Connection errors

3. **Cloud Messaging**
   - FCM delivery rate (target: >99%)
   - Notification failures
   - Topic subscription issues

4. **Cloud Storage**
   - Upload failures
   - Download latency
   - Quota usage

5. **Sync Engine**
   - Sync queue size (target: <100 pending)
   - Conflict detection rate
   - Reconciliation failures
   - Batch processing duration

### Alert Thresholds
```yaml
Alerts:
  - Sync failures > 1% → PagerDuty
  - FCM delivery < 95% → Email
  - Write latency > 500ms → Slack
  - Database quota > 80% → Email + PagerDuty
  - Authentication errors > 100/hour → Slack
```

## 7. Environment Configuration

### Production (FirebaseConfig.kt)
```kotlin
object FirebaseConfig {
    const val PROJECT_ID = "oyo-business-app-prod"
    const val API_KEY = "AIzaSyXxxx_PROD_API_KEY_xxx"
    const val AUTH_DOMAIN = "oyo-business-app-prod.firebaseapp.com"
    const val DATABASE_URL = "https://oyo-business-app-prod-default-rtdb.firebaseio.com"
    const val STORAGE_BUCKET = "oyo-business-app-prod.appspot.com"
    const val MESSAGING_SENDER_ID = "123456789012"
    const val APP_ID = "1:123456789012:web:abcdef123456"
    
    object Environment {
        const val USE_EMULATOR_FOR_DEVELOPMENT = false
        const val PRODUCTION_MODE = true
        const val ANALYTICS_ENABLED = true
    }
}
```

### Staging (FirebaseConfig.kt)
```kotlin
object FirebaseConfig {
    const val PROJECT_ID = "oyo-business-app-staging"
    const val API_KEY = "AIzaSyXxxx_STAGING_API_KEY_xxx"
    const val AUTH_DOMAIN = "oyo-business-app-staging.firebaseapp.com"
    const val DATABASE_URL = "https://oyo-business-app-staging-default-rtdb.firebaseio.com"
    const val STORAGE_BUCKET = "oyo-business-app-staging.appspot.com"
    const val MESSAGING_SENDER_ID = "987654321098"
    const val APP_ID = "1:987654321098:web:fedcba654321"
    
    object Environment {
        const val USE_EMULATOR_FOR_DEVELOPMENT = false
        const val PRODUCTION_MODE = false
        const val ANALYTICS_ENABLED = true
    }
}
```

## 8. CI/CD Integration

### GitHub Actions Workflow
```yaml
name: Deploy to Firebase Production

on:
  push:
    branches: [main]
    paths:
      - 'shared/src/commonMain/kotlin/com/oyoplast/myoyobusinessapp/firebase/**'
      - 'docs/FIREBASE_*.md'

jobs:
  deploy:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v3
      
      - name: Setup Node.js
        uses: actions/setup-node@v3
        with:
          node-version: '18'
      
      - name: Install Firebase CLI
        run: npm install -g firebase-tools
      
      - name: Authenticate with Firebase
        run: |
          echo "${{ secrets.FIREBASE_SERVICE_ACCOUNT }}" > key.json
          firebase login:ci --token "${{ secrets.FIREBASE_TOKEN }}"
      
      - name: Deploy Security Rules
        run: firebase deploy --only database:rules --project oyo-business-app-prod
      
      - name: Deploy Storage Rules
        run: firebase deploy --only storage:rules --project oyo-business-app-prod
      
      - name: Notify Slack
        if: always()
        run: |
          curl -X POST ${{ secrets.SLACK_WEBHOOK }} \
            -d @- <<EOF
          {
            "text": "Firebase deployment completed"
          }
          EOF
```

## 9. Deployment Checklist

- [ ] Production Firebase project created
- [ ] Security rules validated and deployed
- [ ] Authentication configured (Phone OTP)
- [ ] Realtime Database initialized
- [ ] Cloud Messaging configured
- [ ] Cloud Storage setup with backups
- [ ] Automated backups enabled
- [ ] Monitoring dashboards created
- [ ] Alert rules configured
- [ ] Environment variables set
- [ ] CI/CD pipeline configured
- [ ] Team member access configured
- [ ] API key restrictions set
- [ ] 2FA enabled on Firebase account
- [ ] Disaster recovery plan documented

## 10. Post-Deployment

### Day 1: Monitoring
- Monitor authentication errors
- Check sync queue size
- Verify FCM delivery
- Monitor database latency

### Day 7: Performance Review
- Analyze sync performance metrics
- Review conflict resolution statistics
- Check backup completion
- Validate security rules

### Day 30: Full Assessment
- Capacity planning review
- Security audit
- Performance optimization
- Cost analysis
