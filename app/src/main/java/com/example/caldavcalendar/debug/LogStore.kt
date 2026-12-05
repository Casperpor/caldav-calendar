package com.example.caldavcalendar.debug

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.locks.ReentrantLock
import kotlin.random.Random

/**
 * Журнал отладки: JSONL (один JSON-объект на строку) — максимум информации
 * на байт и trivially парсится. Размер ограничен 500 КБ, при превышении
 * отбрасываются самые старые записи.
 *
 * Никогда не логировать пароли и токены.
 */
object LogStore {

    private const val MAX_BYTES = 500 * 1024
    private const val FILE_NAME = "caldav.log"
    private const val PREFS = "caldav_log_prefs"
    private const val KEY_ENABLED = "enabled"

    private val io = Executors.newSingleThreadExecutor { r ->
        Thread(r, "caldav-log").apply { isDaemon = true }
    }
    private val lock = ReentrantLock()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var prefs: SharedPreferences? = null

    @Volatile
    private var sessionId: String = newSessionId()

    @Volatile
    private var version: String = "?"

    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    fun init(context: Context, versionName: String) {
        appContext = context.applicationContext
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        version = versionName
        sessionId = newSessionId()
        installCrashHandler()
    }

    private fun newSessionId(): String {
        val chars = "0123456789abcdef"
        return (1..8).map { chars[Random.nextInt(chars.length)] }.joinToString("")
    }

    fun currentSessionId(): String = sessionId

    var enabled: Boolean
        get() = prefs?.getBoolean(KEY_ENABLED, true) ?: true
        set(value) {
            prefs?.edit()?.putBoolean(KEY_ENABLED, value)?.apply()
        }

    private fun logFile(): File? {
        val ctx = appContext ?: return null
        val dir = File(ctx.filesDir, "logs")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, FILE_NAME)
    }

    fun d(tag: String, message: String) = write("D", tag, message, null)
    fun i(tag: String, message: String) = write("I", tag, message, null)
    fun w(tag: String, message: String) = write("W", tag, message, null)
    fun e(tag: String, message: String, error: Throwable? = null) = write("E", tag, message, error)

    private fun write(level: String, tag: String, message: String, error: Throwable?) {
        // В logcat — всегда, это не требует места на диске.
        when (level) {
            "D" -> Log.d(tag, message)
            "I" -> Log.i(tag, message)
            "W" -> Log.w(tag, message)
            "E" -> Log.e(tag, message, error)
        }
        if (!enabled) return

        val line = JSONObject().apply {
            put("t", System.currentTimeMillis())
            put("lv", level)
            put("tag", tag)
            put("sid", sessionId)
            put("th", Thread.currentThread().name)
            put("ver", version)
            put("msg", message)
            error?.let {
                put("err", Log.getStackTraceString(it))
            }
        }.toString()

        io.execute {
            lock.lock()
            try {
                val file = logFile() ?: return@execute
                file.parentFile?.let { if (!it.exists()) it.mkdirs() }
                file.appendText(line + "\n", Charsets.UTF_8)
                rotateIfNeeded(file)
            } catch (e: Exception) {
                Log.e("LogStore", "write failed", e)
            } finally {
                lock.unlock()
            }
        }
    }

    /** Оставляем хвост файла, укладывающийся в 500 КБ. */
    private fun rotateIfNeeded(file: File) {
        if (file.length() <= MAX_BYTES) return
        val lines = file.readLines(Charsets.UTF_8)
        var kept = lines
        var total = kept.sumOf { it.toByteArray(Charsets.UTF_8).size + 1 }
        while (kept.size > 1 && total > MAX_BYTES) {
            total -= kept.first().toByteArray(Charsets.UTF_8).size + 1
            kept = kept.drop(1)
        }
        file.writeText(kept.joinToString("\n", postfix = "\n"), Charsets.UTF_8)
    }

    fun sizeBytes(): Long = lock.lock().let {
        try {
            logFile()?.length() ?: 0L
        } finally {
            lock.unlock()
        }
    }

    fun clear() {
        io.execute {
            lock.lock()
            try {
                logFile()?.writeText("", Charsets.UTF_8)
            } finally {
                lock.unlock()
            }
        }
    }

    /** Выборка по времени: [since, until]. 0 означает «без ограничения». */
    fun export(since: Long, until: Long, onlyCurrentSession: Boolean = false): String {
        lock.lock()
        try {
            val file = logFile() ?: return ""
            if (!file.exists()) return ""
            val session = sessionId
            return file.readLines(Charsets.UTF_8).filter { line ->
                if (line.isBlank()) return@filter false
                val obj = runCatching { JSONObject(line) }.getOrNull() ?: return@filter false
                val t = obj.optLong("t", 0L)
                if (since > 0L && t < since) return@filter false
                if (until > 0L && t > until) return@filter false
                if (onlyCurrentSession && obj.optString("sid") != session) return@filter false
                true
            }.joinToString("\n")
        } finally {
            lock.unlock()
        }
    }

    fun all(): String = export(0L, 0L, false)

    fun sinceAppStart(): String = export(0L, 0L, true)

    /** Человекочитаемая шапка, чтобы в присланном файле была контекстная информация. */
    fun header(): String {
        val ctx = appContext ?: return ""
        val file = logFile()
        val sizeKb = (file?.length() ?: 0L) / 1024
        return buildString {
            appendLine("=== CalDAV Calendar debug log ===")
            appendLine("version: $version")
            appendLine("session: $sessionId")
            appendLine("device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
            appendLine("android: ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
            appendLine("exported: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
            appendLine("file: ${file?.absolutePath ?: "-"} (${sizeKb} KB / 500 KB)")
            appendLine("format: JSONL, t=epoch ms, lv=level, sid=session, th=thread")
        }
    }

    fun redact(text: String): String = text
        .replace(Regex("""(password|passwd|pwd|token|secret)\s*[=:]\s*\S+""", RegexOption.IGNORE_CASE), "$1=***")

    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            e("Crash", "uncaught in ${thread.name}", error)
            previous?.uncaughtException(thread, error)
        }
    }
}