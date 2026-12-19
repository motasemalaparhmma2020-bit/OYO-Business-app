package com.oyoplast.myoyobusinessapp.firebase

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Android-specific Firebase Authentication implementation
 * Handles phone number verification and user authentication
 */
class FirebaseAuthServiceAndroid(context: Context) {
    
    private val auth = FirebaseAuth.getInstance()
    private val database = FirebaseDatabase.getInstance().reference
    private var verificationId: String? = null
    private var resendToken: PhoneAuthProvider.ForceResendingToken? = null
    
    companion object {
        private const val TAG = "FirebaseAuthAndroid"
        private const val PHONE_AUTH_TIMEOUT_SECONDS = 120L
    }
    
    /**
     * Send OTP to phone number
     * @param phoneNumber Full phone number with country code (e.g., +966501234567)
     * @param callbacks Callbacks for verification events
     */
    fun sendPhoneOtp(
        phoneNumber: String,
        callbacks: PhoneAuthCallbacks
    ) {
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                // Auto-retrieval or instant verification
                signInWithPhoneAuthCredential(credential)
                callbacks.onVerificationCompleted()
            }
            
            override fun onVerificationFailed(e: Exception) {
                callbacks.onVerificationFailed(e.message ?: "Unknown error")
            }
            
            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                this@FirebaseAuthServiceAndroid.verificationId = verificationId
                this@FirebaseAuthServiceAndroid.resendToken = token
                callbacks.onCodeSent()
            }
        }
        
        PhoneAuthProvider.getInstance().verifyPhoneNumber(
            phoneNumber,
            PHONE_AUTH_TIMEOUT_SECONDS,
            java.util.concurrent.TimeUnit.SECONDS,
            androidx.core.app.ContextCompat.getMainExecutor(android.app.Application()),
            callbacks
        )
    }
    
    /**
     * Verify OTP code sent to phone
     * @param code 6-digit OTP code
     * @param callbacks Result callbacks
     */
    fun verifyPhoneOtp(
        code: String,
        callbacks: PhoneAuthCallbacks
    ) {
        val verificationId = this.verificationId
        if (verificationId == null) {
            callbacks.onVerificationFailed("No verification ID found. Send OTP first.")
            return
        }
        
        val credential = PhoneAuthProvider.getCredential(verificationId, code)
        signInWithPhoneAuthCredential(credential, callbacks)
    }
    
    /**
     * Sign in with phone auth credential
     */
    private fun signInWithPhoneAuthCredential(
        credential: PhoneAuthCredential,
        callbacks: PhoneAuthCallbacks? = null
    ) {
        auth.signInWithCredential(credential)
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    val userId = auth.currentUser?.uid
                    if (userId != null) {
                        // Create user profile in database
                        createUserProfile(userId)
                        callbacks?.onSignInSuccess(userId)
                    }
                } else {
                    callbacks?.onVerificationFailed(
                        task.exception?.message ?: "Sign in failed"
                    )
                }
            }
    }
    
    /**
     * Create user profile in Firebase Realtime Database
     */
    private fun createUserProfile(userId: String) {
        val user = auth.currentUser ?: return
        val userRef = database.child("users").child(userId)
        
        userRef.addListenerForSingleValueEvent(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) {
                    // Create new user profile
                    val userProfile = mapOf(
                        "phone" to user.phoneNumber,
                        "createdAt" to System.currentTimeMillis(),
                        "kind" to "personal",
                        "profile" to mapOf(
                            "name" to "",
                            "avatar" to ""
                        )
                    )
                    userRef.setValue(userProfile)
                }
            }
            
            override fun onCancelled(error: DatabaseError) {
                // Log error but don't fail sign-in
            }
        })
    }
    
    /**
     * Get current user ID
     */
    fun getCurrentUserId(): String? = auth.currentUser?.uid
    
    /**
     * Check if user is authenticated
     */
    fun isAuthenticated(): Boolean = auth.currentUser != null
    
    /**
     * Sign out current user
     */
    fun signOut() {
        auth.signOut()
    }
}

/**
 * Callbacks for phone authentication events
 */
interface PhoneAuthCallbacks {
    fun onCodeSent()
    fun onVerificationCompleted()
    fun onVerificationFailed(error: String)
    fun onSignInSuccess(userId: String)
}
