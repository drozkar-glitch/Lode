@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package cz.mares.lode

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.*

private const val HTTP_TIMEOUT_SEC = 6.5

@Composable
actual fun rememberPlatformBridge(): PlatformBridge {
    return remember { IosPlatformBridge() }
}

private class IosPlatformBridge : PlatformBridge {
    private val defaults: NSUserDefaults = NSUserDefaults.standardUserDefaults

    override suspend fun httpGet(url: String): String? =
        executeRequest(url = url, method = "GET", overridePatch = false, body = null)

    override suspend fun httpPut(url: String, jsonBody: String): String? =
        executeRequest(url = url, method = "PUT", overridePatch = false, body = jsonBody)

    override suspend fun httpPatch(url: String, jsonBody: String): String? =
        executeRequest(url = url, method = "POST", overridePatch = true, body = jsonBody)

    override suspend fun httpDelete(url: String): Boolean =
        executeRequest(url = url, method = "DELETE", overridePatch = false, body = null) != null

    private suspend fun executeRequest(
        url: String,
        method: String,
        overridePatch: Boolean,
        body: String?
    ): String? = suspendCancellableCoroutine { cont ->
        val nsUrl = NSURL.URLWithString(url)
        if (nsUrl == null) {
            cont.resumeWith(Result.success(null))
            return@suspendCancellableCoroutine
        }
        val request = NSMutableURLRequest.requestWithURL(nsUrl)
        request.setHTTPMethod(method)
        request.setTimeoutInterval(HTTP_TIMEOUT_SEC)
        request.setValue("application/json", forHTTPHeaderField = "Accept")
        if (overridePatch) {
            request.setValue("PATCH", forHTTPHeaderField = "X-HTTP-Method-Override")
        }
        if (body != null) {
            request.setValue("application/json; charset=utf-8", forHTTPHeaderField = "Content-Type")
            val nsBody = NSString.create(string = body).dataUsingEncoding(NSUTF8StringEncoding)
            request.setHTTPBody(nsBody)
        }

        val task = NSURLSession.sharedSession.dataTaskWithRequest(request) { data, response, error ->
            if (error != null) {
                cont.resumeWith(Result.success(null))
                return@dataTaskWithRequest
            }
            val httpResp = response as? NSHTTPURLResponse
            val code = httpResp?.statusCode?.toInt() ?: 0
            if (code !in 200..299) {
                cont.resumeWith(Result.success(null))
                return@dataTaskWithRequest
            }
            if (data == null || data.length == 0uL) {
                cont.resumeWith(Result.success(""))
                return@dataTaskWithRequest
            }
            val text = NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()
            cont.resumeWith(Result.success(text))
        }
        cont.invokeOnCancellation { task.cancel() }
        task.resume()
    }

    override fun savePref(key: String, value: String) {
        defaults.setObject(value, forKey = "lode_pm_$key")
    }

    override fun loadPref(key: String): String? {
        return defaults.stringForKey("lode_pm_$key")
    }

    override fun removePref(key: String) {
        defaults.removeObjectForKey("lode_pm_$key")
    }

    override fun currentTimeMillis(): Long {
        return (NSDate().timeIntervalSince1970 * 1000.0).toLong()
    }
}
