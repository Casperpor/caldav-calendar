package com.example.caldavcalendar.caldav

import com.example.caldavcalendar.debug.LogStore
import com.example.caldavcalendar.model.AccountEntity
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/** Результат операции: либо значение, либо исключение. */
sealed class Res<out T> {
    data class Ok<out T>(val value: T) : Res<T>()
    data class Err(val error: Throwable) : Res<Nothing>()

    val isSuccess: Boolean get() = this is Ok

    fun valueOrNull(): T? = (this as? Ok)?.value

    fun errorOrNull(): Throwable? = (this as? Err)?.error
}

/** Ответ PUT/DELETE: код + ETag. */
data class WriteResult(val code: Int, val etag: String)

/**
 * Минимальный CalDAV-клиент поверх OkHttp.
 * Поддерживает PROPFIND, REPORT, GET, PUT, DELETE, MKCALENDAR.
 */
class CalDavClient(private val account: AccountEntity) {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val authHeader: String = Credentials.basic(account.username, account.password)

    private fun absolute(path: String): String {
        if (path.startsWith("http://") || path.startsWith("https://")) return path
        val base = account.baseUrl()
        return if (path.startsWith("/")) base + path else "$base/$path"
    }

    private fun build(
        method: String,
        path: String,
        body: RequestBody?,
        headers: Map<String, String>
    ): Request {
        val builder = Request.Builder()
            .url(absolute(path))
            .header("Authorization", authHeader)
        headers.forEach { (k, v) -> builder.header(k, v) }
        builder.method(method, body)
        return builder.build()
    }

    private fun execute(request: Request): Res<String> {
        val started = System.currentTimeMillis()
        return try {
            client.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                val ms = System.currentTimeMillis() - started
                if (response.isSuccessful) {
                    LogStore.d("CalDAV", "${request.method} ${request.url} -> ${response.code} ${ms}ms (${text.length}b)")
                    Res.Ok(text)
                } else {
                    LogStore.w("CalDAV", "${request.method} ${request.url} -> ${response.code} ${ms}ms")
                    Res.Err(CalDavException(response.code, text))
                }
            }
        } catch (e: Exception) {
            LogStore.e("CalDAV", "${request.method} ${request.url} failed", e)
            Res.Err(e)
        }
    }

    private fun executeWrite(request: Request): Res<WriteResult> {
        val started = System.currentTimeMillis()
        return try {
            client.newCall(request).execute().use { response ->
                response.body?.string()
                val etag = response.header("ETag")?.removeSurrounding("\"").orEmpty()
                val ms = System.currentTimeMillis() - started
                if (response.isSuccessful) {
                    LogStore.d("CalDAV", "${request.method} ${request.url} -> ${response.code} ${ms}ms etag=$etag")
                    Res.Ok(WriteResult(response.code, etag))
                } else {
                    LogStore.w("CalDAV", "${request.method} ${request.url} -> ${response.code} ${ms}ms")
                    Res.Err(CalDavException(response.code, "write failed"))
                }
            }
        } catch (e: Exception) {
            LogStore.e("CalDAV", "${request.method} ${request.url} failed", e)
            Res.Err(e)
        }
    }

    fun propfind(path: String, depth: Int = 0, body: String): Res<String> {
        val media = "application/xml; charset=utf-8".toMediaType()
        val request = build(
            "PROPFIND", path, body.toRequestBody(media),
            mapOf("Depth" to depth.toString(), "Content-Type" to "application/xml; charset=utf-8")
        )
        return execute(request)
    }

    fun report(path: String, body: String): Res<String> {
        val media = "application/xml; charset=utf-8".toMediaType()
        val request = build(
            "REPORT", path, body.toRequestBody(media),
            mapOf("Depth" to "1", "Content-Type" to "application/xml; charset=utf-8")
        )
        return execute(request)
    }

    fun get(path: String): Res<String> = execute(build("GET", path, null, emptyMap()))

    fun put(
        path: String,
        content: String,
        contentType: String = "text/calendar; charset=utf-8",
        etag: String? = null
    ): Res<WriteResult> {
        val media = contentType.toMediaType()
        val headers = mutableMapOf("Content-Type" to contentType)
        if (!etag.isNullOrEmpty()) headers["If-Match"] = etag
        return executeWrite(build("PUT", path, content.toRequestBody(media), headers))
    }

    fun delete(path: String, etag: String? = null): Res<WriteResult> {
        val headers = mutableMapOf<String, String>()
        if (!etag.isNullOrEmpty()) headers["If-Match"] = etag
        return executeWrite(build("DELETE", path, null, headers))
    }

    fun mkcalendar(path: String, displayName: String): Res<WriteResult> {
        val body = CalDavXml.mkcalendar(displayName)
        val media = "application/xml; charset=utf-8".toMediaType()
        val request = build(
            "MKCALENDAR", path, body.toRequestBody(media),
            mapOf("Content-Type" to "application/xml; charset=utf-8")
        )
        return executeWrite(request)
    }

    companion object {
        fun create(account: AccountEntity): CalDavClient = CalDavClient(account)
    }
}

class CalDavException(val code: Int, message: String) : Exception("CalDAV $code: $message")