package com.oyoplast.myoyobusinessapp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.oyoplast.myoyobusinessapp.ui.LocalOyoGoogleIdentity

@Composable
internal fun OyoGoogleIdentityProvider(content: @Composable () -> Unit) {
    val context = LocalContext.current
    CompositionLocalProvider(LocalOyoGoogleIdentity provides { clientId, nonce ->
        require(clientId.endsWith(".apps.googleusercontent.com") && nonce.matches(Regex("[a-f0-9]{64}")))
        try {
            val option = GetSignInWithGoogleOption.Builder(clientId).setNonce(nonce).build()
            val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
            val result = CredentialManager.create(context).getCredential(context = context, request = request)
            val credential = result.credential
            require(credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
            GoogleIdTokenCredential.createFrom(credential.data).idToken
        } catch (_: GetCredentialCancellationException) { "" }
    }) { content() }
}
