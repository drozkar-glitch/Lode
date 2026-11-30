package cz.mares.lode

import androidx.compose.runtime.Composable

interface PlatformBridge {
    suspend fun httpGet(url: String): String?
    suspend fun httpPut(url: String, jsonBody: String): String?
    suspend fun httpPatch(url: String, jsonBody: String): String?
    suspend fun httpDelete(url: String): Boolean
    fun savePref(key: String, value: String)
    fun loadPref(key: String): String?
    fun removePref(key: String)
    fun currentTimeMillis(): Long
}

@Composable
expect fun rememberPlatformBridge(): PlatformBridge
