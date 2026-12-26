package cz.mares.lode

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

private const val HTTP_TIMEOUT_MS = 6500

@Composable
actual fun rememberPlatformBridge(): PlatformBridge {
    if (LocalInspectionMode.current) {
        return remember { PreviewPlatformBridge() }
    }
    val ctx = LocalContext.current
    val appContext = ctx.applicationContext ?: ctx
    return remember(appContext) {
        AndroidPlatformBridge(appContext)
    }
}

private class PreviewPlatformBridge : PlatformBridge {
    private val mem = mutableMapOf<String, String>()
    override suspend fun httpGet(url: String): String? = null
    override suspend fun httpPut(url: String, jsonBody: String): String? = null
    override suspend fun httpPatch(url: String, jsonBody: String): String? = null
    override suspend fun httpDelete(url: String): Boolean = false
    override fun savePref(key: String, value: String) { mem[key] = value }
    override fun loadPref(key: String): String? = mem[key]
    override fun removePref(key: String) { mem.remove(key) }
    override fun currentTimeMillis(): Long = 1798280000000L
}

private class AndroidPlatformBridge(private val context: Context) : PlatformBridge {
    private val prefs by lazy {
        context.getSharedPreferences("lode_pm_prefs", Context.MODE_PRIVATE)
    }

    override suspend fun httpGet(url: String): String? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = HTTP_TIMEOUT_MS
                readTimeout = HTTP_TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            if (code !in 200..299 || stream == null) return@withContext null
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    override suspend fun httpPut(url: String, jsonBody: String): String? =
        sendWithBody(url = url, method = "PUT", overridePatch = false, jsonBody = jsonBody)

    override suspend fun httpPatch(url: String, jsonBody: String): String? =
        sendWithBody(url = url, method = "POST", overridePatch = true, jsonBody = jsonBody)

    private suspend fun sendWithBody(
        url: String,
        method: String,
        overridePatch: Boolean,
        jsonBody: String
    ): String? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = HTTP_TIMEOUT_MS
                readTimeout = HTTP_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
                if (overridePatch) {
                    setRequestProperty("X-HTTP-Method-Override", "PATCH")
                }
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(jsonBody)
                writer.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            if (code !in 200..299 || stream == null) return@withContext null
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    override suspend fun httpDelete(url: String): Boolean = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "DELETE"
                connectTimeout = HTTP_TIMEOUT_MS
                readTimeout = HTTP_TIMEOUT_MS
            }
            conn.responseCode in 200..299
        } catch (_: Throwable) {
            false
        } finally {
            conn?.disconnect()
        }
    }

    override fun savePref(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun loadPref(key: String): String? = prefs.getString(key, null)

    override fun removePref(key: String) {
        prefs.edit().remove(key).apply()
    }

    override fun currentTimeMillis(): Long = System.currentTimeMillis()
}
