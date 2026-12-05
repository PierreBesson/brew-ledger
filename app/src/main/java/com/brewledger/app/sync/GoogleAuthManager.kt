package com.brewledger.app.sync

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.tasks.await

sealed class GoogleAuthResult {
    data class Authorized(val accessToken: String) : GoogleAuthResult()
    data class NeedsConsent(val pendingIntent: PendingIntent) : GoogleAuthResult()
    data class Error(val message: String, val isTransient: Boolean = false) : GoogleAuthResult()
}

interface GoogleTokenProvider {
    suspend fun getAccessTokenSilently(): GoogleAuthResult
}

/**
 * Least-privilege Google OAuth2 authorization via Google Play Services AuthorizationClient.
 *
 * Uses ONLY `https://www.googleapis.com/auth/drive.file`, so BrewLog can access only
 * spreadsheets it creates itself and cannot read or modify any other Drive files.
 * No OAuth client secrets are embedded in the APK and tokens are kept strictly in memory.
 */
class GoogleAuthManager(
    private val context: Context
) : GoogleTokenProvider {

    private val authClient by lazy { Identity.getAuthorizationClient(context.applicationContext) }

    fun isPlayServicesAvailable(): Boolean {
        val status = GoogleApiAvailability.getInstance()
            .isGooglePlayServicesAvailable(context.applicationContext)
        return status == ConnectionResult.SUCCESS
    }

    suspend fun requestAuthorization(): GoogleAuthResult {
        if (!isPlayServicesAvailable()) {
            return GoogleAuthResult.Error(
                "Google Play Services is required for Google Sheets sync on this device."
            )
        }
        return try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))
                .build()
            val result = authClient.authorize(request).await()
            when {
                result.hasResolution() && result.pendingIntent != null -> {
                    GoogleAuthResult.NeedsConsent(result.pendingIntent!!)
                }
                !result.accessToken.isNullOrBlank() -> {
                    GoogleAuthResult.Authorized(result.accessToken!!)
                }
                else -> {
                    GoogleAuthResult.Error("Google authorization did not return an access token.")
                }
            }
        } catch (e: ApiException) {
            val transient = e.statusCode == 7 /* NETWORK_ERROR */ || e.statusCode == 8 /* INTERNAL_ERROR */
            val friendly = when (e.statusCode) {
                10 -> "OAuth client not configured for this build's SHA-1 fingerprint (DEVELOPER_ERROR). See README for setup."
                7 -> "Network unavailable while contacting Google."
                12501 -> "Google sign-in was cancelled."
                else -> "Google authorization failed (code ${e.statusCode}): ${e.localizedMessage ?: "unknown error"}"
            }
            GoogleAuthResult.Error(friendly, isTransient = transient)
        } catch (e: Exception) {
            GoogleAuthResult.Error(
                e.localizedMessage ?: "Unable to authorize with Google.",
                isTransient = true
            )
        }
    }

    override suspend fun getAccessTokenSilently(): GoogleAuthResult = requestAuthorization()

    fun handleAuthorizationResultIntent(data: Intent?): GoogleAuthResult {
        if (data == null) {
            return GoogleAuthResult.Error("Google authorization was cancelled.")
        }
        return try {
            val result = authClient.getAuthorizationResultFromIntent(data)
            val token = result.accessToken
            if (!token.isNullOrBlank()) {
                GoogleAuthResult.Authorized(token)
            } else {
                GoogleAuthResult.Error("Google authorization completed without an access token.")
            }
        } catch (e: ApiException) {
            GoogleAuthResult.Error("Authorization failed (code ${e.statusCode}): ${e.localizedMessage ?: "unknown error"}")
        } catch (e: Exception) {
            GoogleAuthResult.Error(e.localizedMessage ?: "Unable to read Google authorization result.")
        }
    }

    companion object {
        /** Least-privilege scope: access only files created or opened by BrewLog. */
        const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
    }
}
