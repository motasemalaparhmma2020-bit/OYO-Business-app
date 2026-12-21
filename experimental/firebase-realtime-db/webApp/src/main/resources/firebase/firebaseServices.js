/**
 * Firebase Web Services Implementation
 * JavaScript layer for Firebase SDK
 * Location: webApp/src/main/resources/firebase/firebaseServices.js
 */

import { initializeApp } from "firebase/app";
import { 
  getAuth, 
  RecaptchaVerifier, 
  signInWithPhoneNumber,
  signOut as firebaseSignOut,
  onAuthStateChanged
} from "firebase/auth";
import {
  getDatabase,
  ref,
  set,
  get,
  child,
  query,
  orderByChild,
  equalTo,
  onValue,
  update,
  remove
} from "firebase/database";
import {
  getMessaging,
  getToken,
  onMessage,
  subscribeToTopic,
  unsubscribeFromTopic
} from "firebase/messaging";
import {
  getStorage,
  ref as storageRef,
  uploadBytes,
  getBytes,
  deleteObject,
  getDownloadURL
} from "firebase/storage";

// Firebase Configuration (from FirebaseConfig.kt)
const firebaseConfig = {
  apiKey: window.__FIREBASE_API_KEY__,
  authDomain: "oyo-business-app.firebaseapp.com",
  databaseURL: "https://oyo-business-app-default-rtdb.firebaseio.com",
  projectId: "oyo-business-app",
  storageBucket: "oyo-business-app.appspot.com",
  messagingSenderId: window.__FIREBASE_MESSAGING_SENDER_ID__,
  appId: window.__FIREBASE_APP_ID__
};

// Initialize Firebase
const app = initializeApp(firebaseConfig);
const auth = getAuth(app);
const database = getDatabase(app);
const messaging = getMessaging(app);
const storage = getStorage(app);

/**
 * Firebase Authentication Service
 */
export const FirebaseAuth = {
  recaptchaVerifier: null,

  /**
   * Send OTP to phone number
   */
  sendPhoneOtp(phoneNumber, elementId) {
    if (!this.recaptchaVerifier) {
      this.recaptchaVerifier = new RecaptchaVerifier(auth, elementId, {
        size: "invisible",
        callback: (token) => {
          console.log("Recaptcha verified:", token);
        },
        "expired-callback": () => {
          console.log("Recaptcha expired");
        }
      });
    }

    signInWithPhoneNumber(auth, phoneNumber, this.recaptchaVerifier)
      .then((confirmationResult) => {
        window.confirmationResult = confirmationResult;
        console.log("OTP sent successfully");
        window.dispatchEvent(new CustomEvent("otpSent"));
      })
      .catch((error) => {
        console.error("Error sending OTP:", error);
        window.dispatchEvent(new CustomEvent("otpError", { detail: error.message }));
      });
  },

  /**
   * Verify OTP code
   */
  verifyOtp(code) {
    return new Promise((resolve, reject) => {
      if (!window.confirmationResult) {
        reject(new Error("No OTP sent yet"));
        return;
      }

      window.confirmationResult
        .confirm(code)
        .then((result) => {
          const userId = result.user.uid;
          console.log("User authenticated:", userId);
          resolve(userId);
          window.dispatchEvent(new CustomEvent("authenticated", { detail: userId }));
        })
        .catch((error) => {
          console.error("Error verifying OTP:", error);
          reject(error);
          window.dispatchEvent(new CustomEvent("verificationError", { detail: error.message }));
        });
    });
  },

  /**
   * Get current user ID
   */
  getCurrentUser() {
    return new Promise((resolve) => {
      onAuthStateChanged(auth, (user) => {
        if (user) {
          resolve(user.uid);
        } else {
          resolve(null);
        }
      });
    });
  },

  /**
   * Sign out
   */
  signOut() {
    firebaseSignOut(auth)
      .then(() => {
        console.log("User signed out");
        window.dispatchEvent(new CustomEvent("signedOut"));
      })
      .catch((error) => {
        console.error("Error signing out:", error);
      });
  }
};

/**
 * Firebase Database Service
 */
export const FirebaseDatabase = {
  /**
   * Save transaction
   */
  async saveTransaction(userId, transaction) {
    try {
      const txnRef = ref(database, `transactions/${Date.now()}-${Math.random().toString(36).substr(2, 9)}`);
      const transactionId = txnRef.key;

      const txnWithId = {
        ...transaction,
        id: transactionId,
        createdAt: Date.now()
      };

      await set(txnRef, txnWithId);

      // Add to sync queue
      await this.addToSyncQueue(userId, transactionId);

      return transactionId;
    } catch (error) {
      console.error("Error saving transaction:", error);
      throw error;
    }
  },

  /**
   * Get transaction by ID
   */
  async getTransaction(transactionId) {
    try {
      const snapshot = await get(child(ref(database), `transactions/${transactionId}`));
      return snapshot.val();
    } catch (error) {
      console.error("Error getting transaction:", error);
      throw error;
    }
  },

  /**
   * Get all user transactions
   */
  async getAllUserTransactions(userId) {
    try {
      // Get transactions where user is sender
      const senderQuery = query(
        ref(database, "transactions"),
        orderByChild("sender"),
        equalTo(userId)
      );

      const snapshot = await get(senderQuery);
      const transactions = [];

      snapshot.forEach((child) => {
        transactions.push(child.val());
      });

      // Also get transactions where user is receiver
      const receiverQuery = query(
        ref(database, "transactions"),
        orderByChild("receiver"),
        equalTo(userId)
      );

      const receiverSnapshot = await get(receiverQuery);
      receiverSnapshot.forEach((child) => {
        transactions.push(child.val());
      });

      return transactions;
    } catch (error) {
      console.error("Error getting transactions:", error);
      throw error;
    }
  },

  /**
   * Listen to transaction updates in real-time
   */
  listenToTransaction(transactionId, callback) {
    const txnRef = ref(database, `transactions/${transactionId}`);
    onValue(txnRef, (snapshot) => {
      callback(snapshot.val());
    });
  },

  /**
   * Update ledger
   */
  async updateLedger(userId, ledger) {
    try {
      await set(ref(database, `ledgers/${userId}`), ledger);
    } catch (error) {
      console.error("Error updating ledger:", error);
      throw error;
    }
  },

  /**
   * Get ledger
   */
  async getLedger(userId) {
    try {
      const snapshot = await get(child(ref(database), `ledgers/${userId}`));
      return snapshot.val();
    } catch (error) {
      console.error("Error getting ledger:", error);
      throw error;
    }
  },

  /**
   * Add to sync queue
   */
  async addToSyncQueue(userId, transactionId) {
    try {
      const queueRef = ref(database, `sync-queue/${userId}`);
      const snapshot = await get(queueRef);
      const queue = snapshot.val() ? snapshot.val().split(",") : [];
      queue.push(transactionId);
      await set(queueRef, queue.join(","));
    } catch (error) {
      console.error("Error adding to sync queue:", error);
    }
  },

  /**
   * Get sync queue
   */
  async getSyncQueue(userId) {
    try {
      const snapshot = await get(child(ref(database), `sync-queue/${userId}`));
      const queueString = snapshot.val() || "";
      return queueString ? queueString.split(",") : [];
    } catch (error) {
      console.error("Error getting sync queue:", error);
      return [];
    }
  },

  /**
   * Clear sync queue
   */
  async clearSyncQueue(userId) {
    try {
      await remove(ref(database, `sync-queue/${userId}`));
    } catch (error) {
      console.error("Error clearing sync queue:", error);
    }
  }
};

/**
 * Firebase Messaging Service
 */
export const FirebaseMessaging = {
  /**
   * Get FCM token
   */
  async getToken() {
    try {
      const token = await getToken(messaging, {
        vapidKey: window.__FIREBASE_VAPID_KEY__
      });
      return token;
    } catch (error) {
      console.error("Error getting FCM token:", error);
      throw error;
    }
  },

  /**
   * Subscribe to topic
   */
  subscribeToTopic(topic) {
    subscribeToTopic(messaging, topic)
      .then(() => console.log(`Subscribed to topic: ${topic}`))
      .catch((error) => console.error("Error subscribing to topic:", error));
  },

  /**
   * Unsubscribe from topic
   */
  unsubscribeFromTopic(topic) {
    unsubscribeFromTopic(messaging, topic)
      .then(() => console.log(`Unsubscribed from topic: ${topic}`))
      .catch((error) => console.error("Error unsubscribing from topic:", error));
  },

  /**
   * Handle incoming messages
   */
  onMessage(callback) {
    onMessage(messaging, (message) => {
      console.log("Message received:", message);
      callback(message);
    });
  }
};

/**
 * Firebase Storage Service
 */
export const FirebaseStorage = {
  /**
   * Upload file
   */
  async uploadFile(path, file) {
    try {
      const fileRef = storageRef(storage, path);
      await uploadBytes(fileRef, file);
      const downloadUrl = await getDownloadURL(fileRef);
      return downloadUrl;
    } catch (error) {
      console.error("Error uploading file:", error);
      throw error;
    }
  },

  /**
   * Download file
   */
  async downloadFile(url) {
    try {
      const fileRef = storageRef(storage, url);
      const bytes = await getBytes(fileRef);
      return bytes;
    } catch (error) {
      console.error("Error downloading file:", error);
      throw error;
    }
  },

  /**
   * Delete file
   */
  async deleteFile(path) {
    try {
      const fileRef = storageRef(storage, path);
      await deleteObject(fileRef);
    } catch (error) {
      console.error("Error deleting file:", error);
      throw error;
    }
  }
};

// Export all services
export default {
  auth: FirebaseAuth,
  database: FirebaseDatabase,
  messaging: FirebaseMessaging,
  storage: FirebaseStorage
};
