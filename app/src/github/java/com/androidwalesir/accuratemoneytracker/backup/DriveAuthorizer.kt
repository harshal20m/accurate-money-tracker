package com.androidwalesir.accuratemoneytracker.backup

import android.content.Intent
import javax.inject.Inject
import javax.inject.Singleton

/** The github build has no Google Play services: no Drive backup (local backups still work). */
@Singleton
class DriveAuthorizer @Inject constructor() {
    suspend fun token(): DriveToken = DriveToken.Failed(null)
    fun fromIntent(data: Intent?): DriveToken = DriveToken.Failed(null)
    suspend fun clearToken(token: String) = Unit
    suspend fun revoke(account: String?) = Unit

    companion object {
        const val AVAILABLE = false
    }
}
