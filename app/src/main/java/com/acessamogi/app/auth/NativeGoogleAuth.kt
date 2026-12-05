package com.acessamogi.app.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.CancellationException

class NativeGoogleAuth(private val enabled: Boolean,private val clientId: String) {
    fun available(context: Context): Boolean = enabled && clientId.isNotBlank() &&
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)==ConnectionResult.SUCCESS

    suspend fun request(context: Context): GoogleResult {
        if(!available(context)) return GoogleResult.Failure(AuthFailure.GOOGLE_UNAVAILABLE)
        return try {
            val nonce=GoogleNonce.raw()
            val option=GetSignInWithGoogleOption.Builder(clientId).setNonce(GoogleNonce.challenge(nonce)).build()
            val result=CredentialManager.create(context).getCredential(context,GetCredentialRequest.Builder().addCredentialOption(option).build())
            val credential=result.credential
            if(credential !is CustomCredential || credential.type!=GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                GoogleResult.Failure(AuthFailure.GOOGLE_UNAVAILABLE)
            } else {
                val token=GoogleIdTokenCredential.createFrom(credential.data).idToken
                if(token.isBlank()) GoogleResult.Failure(AuthFailure.GOOGLE_UNAVAILABLE)
                else GoogleResult.Received(GoogleCredential(token,nonce))
            }
        } catch (_: GetCredentialCancellationException) { GoogleResult.Failure(AuthFailure.CANCELLED) }
        catch(e: CancellationException) { throw e }
        catch (_: GetCredentialException) { GoogleResult.Failure(AuthFailure.GOOGLE_UNAVAILABLE) }
        catch (_: Exception) { GoogleResult.Failure(AuthFailure.GOOGLE_UNAVAILABLE) }
    }
    suspend fun clear(context: Context) {
        if(enabled) CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
    }
}
