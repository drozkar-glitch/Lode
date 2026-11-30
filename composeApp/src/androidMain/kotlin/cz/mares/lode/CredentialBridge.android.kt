package cz.mares.lode

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CreatePasswordRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPasswordOption
import androidx.credentials.PasswordCredential

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
actual fun rememberCredentialBridge(): CredentialBridge {
    val context = LocalContext.current
    return remember(context) {
        object : CredentialBridge {
            override val isSupported: Boolean = true

            override suspend fun saveCredentials(username: String, secret: String) {
                val activity = context.findActivity() ?: return
                if (username.isBlank() || secret.isBlank()) return
                try {
                    val manager = CredentialManager.create(activity)
                    val request = CreatePasswordRequest(id = username.trim(), password = secret)
                    manager.createCredential(activity, request)
                } catch (_: Throwable) {
                }
            }

            override suspend fun loadCredentials(): Pair<String, String>? {
                val activity = context.findActivity() ?: return null
                return try {
                    val manager = CredentialManager.create(activity)
                    val request = GetCredentialRequest(listOf(GetPasswordOption()))
                    val result = manager.getCredential(activity, request)
                    val credential = result.credential
                    if (credential is PasswordCredential && credential.id.isNotBlank()) {
                        credential.id to credential.password
                    } else {
                        null
                    }
                } catch (_: Throwable) {
                    null
                }
            }
        }
    }
}
