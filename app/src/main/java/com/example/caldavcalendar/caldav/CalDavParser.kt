package com.example.caldavcalendar.caldav

import android.util.Xml
import com.example.caldavcalendar.model.CalendarEntity
import com.example.caldavcalendar.model.EventEntity
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/** Разбор ответов CalDAV и iCalendar. */
object CalDavParser {

    private val UTC: TimeZone = TimeZone.getTimeZone("UTC")

    private fun utcFormat(): SimpleDateFormat =
        SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply { timeZone = UTC }

    private fun dateFormat(): SimpleDateFormat =
        SimpleDateFormat("yyyyMMdd", Locale.US).apply { timeZone = UTC }

    // ---------- PROPFIND: список календарей ----------

    fun parseCalendars(xml: String, accountId: String): List<CalendarEntity> {
        val result = mutableListOf<CalendarEntity>()
        val parser = Xml.newPullParser()
        parser.setInput(StringReader(xml))

        var href = ""
        var displayName = ""
        var color = ""
        var ctag = ""
        var syncToken = ""
        var isCalendar = false
        var inProp = false

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "response" -> {
                        href = ""
                        displayName = ""
                        color = ""
                        ctag = ""
                        syncToken = ""
                        isCalendar = false
                    }
                    "href" -> href = parser.nextText().trim()
                    "prop" -> inProp = true
                    "resourcetype" -> {
                        // маркер календаря ищем ниже по вложенным тегам
                    }
                    "calendar" -> isCalendar = true
                    "displayname" -> if (inProp) displayName = parser.nextText().trim()
                    "calendar-color" -> if (inProp) color = parser.nextText().trim()
                    "getctag" -> if (inProp) ctag = parser.nextText().trim()
                    "sync-token" -> if (inProp) syncToken = parser.nextText().trim()
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "prop" -> inProp = false
                        "response" -> {
                            val path = normalizePath(href)
                            if (path.isNotEmpty() && (isCalendar || displayName.isNotEmpty())) {
                                result.add(
                                    CalendarEntity(
                                        accountId = accountId,
                                        serverPath = path,
                                        displayName = displayName.ifEmpty { path },
                                        color = parseColor(color),
                                        ctag = ctag,
                                        syncToken = syncToken
                                    )
                                )
                            }
                        }
                    }
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun normalizePath(href: String): String {
        if (href.isEmpty()) return ""
        val path = try {
            val uri = java.net.URI(href)
            if (uri.path.isNullOrEmpty()) href else uri.path
        } catch (e: Exception) {
            href
        }
        return if (path.endsWith("/")) path else "$path/"
    }

    private fun parseColor(raw: String): Int {
        if (raw.isEmpty()) return 0xFF2196F3.toInt()
        return try {
            when {
                raw.startsWith("#") -> {
                    val hex = raw.substring(1)
                    when (hex.length) {
                        6 -> (0xFF000000.toInt() or hex.toInt(16))
                        8 -> hex.toInt(16)
                        else -> 0xFF2196F3.toInt()
                    }
                }
                raw.startsWith("rgb(") -> {
                    val parts = raw.removePrefix("rgb(").removeSuffix(")")
                        .split(",").map { it.trim().toInt() }
                    (0xFF000000.toInt() or (parts[0] shl 16) or (parts[1] shl 8) or parts[2])
                }
                else -> 0xFF2196F3.toInt()
            }
        } catch (e: Exception) {
            0xFF2196F3.toInt()
        }
    }

    // ---------- REPORT: события ----------

    fun parseEvents(xml: String, calendarId: String, accountId: String, color: Int): List<EventEntity> {
        val result = mutableListOf<EventEntity>()
        val parser = Xml.newPullParser()
        parser.setInput(StringReader(xml))

        var etag = ""
        var calendarData = ""
        var status = ""
        var inProp = false

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "prop" -> inProp = true
                    "getetag" -> if (inProp) etag = parser.nextText().trim().removeSurrounding("\"")
                    "calendar-data" -> if (inProp) calendarData = parser.nextText()
                    "status" -> status = parser.nextText().trim()
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "prop" -> inProp = false
                        "response" -> {
                            if (calendarData.isNotEmpty()) {
                                parseICalendar(calendarData, calendarId, accountId, etag, color)
                                    ?.let { result.add(it) }
                            }
                            etag = ""
                            calendarData = ""
                            status = ""
                        }
                    }
                }
            }
            event = parser.next()
        }
        return result
    }

    // ---------- iCalendar ----------

    fun parseICalendar(
        text: String,
        calendarId: String,
        accountId: String,
        etag: String,
        color: Int
    ): EventEntity? {
        val lines = unfold(text)
        var i = 0
        while (i < lines.size) {
            val upper = lines[i].uppercase(Locale.US)
            if (upper == "BEGIN:VEVENT" || upper == "BEGIN:VTODO") {
                val endTag = if (upper == "BEGIN:VEVENT") "END:VEVENT" else "END:VTODO"
                val block = mutableListOf<String>()
                i++
                while (i < lines.size && lines[i].uppercase(Locale.US) != endTag) {
                    block.add(lines[i])
                    i++
                }
                return parseComponent(block, calendarId, accountId, etag, color)
            }
            i++
        }
        return null
    }

    /** Склейка перенесённых строк (folding по RFC 5545). */
    private fun unfold(text: String): List<String> {
        val raw = text.split("\n")
        val out = mutableListOf<String>()
        for (line in raw) {
            val trimmed = line.trimEnd('\r')
            if ((trimmed.startsWith(" ") || trimmed.startsWith("\t")) && out.isNotEmpty()) {
                out[out.size - 1] = out.last() + trimmed.substring(1)
            } else {
                out.add(trimmed)
            }
        }
        return out
    }

    private fun parseComponent(
        lines: List<String>,
        calendarId: String,
        accountId: String,
        etag: String,
        color: Int
    ): EventEntity? {
        var uid = ""
        var summary = ""
        var description = ""
        var location = ""
        var dtStart: Long? = null
        var dtEnd: Long? = null
        var allDay = false
        var rrule = ""
        var status = "CONFIRMED"
        var sequence = 0
        var lastModified = 0L

        for (raw in lines) {
            if (raw.isEmpty()) continue
            val colon = raw.indexOf(':')
            if (colon <= 0) continue
            val head = raw.substring(0, colon)
            val value = raw.substring(colon + 1)
            val name = head.substringBefore(';').uppercase(Locale.US)
            val params = if (head.contains(';')) head.substring(head.indexOf(';') + 1) else ""

            when (name) {
                "UID" -> uid = value.trim()
                "SUMMARY" -> summary = unescape(value).trim()
                "DESCRIPTION" -> description = unescape(value).trim()
                "LOCATION" -> location = unescape(value).trim()
                "DTSTART" -> {
                    allDay = params.contains("VALUE=DATE", ignoreCase = true)
                    dtStart = parseDate(value.trim(), allDay)
                }
                "DTEND" -> dtEnd = parseDate(value.trim(), allDay)
                "RRULE" -> rrule = value.trim()
                "STATUS" -> status = value.trim().uppercase(Locale.US)
                "SEQUENCE" -> sequence = value.trim().toIntOrNull() ?: 0
                "LAST-MODIFIED" -> lastModified = parseDate(value.trim(), false) ?: 0L
            }
        }

        if (uid.isEmpty()) return null
        val start = dtStart ?: return null
        val end = dtEnd ?: (start + if (allDay) 86_400_000L else 3_600_000L)

        return EventEntity(
            calendarId = calendarId,
            accountId = accountId,
            uid = uid,
            etag = etag,
            summary = summary,
            description = description,
            location = location,
            startTime = start,
            endTime = end,
            isAllDay = allDay,
            rrule = rrule,
            status = status,
            color = color,
            sequence = sequence,
            updatedAt = if (lastModified > 0) lastModified else System.currentTimeMillis()
        )
    }

    private fun parseDate(value: String, allDay: Boolean): Long? {
        val formats = if (allDay) {
            listOf(dateFormat())
        } else {
            listOf(utcFormat(), SimpleDateFormat("yyyyMMdd'T'HHmmss", Locale.US).apply { timeZone = UTC })
        }
        for (fmt in formats) {
            try {
                return fmt.parse(value).time
            } catch (e: Exception) {
                // следующий формат
            }
        }
        return null
    }

    private fun unescape(value: String): String =
        value.replace("\\n", "\n")
            .replace("\\N", "\n")
            .replace("\\,", ",")
            .replace("\\;", ";")
            .replace("\\\\", "\\")

    private fun escape(value: String): String =
        value.replace("\\", "\\\\")
            .replace("\n", "\\n")
            .replace(",", "\\,")
            .replace(";", "\\;")

    /** Сериализация события в iCalendar (для PUT). */
    fun buildICalendar(event: EventEntity): String {
        val stamp = utcFormat().format(java.util.Date())
        val sb = StringBuilder()
        sb.append("BEGIN:VCALENDAR\r\n")
        sb.append("VERSION:2.0\r\n")
        sb.append("PRODID:-//CalDavCalendar//RU\r\n")
        sb.append("CALSCALE:GREGORIAN\r\n")
        sb.append("BEGIN:VEVENT\r\n")
        sb.append("UID:").append(event.uid).append("\r\n")
        sb.append("DTSTAMP:").append(stamp).append("\r\n")
        if (event.isAllDay) {
            sb.append("DTSTART;VALUE=DATE:").append(dateFormat().format(java.util.Date(event.startTime))).append("\r\n")
            sb.append("DTEND;VALUE=DATE:").append(dateFormat().format(java.util.Date(event.endTime))).append("\r\n")
        } else {
            sb.append("DTSTART:").append(utcFormat().format(java.util.Date(event.startTime))).append("\r\n")
            sb.append("DTEND:").append(utcFormat().format(java.util.Date(event.endTime))).append("\r\n")
        }
        if (event.summary.isNotEmpty()) sb.append("SUMMARY:").append(escape(event.summary)).append("\r\n")
        if (event.description.isNotEmpty()) sb.append("DESCRIPTION:").append(escape(event.description)).append("\r\n")
        if (event.location.isNotEmpty()) sb.append("LOCATION:").append(escape(event.location)).append("\r\n")
        if (event.rrule.isNotEmpty()) sb.append("RRULE:").append(event.rrule).append("\r\n")
        sb.append("STATUS:").append(event.status).append("\r\n")
        sb.append("SEQUENCE:").append(event.sequence).append("\r\n")
        sb.append("END:VEVENT\r\n")
        sb.append("END:VCALENDAR\r\n")
        return sb.toString()
    }

    fun newUid(): String = UUID.randomUUID().toString()

    /** Текущее время в формате UTC для time-range. */
    fun nowUtc(): String = utcFormat().format(java.util.Date())

    fun toUtc(millis: Long): String = utcFormat().format(java.util.Date(millis))
}