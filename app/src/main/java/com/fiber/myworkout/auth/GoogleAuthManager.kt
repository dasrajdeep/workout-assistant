package com.fiber.myworkout.auth

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class UserProfile(
    val id: String,
    val email: String,
    val displayName: String?,
    val profilePictureUri: String?,
    val idToken: String
)

class GoogleAuthManager(private val context: Context) {
    private val credentialManager = CredentialManager.create(context)

    // Web Application Client ID from Google Cloud Console
    private val webClientId = "your-google-oauth-web-client-id.apps.googleusercontent.com"

    suspend fun signInWithGoogle(): Result<UserProfile> = withContext(Dispatchers.IO) {
        requestProfile(filterByAuthorizedAccounts = false, autoSelect = false)
    }

    // Google ID tokens expire after about an hour, so a fresh one is requested before each sync.
    suspend fun refreshIdToken(): Result<String> = withContext(Dispatchers.IO) {
        requestProfile(filterByAuthorizedAccounts = true, autoSelect = true).map { it.idToken }
    }

    private suspend fun requestProfile(
        filterByAuthorizedAccounts: Boolean,
        autoSelect: Boolean
    ): Result<UserProfile> {
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(filterByAuthorizedAccounts)
            .setServerClientId(webClientId)
            .setAutoSelectEnabled(autoSelect)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val result = credentialManager.getCredential(
                request = request,
                context = context
            )

            when (val credential = result.credential) {
                is CustomCredential -> {
                    if (credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                        try {
                            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                            val userProfile = UserProfile(
                                id = googleIdTokenCredential.id,
                                email = googleIdTokenCredential.id,
                                displayName = googleIdTokenCredential.displayName,
                                profilePictureUri = googleIdTokenCredential.profilePictureUri?.toString(),
                                idToken = googleIdTokenCredential.idToken
                            )
                            Result.success(userProfile)
                        } catch (e: GoogleIdTokenParsingException) {
                            Result.failure(e)
                        }
                    } else {
                        Result.failure(IllegalArgumentException("Unexpected credential type: ${credential.type}"))
                    }
                }
                else -> Result.failure(IllegalArgumentException("Unsupported credential type"))
            }
        } catch (e: GetCredentialCancellationException) {
            Result.failure(e)
        } catch (e: GetCredentialException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signOut(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
