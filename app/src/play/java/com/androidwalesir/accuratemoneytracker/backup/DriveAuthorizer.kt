package com.androidwalesir.accuratemoneytracker.backup

import android.accounts.Account
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.RevokeAccessRequest
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Google authorization for the Drive app data folder only (Play services AuthorizationClient; no
 * Google Sign-In, no other scopes). The first call asks the user to pick an account and agree;
 * later calls, including the background worker's, get a token silently.
 */
@Singleton
class DriveAuthorizer @Inject constructor(@ApplicationContext private val context: Context) {
    private val client get() = Identity.getAuthorizationClient(context)
    private val request = AuthorizationRequest.Builder().setRequestedScopes(listOf(Scope(SCOPE))).build()

    suspend fun token(): DriveToken = try {
        map(client.authorize(request).await())
    } catch (e: Exception) {
        DriveToken.Failed(e.message)
    }

    fun fromIntent(data: Intent?): DriveToken = try {
        map(client.getAuthorizationResultFromIntent(data))
    } catch (e: Exception) {
        DriveToken.Failed(e.message)
    }

    suspend fun clearToken(token: String) {
        runCatching { client.clearToken(ClearTokenRequest.builder().setToken(token).build()).await() }
    }

    suspend fun revoke(account: String?) {
        if (account == null) return
        client.revokeAccess(
            RevokeAccessRequest.builder().setAccount(Account(account, "com.google")).setScopes(listOf(Scope(SCOPE))).build(),
        ).await()
    }

    private fun map(r: AuthorizationResult): DriveToken {
        if (r.hasResolution()) return r.pendingIntent?.let { DriveToken.NeedsConsent(it) } ?: DriveToken.Failed(null)
        val token = r.accessToken ?: return DriveToken.Failed(null)
        return DriveToken.Ok(token)
    }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { cont.resume(it) }
        addOnFailureListener { cont.resumeWithException(it) }
        addOnCanceledListener { cont.cancel() }
    }

    companion object {
        const val AVAILABLE = true
        const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    }
}
